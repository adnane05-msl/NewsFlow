// =============================================================================
// NewsFlow - Initialisation des collections et des index MongoDB (Base: newsflow)
// Usage : mongosh "<MONGO_URI>" --file database/mongodb/init-indexes.js
// =============================================================================

const targetDb = db.getSiblingDB("newsflow");

const requiredCollections = [
  "articles",
  "authors",
  "categories",
  "tags",
  "comments",
  "admins"
];

const existingNames = new Set(targetDb.getCollectionNames());
for (const name of requiredCollections) {
  if (!existingNames.has(name)) {
    targetDb.createCollection(name);
    print(`[CREATE] Collection '${name}' créée.`);
  } else {
    print(`[OK] Collection '${name}' déjà présente.`);
  }
}

// --- Index collection: articles ---
targetDb.articles.createIndex(
  { slug: 1 },
  { unique: true, name: "idx_articles_slug_unique" }
);

targetDb.articles.createIndex(
  { status: 1, publishedAt: -1 },
  { name: "idx_articles_status_publishedAt" }
);

targetDb.articles.createIndex(
  { status: 1, categoryId: 1, publishedAt: -1 },
  { name: "idx_articles_status_category_publishedAt" }
);

targetDb.articles.createIndex(
  { status: 1, "tags.slug": 1, publishedAt: -1 },
  { name: "idx_articles_status_tags_slug_publishedAt" }
);

targetDb.articles.createIndex(
  { status: 1, featured: 1, publishedAt: -1 },
  { name: "idx_articles_status_featured_publishedAt" }
);

targetDb.articles.createIndex(
  { status: 1, breaking: 1, publishedAt: -1 },
  { name: "idx_articles_status_breaking_publishedAt" }
);

targetDb.articles.createIndex(
  { title: "text", summary: "text", content: "text" },
  {
    weights: { title: 10, summary: 5, content: 1 },
    default_language: "french",
    name: "idx_articles_text_fr"
  }
);

// --- Index collection: comments ---
targetDb.comments.createIndex(
  { articleId: 1, status: 1, createdAt: -1 },
  { name: "idx_comments_article_status_createdAt" }
);

targetDb.comments.createIndex(
  { status: 1, createdAt: -1 },
  { name: "idx_comments_status_createdAt" }
);

// --- Index collection: categories ---
targetDb.categories.createIndex(
  { slug: 1 },
  { unique: true, name: "idx_categories_slug_unique" }
);

// --- Index collection: tags ---
targetDb.tags.createIndex(
  { slug: 1 },
  { unique: true, name: "idx_tags_slug_unique" }
);

// --- Index collection: authors ---
targetDb.authors.createIndex(
  { email: 1 },
  { unique: true, name: "idx_authors_email_unique" }
);

// --- Index collection: admins ---
targetDb.admins.createIndex(
  { email: 1 },
  { unique: true, name: "idx_admins_email_unique" }
);

print("\n=== Résumé des index par collection ===");
for (const name of requiredCollections) {
  const indexes = targetDb.getCollection(name).getIndexes();
  print(`\n[${name}] (${indexes.length} index):`);
  for (const idx of indexes) {
    print(`  - ${idx.name}: ${JSON.stringify(idx.key)}`);
  }
}
