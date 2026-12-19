package com.newsflow.cache;

import com.newsflow.dto.*;
import com.newsflow.model.Article;
import org.bson.types.ObjectId;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.*;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ViewCounterService {
    private static final Logger log = LoggerFactory.getLogger(ViewCounterService.class);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("yyyyMMddHH").withZone(ZoneOffset.UTC);
    private static final DefaultRedisScript<Long> COUNT = new DefaultRedisScript<>("""
            if redis.call('exists', KEYS[1]) == 0 then
              if ARGV[2] == '' then return -1 end
              redis.call('set', KEYS[1], ARGV[2])
            end
            local total = redis.call('incr', KEYS[1])
            redis.call('sadd', KEYS[2], ARGV[1])
            redis.call('zincrby', KEYS[3], 1, ARGV[1])
            redis.call('expire', KEYS[3], 172800, 'NX')
            return total
            """, Long.class);

    // Une nouvelle vue entre le snapshot et l'écriture MongoDB reste à synchroniser.
    private static final DefaultRedisScript<Long> ACK = new DefaultRedisScript<>("""
            for i=2,#KEYS do
              if redis.call('get', KEYS[i]) == ARGV[2*i-2] then
                redis.call('srem', KEYS[1], ARGV[2*i-3])
              end
            end
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final MongoTemplate mongo;
    private final String prefix;

    public ViewCounterService(StringRedisTemplate redis, MongoTemplate mongo,
                              @Value("${app.cache.prefix:newsflow:}") String prefix) {
        this.redis = redis;
        this.mongo = mongo;
        this.prefix = prefix;
    }

    public String totalKey(String id) { return prefix + "views:total:" + id; }
    public String dirtyKey() { return prefix + "views:dirty"; }
    public String hourlyKey(Instant hour) { return prefix + "trending:" + HOUR.format(hour); }

    public ArticleDetailDto detail(ArticleDetailDto article, boolean track) {
        String id = article.id();
        long total = article.viewCount();
        try {
            if (track) {
                var keys = List.of(totalKey(id), dirtyKey(), hourlyKey(Instant.now()));
                long result = redis.execute(COUNT, keys, id, "");
                if (result == -1) {
                    // Un DTO en cache peut précéder la dernière synchronisation.
                    Article persisted = mongo.findById(new ObjectId(id), Article.class);
                    if (persisted == null) return article;
                    result = redis.execute(COUNT, keys, id, Long.toString(persisted.getViewCount()));
                }
                total = result;
            } else {
                String value = redis.opsForValue().get(totalKey(id));
                if (value != null) total = Long.parseLong(value);
            }
        } catch (RuntimeException ex) {
            // Ne jamais rejouer un INCR dont la réponse a pu se perdre.
            log.warn("Compteur indisponible ({})", ex.getClass().getSimpleName());
        }
        return article.withViews(total);
    }

    public List<ArticleSummaryDto> refresh(List<ArticleSummaryDto> articles) {
        if (articles.isEmpty()) return articles;
        try {
            var values = redis.opsForValue().multiGet(articles.stream().map(a -> totalKey(a.id())).toList());
            List<ArticleSummaryDto> result = new ArrayList<>();
            for (int i = 0; i < articles.size(); i++) {
                var a = articles.get(i);
                String value = values.get(i);
                result.add(value == null ? a : a.withViews(Long.parseLong(value)));
            }
            return result;
        } catch (RuntimeException ex) {
            return articles;
        }
    }

    public HomepageDto refresh(HomepageDto home) {
        List<ArticleSummaryDto> all = new ArrayList<>(home.breakingArticles());
        if (home.featuredArticle() != null) all.add(home.featuredArticle());
        all.addAll(home.secondaryArticles());
        all.addAll(home.latestArticles());
        home.categorySections().forEach(s -> all.addAll(s.articles()));
        var byId = refresh(all).stream().collect(Collectors.toMap(ArticleSummaryDto::id, a -> a, (a,b) -> a));
        java.util.function.Function<ArticleSummaryDto, ArticleSummaryDto> current =
                a -> a == null ? null : byId.get(a.id());
        return new HomepageDto(home.breakingArticles().stream().map(current).toList(),
                current.apply(home.featuredArticle()), home.secondaryArticles().stream().map(current).toList(),
                home.latestArticles().stream().map(current).toList(), home.categorySections().stream()
                .map(s -> new HomepageDto.CategorySectionDto(s.category(), s.articles().stream().map(current).toList()))
                .toList());
    }

    public Map<String,Long> scores(Instant hour, long offset) {
        Map<String,Long> result = new LinkedHashMap<>();
        try {
            var tuples = redis.opsForZSet().reverseRangeWithScores(hourlyKey(hour), offset, offset + 9);
            for (var tuple : tuples) result.put(tuple.getValue(), tuple.getScore().longValue());
        } catch (RuntimeException ex) {
            log.warn("Classement indisponible ({})", ex.getClass().getSimpleName());
        }
        return result;
    }

    @Scheduled(fixedDelayString = "${app.views.sync-ms:300000}", initialDelayString = "${app.views.sync-ms:300000}")
    public void sync() {
        try {
            var ids = new ArrayList<>(redis.opsForSet().members(dirtyKey()));
            for (int start = 0; start < ids.size(); start += 500) {
                syncBatch(ids.subList(start, Math.min(start + 500, ids.size())));
            }
        } catch (RuntimeException ex) {
            log.warn("Synchronisation des vues reportée ({})", ex.getClass().getSimpleName());
        }
    }

    private void syncBatch(List<String> ids) {
        var values = redis.opsForValue().multiGet(ids.stream().map(this::totalKey).toList());
        var bulk = mongo.bulkOps(BulkOperations.BulkMode.UNORDERED, Article.class);
        List<String> keys = new ArrayList<>(List.of(dirtyKey()));
        List<String> args = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i), value = values.get(i);
            if (value == null) continue;
            bulk.updateOne(Query.query(Criteria.where("_id").is(new ObjectId(id))),
                    new Update().max("viewCount", Long.parseLong(value)));
            keys.add(totalKey(id));
            args.add(id);
            args.add(value);
        }
        if (!args.isEmpty() && bulk.execute().wasAcknowledged()) {
            redis.execute(ACK, keys, args.toArray());
        }
    }
}
