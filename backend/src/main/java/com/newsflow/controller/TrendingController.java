package com.newsflow.controller;

import com.newsflow.cache.ViewCounterService;
import com.newsflow.dto.ArticleSummaryDto;
import com.newsflow.service.ArticleService;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RestController
public class TrendingController {
    public record Entry(int rank, ArticleSummaryDto article, long hourlyViews, long totalViews) {}
    public record Ranking(Instant hourUtc, List<Entry> items) {}

    private final ArticleService articles;
    private final ViewCounterService views;

    public TrendingController(ArticleService articles, ViewCounterService views) {
        this.articles = articles;
        this.views = views;
    }

    @GetMapping("/api/trending/hourly")
    public Ranking hourly() {
        Instant hour = Instant.now().truncatedTo(ChronoUnit.HOURS);
        List<Entry> result = new ArrayList<>();
        for (int offset = 0; result.size() < 10; offset += 10) {
            var scores = views.scores(hour, offset);
            if (scores.isEmpty()) break;
            var published = articles.publishedByIds(scores.keySet());
            for (var article : views.refresh(published)) {
                result.add(new Entry(result.size()+1, article, scores.get(article.id()), article.viewCount()));
                if (result.size() == 10) break;
            }
            if (scores.size() < 10) break;
        }
        return new Ranking(hour, result);
    }
}
