// =============================================================================
// NewsFlow - Vérification de volumétrie, cohérence des références et types BSON
// Usage : mongosh "<MONGO_URI>" --file database/mongodb/verify-integrity.js
// =============================================================================

const newsDb = db.getSiblingDB("newsflow");

const counts = {
  articles: newsDb.articles.countDocuments({}),
  articlesPublished: newsDb.articles.countDocuments({ status: "PUBLISHED" }),
  articlesDraft: newsDb.articles.countDocuments({ status: "DRAFT" }),
  articlesFeatured: newsDb.articles.countDocuments({ status: "PUBLISHED", featured: true }),
  articlesBreaking: newsDb.articles.countDocuments({ status: "PUBLISHED", breaking: true }),
  authors: newsDb.authors.countDocuments({}),
  categories: newsDb.categories.countDocuments({}),
  tags: newsDb.tags.countDocuments({}),
  comments: newsDb.comments.countDocuments({}),
  commentsApproved: newsDb.comments.countDocuments({ status: "APPROVED" }),
  commentsPending: newsDb.comments.countDocuments({ status: "PENDING" }),
  commentsRejected: newsDb.comments.countDocuments({ status: "REJECTED" }),
  admins: newsDb.admins.countDocuments({})
};

print("=== Volumétrie des collections ===");
printjson(counts);

// Vérification des références orphelines sur les articles
const orphanAuthors = newsDb.articles.aggregate([
  { $lookup: { from: "authors", localField: "authorId", foreignField: "_id", as: "a" } },
  { $match: { a: { $size: 0 } } },
  { $count: "orphans" }
]).toArray()[0]?.orphans || 0;

const orphanCategories = newsDb.articles.aggregate([
  { $lookup: { from: "categories", localField: "categoryId", foreignField: "_id", as: "c" } },
  { $match: { c: { $size: 0 } } },
  { $count: "orphans" }
]).toArray()[0]?.orphans || 0;

// Vérification sur un échantillon + agrégation globale pour commentaires orphelins
const orphanComments = newsDb.comments.aggregate([
  { $lookup: { from: "articles", localField: "articleId", foreignField: "_id", as: "art" } },
  { $match: { art: { $size: 0 } } },
  { $count: "orphans" }
]).toArray()[0]?.orphans || 0;

// Vérification des types BSON (ObjectId & Date)
const invalidBsonTypes = newsDb.articles.countDocuments({
  $or: [
    { authorId: { $not: { $type: "objectId" } } },
    { categoryId: { $not: { $type: "objectId" } } },
    { createdAt: { $not: { $type: "date" } } },
    { updatedAt: { $not: { $type: "date" } } },
    { status: "PUBLISHED", publishedAt: { $not: { $type: "date" } } }
  ]
});

// Vérification qu'une requête publique ne remonte aucun DRAFT
const draftArticle = newsDb.articles.findOne({ status: "DRAFT" });
const publicLookupOfDraft = draftArticle
  ? newsDb.articles.findOne({ slug: draftArticle.slug, status: "PUBLISHED" })
  : null;
const publicListContainsDraft = newsDb.articles.countDocuments({
  status: "PUBLISHED",
  _id: draftArticle ? draftArticle._id : null
});

print("\n=== Contrôles d'intégrité ===");
printjson({
  orphanAuthors,
  orphanCategories,
  orphanComments,
  invalidBsonTypes,
  draftSlugTested: draftArticle?.slug || null,
  publicLookupOfDraftReturnedNull: publicLookupOfDraft === null,
  publicListContainsDraft
});
