// =============================================================================
// NewsFlow - Requêtes MongoDB de référence (Espace public & Agrégations)
// Usage : mongosh "<MONGO_URI>" --file database/mongodb/queries.js
// =============================================================================

const newsDb = db.getSiblingDB("newsflow");

// Échantillon dynamique issu de la base pour exécuter des requêtes réelles
const sampleCategory = newsDb.categories.findOne({ slug: "economie-finance" }) || newsDb.categories.findOne();
const sampleArticle = newsDb.articles.findOne({ status: "PUBLISHED" });
const sampleTagSlug = sampleArticle && sampleArticle.tags && sampleArticle.tags.length > 0
  ? sampleArticle.tags[0].slug
  : "maroc";

if (!sampleCategory || !sampleArticle) {
  print("Aucune donnée trouvée dans 'newsflow'. Exécutez d'abord scripts/generate_data.py.");
  quit(1);
}

print("=== 1. Derniers articles publiés (Pagination page 0, taille 12) ===");
// Index utilisé : idx_articles_status_publishedAt { status: 1, publishedAt: -1 }
const latestArticles = newsDb.articles
  .find(
    { status: "PUBLISHED" },
    { title: 1, slug: 1, summary: 1, categoryId: 1, authorId: 1, publishedAt: 1, viewCount: 1 }
  )
  .sort({ publishedAt: -1 })
  .skip(0)
  .limit(12)
  .toArray();
print(`Résultats: ${latestArticles.length} | Premier titre: ${latestArticles[0]?.title}`);

print("\n=== 2. Récupération d'un article publié par slug et par _id ===");
// Index utilisé : idx_articles_slug_unique { slug: 1 } (pour slug) et _id_ (pour _id)
const bySlug = newsDb.articles.findOne({ slug: sampleArticle.slug, status: "PUBLISHED" });
const byId = newsDb.articles.findOne({ _id: sampleArticle._id, status: "PUBLISHED" });
print(`Par slug: ${bySlug?.slug} | Par _id: ${byId?._id}`);

print(`\n=== 3. Articles publiés par rubrique ('${sampleCategory.slug}', page 1, taille 10) ===`);
// Index utilisé : idx_articles_status_category_publishedAt { status: 1, categoryId: 1, publishedAt: -1 }
const byCategory = newsDb.articles
  .find(
    { status: "PUBLISHED", categoryId: sampleCategory._id },
    { title: 1, slug: 1, publishedAt: 1 }
  )
  .sort({ publishedAt: -1 })
  .skip(10)
  .limit(10)
  .toArray();
print(`Résultats: ${byCategory.length} | Exemple: ${byCategory[0]?.title}`);

print(`\n=== 4. Articles publiés par tag ('${sampleTagSlug}', page 0, taille 10) ===`);
// Index utilisé : idx_articles_status_tags_slug_publishedAt { status: 1, "tags.slug": 1, publishedAt: -1 }
const byTag = newsDb.articles
  .find(
    { status: "PUBLISHED", "tags.slug": sampleTagSlug },
    { title: 1, slug: 1, "tags.slug": 1, publishedAt: 1 }
  )
  .sort({ publishedAt: -1 })
  .skip(0)
  .limit(10)
  .toArray();
print(`Résultats: ${byTag.length} | Exemple: ${byTag[0]?.title}`);

print("\n=== 5. Recherche plein texte en français ('énergie renouvelable Maroc') ===");
// Index utilisé : idx_articles_text_fr (default_language: "french")
const searchResults = newsDb.articles
  .find(
    {
      status: "PUBLISHED",
      $text: { $search: "énergie renouvelable Maroc", $language: "french" }
    },
    {
      title: 1,
      slug: 1,
      publishedAt: 1,
      score: { $meta: "textScore" }
    }
  )
  .sort({ score: { $meta: "textScore" }, publishedAt: -1 })
  .limit(10)
  .toArray();
const topScore = searchResults[0]?.score != null ? Number(searchResults[0].score).toFixed(2) : "N/A";
print(`Résultats plein texte: ${searchResults.length} | Top score: ${topScore} - ${searchResults[0]?.title}`);

print("\n=== 6. Articles liés selon les tags communs ===");
// Index utilisé : idx_articles_status_tags_slug_publishedAt sur "tags.slug" + tri par nombre de tags communs
const sourceTagSlugs = (sampleArticle.tags || []).map(t => t.slug);
const relatedArticles = newsDb.articles.aggregate([
  {
    $match: {
      status: "PUBLISHED",
      _id: { $ne: sampleArticle._id },
      "tags.slug": { $in: sourceTagSlugs }
    }
  },
  {
    $addFields: {
      commonTagsCount: {
        $size: {
          $setIntersection: ["$tags.slug", sourceTagSlugs]
        }
      }
    }
  },
  { $sort: { commonTagsCount: -1, publishedAt: -1 } },
  { $limit: 4 },
  { $project: { title: 1, slug: 1, commonTagsCount: 1, publishedAt: 1 } }
]).toArray();
print(`Articles liés trouvés: ${relatedArticles.length}`);
for (const rel of relatedArticles) {
  print(`  - (${rel.commonTagsCount} tags communs) ${rel.title}`);
}

print("\n=== 7. Commentaires approuvés d'un article (triés par date décroissante) ===");
// Index utilisé : idx_comments_article_status_createdAt { articleId: 1, status: 1, createdAt: -1 }
const articleComments = newsDb.comments
  .find(
    { articleId: sampleArticle._id, status: "APPROVED" },
    { username: 1, content: 1, createdAt: 1 }
  )
  .sort({ createdAt: -1 })
  .skip(0)
  .limit(20)
  .toArray();
print(`Commentaires approuvés sur '${sampleArticle.slug}': ${articleComments.length}`);

print("\n=== 8. Agrégation statistique par rubrique (articles publiés) ===");
const categoryStats = newsDb.articles.aggregate([
  { $match: { status: "PUBLISHED" } },
  {
    $group: {
      _id: "$categoryId",
      articleCount: { $sum: 1 },
      totalViews: { $sum: "$viewCount" },
      avgViews: { $avg: "$viewCount" },
      latestPublishedAt: { $max: "$publishedAt" }
    }
  },
  {
    $lookup: {
      from: "categories",
      localField: "_id",
      foreignField: "_id",
      as: "category"
    }
  },
  { $unwind: "$category" },
  {
    $project: {
      _id: 0,
      categoryId: "$_id",
      name: "$category.name",
      slug: "$category.slug",
      articleCount: 1,
      totalViews: 1,
      avgViews: { $round: ["$avgViews", 1] },
      latestPublishedAt: 1
    }
  },
  { $sort: { articleCount: -1 } }
]).toArray();
printjson(categoryStats);
