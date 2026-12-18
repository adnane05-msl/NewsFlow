// =============================================================================
// NewsFlow - Analyse des plans d'exécution MongoDB via explain("executionStats")
// Usage : mongosh "<MONGO_URI>" --file database/mongodb/explain-analysis.js
// =============================================================================

const newsDb = db.getSiblingDB("newsflow");

function extractWinningStage(stage) {
  if (!stage) return { stage: "UNKNOWN", indexName: null };
  if (stage.stage === "IXSCAN") {
    return { stage: "IXSCAN", indexName: stage.indexName };
  }
  if (stage.stage === "TEXT_OR" || stage.stage === "TEXT_MATCH" || stage.stage === "TEXT") {
    return { stage: stage.stage, indexName: stage.indexName || "idx_articles_text_fr" };
  }
  if (stage.stage === "COLLSCAN") {
    return { stage: "COLLSCAN", indexName: null };
  }
  if (stage.inputStage) {
    const child = extractWinningStage(stage.inputStage);
    return { stage: `${stage.stage} -> ${child.stage}`, indexName: child.indexName };
  }
  if (stage.inputStages && stage.inputStages.length > 0) {
    const children = stage.inputStages.map(extractWinningStage);
    return {
      stage: `${stage.stage} -> [${children.map(c => c.stage).join(", ")}]`,
      indexName: children.find(c => c.indexName)?.indexName || null
    };
  }
  return { stage: stage.stage, indexName: null };
}

function summarizeExplain(label, explainRes) {
  const stats = explainRes.executionStats || (explainRes.stages && explainRes.stages[0]?.$cursor?.executionStats);
  const planner = explainRes.queryPlanner || (explainRes.stages && explainRes.stages[0]?.$cursor?.queryPlanner);
  const planInfo = extractWinningStage(planner?.winningPlan);
  const hasBlockingSort = JSON.stringify(planner?.winningPlan || {}).includes('"stage":"SORT"') &&
    !JSON.stringify(planner?.winningPlan || {}).includes('"stage":"SORT_KEY_GENERATOR"');

  print(`\n[${label}]`);
  print(`  Plan gagnant       : ${planInfo.stage}`);
  print(`  Index utilisé      : ${planInfo.indexName || "AUCUN (COLLSCAN)"}`);
  print(`  Documents retournés: ${stats?.nReturned}`);
  print(`  Clés examinées     : ${stats?.totalKeysExamined}`);
  print(`  Docs examinés      : ${stats?.totalDocsExamined}`);
  print(`  Temps exécution    : ${stats?.executionTimeMillis} ms`);
  print(`  Tri mémoire (SORT) : ${hasBlockingSort ? "OUI (à éviter)" : "NON"}`);
}

const sampleCategory = newsDb.categories.findOne({ slug: "economie-finance" }) || newsDb.categories.findOne();
const sampleArticle = newsDb.articles.findOne({ status: "PUBLISHED" });
const sampleTagSlug = sampleArticle?.tags?.[0]?.slug || "maroc";

// 1. Derniers articles publiés (page 0)
summarizeExplain(
  "1. Derniers articles publiés (page 0, limit 12)",
  newsDb.articles.find({ status: "PUBLISHED" }).sort({ publishedAt: -1 }).limit(12).explain("executionStats")
);

// 2. Article par slug
summarizeExplain(
  "2. Article publié par slug",
  newsDb.articles.find({ slug: sampleArticle.slug, status: "PUBLISHED" }).explain("executionStats")
);

// 3. Articles par rubrique (page 2)
summarizeExplain(
  "3. Articles publiés par rubrique (skip 20, limit 12)",
  newsDb.articles.find({ status: "PUBLISHED", categoryId: sampleCategory._id }).sort({ publishedAt: -1 }).skip(20).limit(12).explain("executionStats")
);

// 4. Articles par tag
summarizeExplain(
  "4. Articles publiés par tag (skip 0, limit 12)",
  newsDb.articles.find({ status: "PUBLISHED", "tags.slug": sampleTagSlug }).sort({ publishedAt: -1 }).limit(12).explain("executionStats")
);

// 5. Recherche plein texte français
summarizeExplain(
  "5. Recherche plein texte français ('énergie renouvelable Maroc')",
  newsDb.articles.find(
    { status: "PUBLISHED", $text: { $search: "énergie renouvelable Maroc", $language: "french" } },
    { score: { $meta: "textScore" } }
  ).sort({ score: { $meta: "textScore" } }).limit(12).explain("executionStats")
);

// 6. Commentaires d'un article
summarizeExplain(
  "6. Commentaires approuvés d'un article",
  newsDb.comments.find({ articleId: sampleArticle._id, status: "APPROVED" }).sort({ createdAt: -1 }).limit(20).explain("executionStats")
);

// 7. Articles à la une
summarizeExplain(
  "7. Articles Featured publiés",
  newsDb.articles.find({ status: "PUBLISHED", featured: true }).sort({ publishedAt: -1 }).limit(5).explain("executionStats")
);
