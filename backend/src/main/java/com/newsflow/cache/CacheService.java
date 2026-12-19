package com.newsflow.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import com.newsflow.config.AppProperties;
import com.newsflow.dto.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.*;
import java.util.function.Supplier;

@Service
public class CacheService {
    private static final Logger log = LoggerFactory.getLogger(CacheService.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final MetricsService metrics;
    private final String prefix;
    private volatile boolean enabled;
    private volatile long bypassUntil;

    public CacheService(StringRedisTemplate redis, ObjectMapper json, MetricsService metrics,
                        AppProperties props, @Value("${app.cache.prefix:newsflow:}") String prefix) {
        this.redis = redis;
        this.json = json;
        this.metrics = metrics;
        this.prefix = prefix;
        enabled = props.getCache().isReadEnabled();
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public <T> T read(String suffix, long ttl, TypeReference<T> type, Supplier<T> source) {
        if (!enabled || System.currentTimeMillis() < bypassUntil) return source.get();
        String key = prefix + suffix;
        boolean writable = true;
        try {
            String raw = redis.opsForValue().get(key);
            if (raw != null) {
                T result = json.readValue(raw, type);
                if (result != null) {
                    metrics.hits.incrementAndGet();
                    return result;
                }
            }
        } catch (Exception ex) {
            log.warn("Lecture du cache impossible ({})", ex.getClass().getSimpleName());
            writable = false;
        }
        metrics.misses.incrementAndGet();
        T value = source.get();
        if (writable && value != null && enabled) {
            try {
                Set<String> groups = new HashSet<>();
                if (suffix.startsWith("category:")) {
                    groups.add(suffix.substring(0, suffix.indexOf(":page:")));
                }
                if (!suffix.equals("homepage")) dependencies(value, groups);
                for (String group : groups) {
                    String index = prefix + "cache-keys:" + group;
                    redis.opsForSet().add(index, key);
                    redis.expire(index, Duration.ofSeconds(group.startsWith("category:") ? 300 : 900));
                }
                redis.opsForValue().set(key, json.writeValueAsString(value), Duration.ofSeconds(ttl));
            } catch (Exception ex) {
                log.warn("Écriture du cache impossible ({})", ex.getClass().getSimpleName());
            }
        }
        return value;
    }

    private void dependencies(Object value, Set<String> groups) {
        if (value instanceof PagedResponse<?> page) dependencies(page.content(), groups);
        else if (value instanceof List<?> items) items.forEach(item -> dependencies(item, groups));
        else if (value instanceof ArticleDetailDto article)
            references(article.id(), article.author(), article.category(), article.tags(), groups);
        else if (value instanceof ArticleSummaryDto article)
            references(article.id(), article.author(), article.category(), article.tags(), groups);
    }

    private void references(String id, AuthorDto author, CategoryDto category, List<TagDto> tags, Set<String> groups) {
        groups.add("article:" + id);
        if (author != null) groups.add("author:" + author.id());
        if (category != null) groups.add("section:" + category.id());
        if (tags != null) tags.forEach(tag -> groups.add("tag:" + tag.id()));
    }

    public void invalidate(String... groups) {
        try {
            Set<String> keys = new HashSet<>();
            keys.add(prefix + "homepage");
            for (String group : groups) {
                if (group == null) continue;
                if (group.startsWith("article:")) {
                    String id = group.substring(8);
                    keys.add(prefix + "related:" + id);
                    keys.add(prefix + "article:id:" + id);
                }
                String index = prefix + "cache-keys:" + group;
                Set<String> members = redis.opsForSet().members(index);
                if (members != null) keys.addAll(members);
                keys.add(index);
            }
            redis.unlink(keys);
        } catch (RuntimeException ex) {
            // Une mutation validée dans MongoDB ne doit pas réexposer un ancien article au retour de Redis.
            bypassUntil = System.currentTimeMillis() + 600_000;
            log.warn("Invalidation indisponible, lectures MongoDB pendant 600 s ({})", ex.getClass().getSimpleName());
        }
    }
}
