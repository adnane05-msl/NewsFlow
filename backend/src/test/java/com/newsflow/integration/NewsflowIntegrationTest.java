package com.newsflow.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.newsflow.model.Admin;
import com.newsflow.model.Article;
import com.newsflow.model.ArticleStatus;
import com.newsflow.model.Author;
import com.newsflow.model.Category;
import com.newsflow.model.Comment;
import com.newsflow.model.CommentStatus;
import com.newsflow.model.EmbeddedTag;
import com.newsflow.model.Tag;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.TextIndexDefinition;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NewsflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ObjectMapper objectMapper;

    private Author author;
    private Category techCategory;
    private Category economyCategory;
    private Tag aiTag;
    private Tag cloudTag;
    private Article publishedArticle;
    private Article relatedArticle;
    private Article draftArticle;
    private Comment approvedComment;
    private Comment pendingComment;

    @BeforeEach
    void setUpDatabase() {
        assertEquals("newsflow_test", mongoTemplate.getDb().getName());
        mongoTemplate.getDb().drop();

        // Index textuel français et index uniques sur la base de test isolée
        TextIndexDefinition textIndex = new TextIndexDefinition.TextIndexDefinitionBuilder()
                .onField("title", 10f)
                .onField("summary", 5f)
                .onField("content", 1f)
                .withDefaultLanguage("french")
                .named("idx_articles_text_fr")
                .build();
        mongoTemplate.indexOps(Article.class).ensureIndex(textIndex);
        mongoTemplate.indexOps(Article.class).ensureIndex(new Index().on("slug", Sort.Direction.ASC).unique());
        mongoTemplate.indexOps(Category.class).ensureIndex(new Index().on("slug", Sort.Direction.ASC).unique());
        mongoTemplate.indexOps(Tag.class).ensureIndex(new Index().on("slug", Sort.Direction.ASC).unique());
        mongoTemplate.indexOps(Author.class).ensureIndex(new Index().on("email", Sort.Direction.ASC).unique());
        mongoTemplate.indexOps(Admin.class).ensureIndex(new Index().on("email", Sort.Direction.ASC).unique());

        Admin admin = new Admin();
        admin.setName("Admin Test");
        admin.setEmail("admin.test@newsflow.local");
        admin.setPasswordHash(passwordEncoder.encode("SecretPass123!"));
        admin.setRole("ROLE_ADMIN");
        mongoTemplate.save(admin);

        author = new Author();
        author.setName("Nadia El Fassi");
        author.setEmail("nadia@newsflow.local");
        author.setBiography("Journaliste tech.");
        author.setAvatar("/images/avatars/avatar-01.svg");
        author = mongoTemplate.save(author);

        techCategory = new Category();
        techCategory.setName("Technologie");
        techCategory.setSlug("technologie");
        techCategory.setDescription("Actualités numériques");
        techCategory = mongoTemplate.save(techCategory);

        economyCategory = new Category();
        economyCategory.setName("Économie");
        economyCategory.setSlug("economie");
        economyCategory.setDescription("Marchés et finances");
        economyCategory = mongoTemplate.save(economyCategory);

        aiTag = new Tag();
        aiTag.setName("Intelligence Artificielle");
        aiTag.setSlug("intelligence-artificielle");
        aiTag = mongoTemplate.save(aiTag);

        cloudTag = new Tag();
        cloudTag.setName("Cloud");
        cloudTag.setSlug("cloud");
        cloudTag = mongoTemplate.save(cloudTag);

        Instant now = Instant.now();

        publishedArticle = new Article();
        publishedArticle.setTitle("L'intelligence artificielle révolutionne le cloud souverain");
        publishedArticle.setSlug("ia-cloud-souverain");
        publishedArticle.setSummary("Analyse des nouveaux modèles d'intelligence artificielle déployés.");
        publishedArticle.setContent("Contenu approfondi sur l'intelligence artificielle et le cloud souverain en entreprise.");
        publishedArticle.setCoverImage("/images/covers/technologie-1.svg");
        publishedArticle.setAuthorId(author.getId());
        publishedArticle.setCategoryId(techCategory.getId());
        publishedArticle.setTags(List.of(
                new EmbeddedTag(aiTag.getId(), aiTag.getName(), aiTag.getSlug()),
                new EmbeddedTag(cloudTag.getId(), cloudTag.getName(), cloudTag.getSlug())
        ));
        publishedArticle.setStatus(ArticleStatus.PUBLISHED);
        publishedArticle.setFeatured(true);
        publishedArticle.setBreaking(true);
        publishedArticle.setViewCount(150);
        publishedArticle.setCreatedAt(now.minusSeconds(3600));
        publishedArticle.setPublishedAt(now.minusSeconds(1800));
        publishedArticle.setUpdatedAt(now.minusSeconds(1800));
        publishedArticle = mongoTemplate.save(publishedArticle);

        relatedArticle = new Article();
        relatedArticle.setTitle("Migration cloud : bonnes pratiques");
        relatedArticle.setSlug("migration-cloud-bonnes-pratiques");
        relatedArticle.setSummary("Comment réussir sa migration vers le cloud.");
        relatedArticle.setContent("Contenu détaillé sur l'architecture cloud moderne.");
        relatedArticle.setCoverImage("/images/covers/technologie-2.svg");
        relatedArticle.setAuthorId(author.getId());
        relatedArticle.setCategoryId(techCategory.getId());
        relatedArticle.setTags(List.of(
                new EmbeddedTag(cloudTag.getId(), cloudTag.getName(), cloudTag.getSlug())
        ));
        relatedArticle.setStatus(ArticleStatus.PUBLISHED);
        relatedArticle.setFeatured(false);
        relatedArticle.setBreaking(false);
        relatedArticle.setViewCount(50);
        relatedArticle.setCreatedAt(now.minusSeconds(7200));
        relatedArticle.setPublishedAt(now.minusSeconds(3600));
        relatedArticle.setUpdatedAt(now.minusSeconds(3600));
        relatedArticle = mongoTemplate.save(relatedArticle);

        draftArticle = new Article();
        draftArticle.setTitle("Brouillon confidentiel");
        draftArticle.setSlug("brouillon-confidentiel");
        draftArticle.setSummary("Ce brouillon ne doit jamais être exposé publiquement.");
        draftArticle.setContent("Contenu brouillon confidentiel.");
        draftArticle.setAuthorId(author.getId());
        draftArticle.setCategoryId(economyCategory.getId());
        draftArticle.setStatus(ArticleStatus.DRAFT);
        draftArticle.setViewCount(0);
        draftArticle.setCreatedAt(now);
        draftArticle.setUpdatedAt(now);
        draftArticle = mongoTemplate.save(draftArticle);

        approvedComment = new Comment();
        approvedComment.setArticleId(publishedArticle.getId());
        approvedComment.setUsername("Karim");
        approvedComment.setContent("Très bon dossier !");
        approvedComment.setStatus(CommentStatus.APPROVED);
        approvedComment.setCreatedAt(now.minusSeconds(600));
        approvedComment = mongoTemplate.save(approvedComment);

        pendingComment = new Comment();
        pendingComment.setArticleId(publishedArticle.getId());
        pendingComment.setUsername("Salma");
        pendingComment.setContent("En attente de validation.");
        pendingComment.setStatus(CommentStatus.PENDING);
        pendingComment.setCreatedAt(now.minusSeconds(300));
        pendingComment = mongoTemplate.save(pendingComment);
    }

    @AfterEach
    void tearDownDatabase() {
        views.sync();
        redis.unlink(views.hourlyKey(Instant.now()));
        for (Article a : java.util.Arrays.asList(publishedArticle, relatedArticle, draftArticle)) {
            if (a != null && a.getId() != null) redis.unlink(views.totalKey(a.getId().toHexString()));
        }
        assertEquals("newsflow_test", mongoTemplate.getDb().getName());
        mongoTemplate.getDb().drop();
    }

    private String loginAndGetToken() throws Exception {
        String loginBody = """
                {"email":"admin.test@newsflow.local","password":"SecretPass123!"}
                """;
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").isNumber())
                .andExpect(jsonPath("$.admin.email").value("admin.test@newsflow.local"))
                .andExpect(jsonPath("$.admin.role").value("ROLE_ADMIN"))
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Autowired
    private com.newsflow.cache.CacheService cache;
    @Autowired
    private com.newsflow.cache.MetricsService metrics;
    @Autowired
    private org.springframework.data.redis.core.StringRedisTemplate redis;

    @Autowired
    private com.newsflow.cache.ViewCounterService views;

    @Test
    void comparisonUsesIsolatedKeysAndPreservesCacheMode() throws Exception {
        mockMvc.perform(post("/api/admin/cache/compare")).andExpect(status().isUnauthorized());
        boolean enabled = cache.isEnabled();
        mockMvc.perform(post("/api/admin/cache/compare").header("Authorization", "Bearer " + loginAndGetToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requests").value(2))
                .andExpect(jsonPath("$.samples[0].reads").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.samples[1].misses").value(2))
                .andExpect(jsonPath("$.samples[2].hits").value(2))
                .andExpect(jsonPath("$.samples[2].reads").value(0));
        assertEquals(enabled, cache.isEnabled());
    }

    @Test
    void concurrentViewsAndRanking() throws Exception {
        String path = "/api/articles/ia-cloud-souverain";
        String id = publishedArticle.getId().toHexString();
        mockMvc.perform(get(path).param("trackView", "false")).andExpect(jsonPath("$.viewCount").value(150));
        assertTrue(views.scores(Instant.now(), 0).isEmpty());
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var calls = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 32; i++) {
                calls.add(pool.submit(() -> mockMvc.perform(get(path)).andExpect(status().isOk())));
            }
            for (var call : calls) call.get();
        }
        mockMvc.perform(get("/api/articles/migration-cloud-bonnes-pratiques")).andExpect(status().isOk());
        mockMvc.perform(get("/api/articles/id/" + id)).andExpect(jsonPath("$.viewCount").value(182));
        mockMvc.perform(get("/api/trending/hourly")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].article.id").value(id))
                .andExpect(jsonPath("$.items[0].hourlyViews").value(32))
                .andExpect(jsonPath("$.items[0].totalViews").value(182))
                .andExpect(jsonPath("$.items[1].rank").value(2));
        String key = views.hourlyKey(Instant.now());
        long ttl = redis.getExpire(key);
        assertTrue(ttl > 172600 && ttl <= 172800);
        assertEquals(-1L, redis.getExpire(views.totalKey(id)));
        redis.expire(key, java.time.Duration.ofMillis(100));
        Thread.sleep(250);
        assertTrue(views.scores(Instant.now(), 0).isEmpty());
        views.sync();
        views.sync();
        assertEquals(182, mongoTemplate.findById(publishedArticle.getId(), Article.class).getViewCount());
        assertTrue(redis.opsForSet().members(views.dirtyKey()).isEmpty());
        redis.unlink(views.totalKey(id));
        mockMvc.perform(get(path)).andExpect(jsonPath("$.viewCount").value(183));
    }

    @Test
    void failedBatchAndConcurrentIncrementAreRetried() throws Exception {
        String path = "/api/articles/ia-cloud-souverain";
        String id = publishedArticle.getId().toHexString();
        mockMvc.perform(get(path)).andExpect(status().isOk());
        var mongo = org.mockito.Mockito.mock(MongoTemplate.class);
        var failing = new com.newsflow.cache.ViewCounterService(redis, mongo,
                views.dirtyKey().replace("views:dirty", ""));
        var mode = org.springframework.data.mongodb.core.BulkOperations.BulkMode.UNORDERED;
        var bulk = org.mockito.Mockito.spy(mongoTemplate.bulkOps(mode, Article.class));
        org.mockito.Mockito.when(mongo.bulkOps(mode, Article.class))
                .thenThrow(new IllegalStateException("offline")).thenReturn(bulk);
        failing.sync();
        assertTrue(redis.opsForSet().isMember(views.dirtyKey(), id));
        org.mockito.Mockito.doAnswer(call -> {
            Object written = call.callRealMethod();
            mockMvc.perform(get(path)).andExpect(status().isOk());
            return written;
        }).when(bulk).execute();
        failing.sync();
        assertEquals(151, mongoTemplate.findById(publishedArticle.getId(), Article.class).getViewCount());
        assertTrue(redis.opsForSet().isMember(views.dirtyKey(), id));
        views.sync();
        assertEquals(152, mongoTemplate.findById(publishedArticle.getId(), Article.class).getViewCount());
        assertTrue(redis.opsForSet().members(views.dirtyKey()).isEmpty());
    }

    @Test
    void cacheMonitoringAndInvalidation() throws Exception {
        String auth = "Bearer " + loginAndGetToken();
        mockMvc.perform(get("/api/admin/metrics")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/cache/toggle").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"enabled":true}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.readCacheEnabled").value(true));
        try {
            mockMvc.perform(post("/api/admin/metrics/reset").header("Authorization", auth))
                    .andExpect(status().isNoContent());
            String id = publishedArticle.getId().toHexString();
            String path = "/api/articles/ia-cloud-souverain";
            mockMvc.perform(get(path)).andExpect(status().isOk());
            long queries = (Long) metrics.snapshot().get("mongoQueries");
            assertTrue(queries > 0);
            mockMvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(id));
            assertEquals(queries, metrics.snapshot().get("mongoQueries"));
            mockMvc.perform(get("/api/admin/metrics").header("Authorization", auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.cacheHits").value(1))
                    .andExpect(jsonPath("$.cacheMisses").value(1))
                    .andExpect(jsonPath("$.cacheHitRatio").value(50.0))
                    .andExpect(jsonPath("$.redisStatus").value("UP"))
                    .andExpect(jsonPath("$.mongoStatus").value("UP"));
            for (String url : List.of("/api/homepage", "/api/articles/id/" + id,
                    "/api/articles/category/technologie", "/api/articles/" + id + "/related")) {
                String first = mockMvc.perform(get(url)).andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString();
                mockMvc.perform(get(url)).andExpect(status().isOk())
                        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(first));
            }
            assertEquals(5L, metrics.snapshot().get("cacheHits"));
            mockMvc.perform(patch("/api/admin/cache/toggle").header("Authorization", auth)
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"enabled":false}
                                    """))
                    .andExpect(status().isOk());
            mockMvc.perform(get(path)).andExpect(status().isOk());
            assertEquals(5L, metrics.snapshot().get("cacheHits"));
            mockMvc.perform(delete("/api/admin/articles/" + id).header("Authorization", auth))
                    .andExpect(status().isNoContent());
            cache.setEnabled(true);
            mockMvc.perform(get(path)).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/articles/id/" + id)).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/articles/category/technologie"))
                    .andExpect(jsonPath("$.totalElements").value(1));
            assertEquals(5L, metrics.snapshot().get("cacheHits"));
        } finally {
            cache.setEnabled(false);
        }
    }

    @Test
    void redisExpiresShortLivedValue() throws Exception {
        String prefix = "newsflow:test:" + java.util.UUID.randomUUID() + ":";
        var isolated = new com.newsflow.cache.CacheService(redis, objectMapper, metrics,
                new com.newsflow.config.AppProperties(), prefix);
        var type = new com.fasterxml.jackson.core.type.TypeReference<String>() {};
        assertEquals("first", isolated.read("homepage", 1, type, () -> "first"));
        assertTrue(redis.getExpire(prefix + "homepage", java.util.concurrent.TimeUnit.MILLISECONDS) > 0);
        assertEquals("first", isolated.read("homepage", 1, type, () -> "cached"));
        Thread.sleep(1200);
        assertEquals("fresh", isolated.read("homepage", 1, type, () -> "fresh"));
    }

    @Test
    void adminEditsDraftAndManagesCatalogAndComments() throws Exception {
        String auth = "Bearer " + loginAndGetToken();
        String authors = "/api/admin/authors";
        MvcResult created = mockMvc.perform(post(authors).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice Martin","email":"alice@example.org"}
                                """))
                .andExpect(status().isCreated()).andReturn();
        String path = authors + "/" + objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(put(path).header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice Dupont","email":"alice@example.org"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Alice Dupont"));
        mockMvc.perform(delete(path).header("Authorization", auth)).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/admin/tags").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Sciences"}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/admin/categories/" + economyCategory.getId()).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Finance"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Finance"));
        mockMvc.perform(put("/api/admin/articles/" + draftArticle.getId()).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"Article corrigé","summary":"Résumé du brouillon",
                                 "content":"Le contenu modifié du brouillon de test.",
                                 "authorId":"%s","categoryId":"%s","status":"DRAFT"}
                                """.formatted(author.getId(), techCategory.getId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Article corrigé"));
        mockMvc.perform(delete("/api/admin/comments/" + pendingComment.getId()).header("Authorization", auth))
                .andExpect(status().isNoContent());
    }

    @Test
    void catalogAndAdminReadsRespectPagination() throws Exception {
        String token = loginAndGetToken();
        for (String path : List.of("/api/categories", "/api/tags", "/api/authors/" + author.getId())) {
            mockMvc.perform(get(path)).andExpect(status().isOk());
        }
        for (String path : List.of("/api/authors", "/api/articles/" + publishedArticle.getId() + "/comments",
                "/api/admin/authors", "/api/admin/comments")) {
            mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(12));
            mockMvc.perform(get(path).param("size", "100").header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(50));
        }
        for (String path : List.of("articles/" + draftArticle.getId(), "authors/" + author.getId(),
                "categories", "categories/" + techCategory.getId(), "tags", "tags/" + aiTag.getId())) {
            mockMvc.perform(get("/api/admin/" + path).header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void authorArchiveExcludesDraftsAndPaginates() throws Exception {
        mockMvc.perform(get("/api/articles/author/" + author.getId()).param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].slug").value("ia-cloud-souverain"));
        mockMvc.perform(get("/api/articles/author/" + new ObjectId())).andExpect(status().isNotFound());
    }

    @Test
    void publicationSortAppliesBeforePagination() throws Exception {
        mockMvc.perform(get("/api/articles").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].slug").value("ia-cloud-souverain"));
        mockMvc.perform(get("/api/articles").param("sort", "publishedAt,asc").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].slug").value("migration-cloud-bonnes-pratiques"))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void searchSupportsDateAndRelevance() throws Exception {
        mockMvc.perform(get("/api/articles/search").param("q", "cloud").param("sort", "publishedAt,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].slug").value("migration-cloud-bonnes-pratiques"));
        mockMvc.perform(get("/api/articles/search").param("q", "cloud").param("sort", "publishedAt,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].slug").value("ia-cloud-souverain"));
        mockMvc.perform(get("/api/articles/search").param("q", "cloud").param("sort", "textScore,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void rejectsUnknownSortAndRelevanceWithoutText() throws Exception {
        mockMvc.perform(get("/api/articles").param("sort", "title,asc"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/articles/search").param("sort", "publishedAt,invalid"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/articles/search").param("sort", "textScore,desc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicEndpointsReturnOnlyPublishedArticlesAndApprovedComments() throws Exception {
        mockMvc.perform(get("/api/homepage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breakingArticles[0].slug").value("ia-cloud-souverain"))
                .andExpect(jsonPath("$.featuredArticle.slug").value("ia-cloud-souverain"))
                .andExpect(jsonPath("$.latestArticles", hasSize(2)));

        mockMvc.perform(get("/api/articles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].slug", not(hasItem("brouillon-confidentiel"))));

        mockMvc.perform(get("/api/articles/ia-cloud-souverain"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("L'intelligence artificielle révolutionne le cloud souverain"))
                .andExpect(jsonPath("$.author.name").value("Nadia El Fassi"))
                .andExpect(jsonPath("$.category.slug").value("technologie"));

        mockMvc.perform(get("/api/articles/id/" + publishedArticle.getId().toHexString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("ia-cloud-souverain"));

        // Draft must never be exposed publicly
        mockMvc.perform(get("/api/articles/brouillon-confidentiel"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/articles/category/technologie"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/articles/tag/cloud"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // French full-text search + category filter
        mockMvc.perform(get("/api/articles/search")
                        .param("q", "souverain")
                        .param("category", "technologie")
                        .param("tag", "cloud"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].slug").value("ia-cloud-souverain"));

        // Related articles via $setIntersection
        mockMvc.perform(get("/api/articles/" + publishedArticle.getId().toHexString() + "/related"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].slug").value("migration-cloud-bonnes-pratiques"));

        // Public comments return only APPROVED
        mockMvc.perform(get("/api/articles/" + publishedArticle.getId().toHexString() + "/comments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].username").value("Karim"));

        // Create comment sanitizes XSS
        mockMvc.perform(post("/api/articles/" + publishedArticle.getId().toHexString() + "/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"<b>Omar</b>","content":"Texte <script>alert(1)</script> pertinent"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("Omar"))
                .andExpect(jsonPath("$.content").value("Texte alert(1) pertinent"));
    }

    @Test
    void adminEndpointsRequireJwtAndPerformCrudAndAggregations() throws Exception {
        // Without JWT -> 401
        mockMvc.perform(get("/api/admin/articles"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        String token = loginAndGetToken();

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin.test@newsflow.local"));

        // Validation error -> 400
        mockMvc.perform(post("/api/admin/articles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"AB","summary":"court","content":"trop court"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.title").exists());

        // Create draft article via Admin API
        MvcResult createResult = mockMvc.perform(post("/api/admin/articles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Nouvel article admin sur la data",
                                  "summary": "Un résumé complet pour l'article admin.",
                                  "content": "Un contenu complet de plus de vingt caractères pour la validation.",
                                  "authorId": "%s",
                                  "categoryId": "%s",
                                  "tagIds": ["%s"],
                                  "status": "DRAFT",
                                  "featured": false,
                                  "breaking": false
                                }
                                """.formatted(author.getId(), economyCategory.getId(), aiTag.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("nouvel-article-admin-sur-la-data"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        String createdArticleId = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText();

        // Admin list sees all 3 existing + 1 created = 4 articles
        mockMvc.perform(get("/api/admin/articles")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        // Publish via PATCH
        mockMvc.perform(patch("/api/admin/articles/" + createdArticleId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());

        // Dashboard & Aggregation pipeline stats
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalArticles").value(4))
                .andExpect(jsonPath("$.publishedArticles").value(3))
                .andExpect(jsonPath("$.draftArticles").value(1));

        mockMvc.perform(get("/api/admin/stats/categories")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].slug").value("technologie"))
                .andExpect(jsonPath("$[0].articleCount").value(2))
                .andExpect(jsonPath("$[0].totalViews").value(200));

        // Comment moderation
        mockMvc.perform(patch("/api/admin/comments/" + pendingComment.getId().toHexString() + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"APPROVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Tag update propagates + Tag delete pulls from articles.tags
        mockMvc.perform(put("/api/admin/tags/" + aiTag.getId().toHexString())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"IA Générative","slug":"ia-generative"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("ia-generative"));

        Article reloaded = mongoTemplate.findById(publishedArticle.getId(), Article.class);
        assertTrue(reloaded.getTags().stream().anyMatch(t -> "ia-generative".equals(t.getSlug())));

        mockMvc.perform(delete("/api/admin/tags/" + aiTag.getId().toHexString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        Article afterPull = mongoTemplate.findById(publishedArticle.getId(), Article.class);
        assertTrue(afterPull.getTags().stream().noneMatch(t -> aiTag.getId().equals(t.getTagId())));

        // Conflict 409 when deleting category still referenced by articles
        mockMvc.perform(delete("/api/admin/categories/" + techCategory.getId().toHexString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        // Create & delete a standalone category and author
        MvcResult catRes = mockMvc.perform(post("/api/admin/categories")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Culture","description":"Arts et cinéma"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String cultureId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(delete("/api/admin/categories/" + cultureId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        // Delete created article
        mockMvc.perform(delete("/api/admin/articles/" + createdArticleId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        // Verify swagger-ui and v3/api-docs are accessible publicly
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("NewsFlow REST API"));
    }
}
