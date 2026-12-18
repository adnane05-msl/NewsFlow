package com.newsflow.repository;

import com.newsflow.dto.CategoryStatsDto;
import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.aggregation.ArrayOperators;
import org.springframework.data.mongodb.core.aggregation.LiteralOperators;
import org.springframework.data.mongodb.core.aggregation.SetOperators;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.TextCriteria;
import org.springframework.data.mongodb.core.query.TextQuery;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;

@Repository
public class ArticleRepositoryImpl implements ArticleRepositoryCustom {

    private final MongoTemplate mongoTemplate;

    public ArticleRepositoryImpl(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Page<Article> searchPublishedArticles(String queryText, ObjectId categoryId, String tagSlug, Pageable pageable) {
        boolean hasText = queryText != null && !queryText.isBlank();
        Query query;
        Query countQuery;

        if (hasText) {
            TextCriteria textCriteria = TextCriteria.forLanguage("french").matching(queryText.trim());
            query = TextQuery.queryText(textCriteria).sortByScore();
            countQuery = TextQuery.queryText(textCriteria);
        } else {
            query = new Query().with(Sort.by(Sort.Order.desc("publishedAt")));
            countQuery = new Query();
        }

        List<Criteria> filters = new ArrayList<>();
        filters.add(Criteria.where("status").is(ArticleStatus.PUBLISHED));
        if (categoryId != null) {
            filters.add(Criteria.where("categoryId").is(categoryId));
        }
        if (tagSlug != null && !tagSlug.isBlank()) {
            filters.add(Criteria.where("tags.slug").is(tagSlug.trim()));
        }

        Criteria combined = new Criteria().andOperator(filters);
        query.addCriteria(combined);
        countQuery.addCriteria(combined);

        query.with(pageable);
        // Sans requête texte explicite, la projection standard suffit ; avec TextQuery, on conserve le tri par pertinence
        List<Article> results = mongoTemplate.find(query, Article.class);
        long total = mongoTemplate.count(countQuery, Article.class);
        return new PageImpl<>(results, pageable, total);
    }

    @Override
    public List<Article> findRelatedArticles(ObjectId excludeArticleId, List<String> tagSlugs, int limit) {
        if (tagSlugs == null || tagSlugs.isEmpty()) {
            return List.of();
        }

        Criteria matchCriteria = Criteria.where("status").is(ArticleStatus.PUBLISHED)
                .and("_id").ne(excludeArticleId)
                .and("tags.slug").in(tagSlugs);

        AggregationOperation addCommonCount = Aggregation.addFields()
                .addField("commonTagsCount")
                .withValue(ArrayOperators.Size.lengthOfArray(
                        SetOperators.SetIntersection.arrayAsSet("tags.slug")
                                .intersects(LiteralOperators.Literal.asLiteral(tagSlugs))))
                .build();

        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(matchCriteria),
                addCommonCount,
                Aggregation.sort(Sort.by(
                        Sort.Order.desc("commonTagsCount"),
                        Sort.Order.desc("publishedAt")
                )),
                Aggregation.limit(limit)
        );

        return mongoTemplate.aggregate(aggregation, "articles", Article.class).getMappedResults();
    }

    @Override
    public List<CategoryStatsDto> aggregateCategoryStats() {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("status").is(ArticleStatus.PUBLISHED)),
                Aggregation.group("categoryId")
                        .count().as("articleCount")
                        .sum("viewCount").as("totalViews")
                        .avg("viewCount").as("avgViews")
                        .max("publishedAt").as("latestPublishedAt"),
                Aggregation.lookup("categories", "_id", "_id", "category"),
                Aggregation.unwind("category"),
                Aggregation.sort(Sort.by(Sort.Order.desc("articleCount")))
        );

        AggregationResults<Document> raw = mongoTemplate.aggregate(aggregation, "articles", Document.class);
        List<CategoryStatsDto> stats = new ArrayList<>();
        for (Document doc : raw.getMappedResults()) {
            ObjectId catId = doc.getObjectId("_id");
            Document catDoc = doc.get("category", Document.class);
            long articleCount = doc.get("articleCount") instanceof Number n ? n.longValue() : 0L;
            long totalViews = doc.get("totalViews") instanceof Number n ? n.longValue() : 0L;
            double avgViews = doc.get("avgViews") instanceof Number n ? Math.round(n.doubleValue() * 10.0) / 10.0 : 0.0;
            Date latestDate = doc.getDate("latestPublishedAt");
            Instant latest = latestDate != null ? latestDate.toInstant() : null;

            stats.add(new CategoryStatsDto(
                    catId != null ? catId.toHexString() : null,
                    catDoc != null ? catDoc.getString("name") : "Inconnue",
                    catDoc != null ? catDoc.getString("slug") : "",
                    articleCount,
                    totalViews,
                    avgViews,
                    latest
            ));
        }
        return stats;
    }

    @Override
    public Page<Article> findAdminArticles(ArticleStatus status, ObjectId categoryId, String queryText, Pageable pageable) {
        List<Criteria> filters = new ArrayList<>();
        if (status != null) {
            filters.add(Criteria.where("status").is(status));
        }
        if (categoryId != null) {
            filters.add(Criteria.where("categoryId").is(categoryId));
        }
        if (queryText != null && !queryText.isBlank()) {
            String escaped = Pattern.quote(queryText.trim());
            filters.add(new Criteria().orOperator(
                    Criteria.where("title").regex(escaped, "i"),
                    Criteria.where("slug").regex(escaped, "i")
            ));
        }

        Query query = new Query();
        Query countQuery = new Query();
        if (!filters.isEmpty()) {
            Criteria combined = new Criteria().andOperator(filters);
            query.addCriteria(combined);
            countQuery.addCriteria(combined);
        }

        query.with(Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("createdAt"))).with(pageable);
        List<Article> content = mongoTemplate.find(query, Article.class);
        long total = mongoTemplate.count(countQuery, Article.class);
        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public void updateEmbeddedTag(ObjectId tagId, String newName, String newSlug) {
        Query query = Query.query(Criteria.where("tags.tagId").is(tagId));
        Update update = new Update()
                .set("tags.$.name", newName)
                .set("tags.$.slug", newSlug);
        mongoTemplate.updateMulti(query, update, Article.class);
    }

    @Override
    public void removeEmbeddedTag(ObjectId tagId) {
        Query query = Query.query(Criteria.where("tags.tagId").is(tagId));
        Update update = new Update().pull("tags", new Document("tagId", tagId));
        mongoTemplate.updateMulti(query, update, Article.class);
    }
}
