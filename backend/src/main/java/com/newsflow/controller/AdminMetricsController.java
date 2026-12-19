package com.newsflow.controller;

import com.newsflow.cache.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.core.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminMetricsController {
    private final MetricsService metrics;
    private final CacheService cache;
    private final MongoTemplate mongo;
    private final StringRedisTemplate redis;

    public AdminMetricsController(MetricsService metrics, CacheService cache, MongoTemplate mongo, StringRedisTemplate redis) {
        this.metrics = metrics;
        this.cache = cache;
        this.mongo = mongo;
        this.redis = redis;
    }

    public record Toggle(@NotNull Boolean enabled) {}

    @PatchMapping("/cache/toggle")
    public Map<String,Boolean> toggle(@Valid @RequestBody Toggle request) {
        cache.setEnabled(request.enabled());
        return Map.of("readCacheEnabled", cache.isEnabled());
    }

    @PostMapping("/metrics/reset")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void reset() {
        metrics.reset();
    }

    @GetMapping("/metrics")
    public Map<String,Object> status() {
        var out = metrics.snapshot();
        out.put("readCacheEnabled", cache.isEnabled());
        long start = System.nanoTime();
        try {
            mongo.executeCommand(new Document("ping", 1));
            out.put("mongoStatus", "UP");
        } catch (RuntimeException ex) {
            out.put("mongoStatus", "DOWN");
        }
        out.put("mongoLatencyMs", MetricsService.elapsed(start));
        start = System.nanoTime();
        try {
            redis.execute((RedisCallback<Void>) connection -> {
                connection.ping();
                out.put("redisKeys", connection.serverCommands().dbSize());
                out.put("redisMemoryBytes", Long.parseLong(connection.serverCommands().info("memory").getProperty("used_memory")));
                return null;
            });
            out.put("redisStatus", "UP");
        } catch (RuntimeException ex) {
            out.put("redisStatus", "DOWN");
        }
        out.put("redisLatencyMs", MetricsService.elapsed(start));
        return out;
    }
}
