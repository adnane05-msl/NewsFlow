package com.newsflow.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.newsflow.cache.CacheService;
import com.newsflow.cache.MetricsService;
import com.newsflow.config.AppProperties;
import com.newsflow.dto.ArticleDetailDto;
import com.newsflow.dto.ArticleSummaryDto;
import com.newsflow.service.ArticleService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
public class CacheComparisonController {
    private final ArticleService articles;
    private final MetricsService metrics;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final AppProperties props;
    private final String prefix;

    public CacheComparisonController(ArticleService articles, MetricsService metrics, StringRedisTemplate redis,
            ObjectMapper mapper, AppProperties props, @Value("${app.cache.prefix:newsflow:}") String prefix) {
        this.articles = articles;
        this.metrics = metrics;
        this.redis = redis;
        this.mapper = mapper;
        this.props = props;
        this.prefix = prefix;
    }

    public record Sample(String mode, double avgMs, long reads, long hits, long misses) {}
    public record Comparison(int requests, List<Sample> samples) {}

    @PostMapping("/api/admin/cache/compare")
    public Comparison compare() {
        var ids = articles.getPublishedArticles(0, 5, "publishedAt,desc").content()
                .stream().map(ArticleSummaryDto::id).toList();
        if (ids.isEmpty()) return new Comparison(0, List.of());
        var counters = new MetricsService();
        var demo = new CacheService(redis, mapper, counters, props, prefix + "demo:" + UUID.randomUUID() + ":");
        List<Sample> samples = new ArrayList<>();
        for (String mode : List.of("off", "cold", "warm")) {
            demo.setEnabled(!mode.equals("off"));
            counters.reset();
            long start = System.nanoTime();
            long reads = metrics.countReads(() -> {
                for (String id : ids) {
                    demo.read("article:id:" + id, 60, new TypeReference<ArticleDetailDto>() {},
                            () -> articles.getPublishedArticleById(id));
                }
            });
            var snapshot = counters.snapshot();
            samples.add(new Sample(mode, MetricsService.elapsed(start) / ids.size(), reads,
                    (Long) snapshot.get("cacheHits"), (Long) snapshot.get("cacheMisses")));
        }
        return new Comparison(ids.size(), samples);
    }
}
