export type Category = {
  id: string;
  slug: string;
  name: string;
  description?: string;
};
export type Author = { id: string; name: string; biography?: string };
export type Article = {
  id: string;
  slug: string;
  title: string;
  summary: string;
  publishedAt: string;
  viewCount: number;
  author: Author;
  category: Category;
  tags: Category[];
  coverImage?: string;
};
export type Detail = Article & { content: string };
export type Page<T> = {
  content: T[];
  page: number;
  totalPages: number;
  totalElements: number;
};
export type Home = {
  featuredArticle?: Article;
  secondaryArticles: Article[];
  latestArticles: Article[];
  breakingArticles: Article[];
  categorySections: { category: Category; articles: Article[] }[];
};
export type Ranking = {
  hourUtc: string;
  items: {
    rank: number;
    article: Article;
    hourlyViews: number;
    totalViews: number;
  }[];
};
export type Message = {
  id: string;
  username: string;
  content: string;
  createdAt: string;
  status: string;
};
