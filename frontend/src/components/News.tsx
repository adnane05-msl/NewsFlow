import { Link } from "react-router-dom";
import { ArrowLeft, ArrowRight, Eye, Clock3 } from "lucide-react";
import type { Article } from "../types";
import type { ReactNode } from "react";
export const number = (n: number) => n.toLocaleString("fr-FR");
export const date = (s: string) =>
  new Date(s).toLocaleString("fr-FR", {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  });
export const path = (a: Article) => "/article/" + a.slug;
export function Cover({ a, large = false }: { a: Article; large?: boolean }) {
  const url = a.coverImage || "";
  const local = url.match(/^\/images\/covers\/([a-z-]+)-(\d+)\.svg$/);
  const category = local?.[1] || a.category.slug;
  const index = Number(local?.[2] || 1);
  const count = ["education-sciences", "economie-finance", "societe"].includes(
    category,
  )
    ? 3
    : 2;
  const file =
    "/images/" + category + "-" + (1 + ((index - 1) % count)) + ".jpg";
  return (
    <img
      alt=""
      width="900"
      height="506"
      loading={large ? "eager" : "lazy"}
      decoding="async"
      src={local || !url ? file : url}
      onError={(e) => {
        const img = e.currentTarget;
        if (!img.src.endsWith("/images/international-1.jpg"))
          img.src = "/images/international-1.jpg";
      }}
    />
  );
}
export function State<T>({
  request,
  children,
}: {
  request: { data?: T; error?: string; retry: () => void };
  children: (d: T) => ReactNode;
}) {
  if (request.error)
    return (
      <div role="alert" className="notice">
        <h2>{request.error}</h2>
        <button className="link" onClick={request.retry}>
          Réessayer
        </button>{" "}
        · <Link to="/">Accueil</Link>
      </div>
    );
  if (request.data === undefined)
    return (
      <div
        role="status"
        aria-label="Chargement"
        className="skeleton animate-pulse"
      />
    );
  return children(request.data);
}
export function Meta({ a }: { a: Article }) {
  return (
    <div className="meta">
      <Clock3 size={14} />
      {date(a.publishedAt)} <Eye size={15} />
      {number(a.viewCount)}
    </div>
  );
}
export function Card({
  a,
  compact = false,
}: {
  a: Article;
  compact?: boolean;
}) {
  return (
    <Link className={compact ? "card compact" : "card"} to={path(a)}>
      <div className="photo">
        <Cover a={a} />
      </div>
      <div className="copy">
        <span className="label">{a.category.name}</span>
        <h3>{a.title}</h3>
        {!compact && <p className="line-clamp-2">{a.summary}</p>}
        <Meta a={a} />
      </div>
    </Link>
  );
}
export function Grid({ items }: { items: Article[] }) {
  return items.length ? (
    <div className="grid gap-6 md:grid-cols-2 lg:grid-cols-3">
      {items.map((a) => (
        <Card key={a.id} a={a} />
      ))}
    </div>
  ) : (
    <p className="notice">Aucun article pour cette sélection.</p>
  );
}
export function Pager({
  page,
  total,
  go,
}: {
  page: number;
  total: number;
  go: (page: number) => void;
}) {
  if (total < 2) return null;
  const points = Array.from(new Set([0, page - 1, page, page + 1, total - 1]))
    .filter((i) => i >= 0 && i < total)
    .sort((a, b) => a - b);
  return (
    <nav className="pager" aria-label="Pagination">
      <button
        aria-label="Précédent"
        disabled={!page}
        onClick={() => go(page - 1)}
      >
        <ArrowLeft size={16} />
      </button>
      {points.map((p, i) => (
        <span key={p}>
          {p - points[i - 1] > 1 ? "… " : null}
          <button
            aria-current={p === page ? "page" : undefined}
            onClick={() => go(p)}
          >
            {p + 1}
          </button>
        </span>
      ))}
      <button
        aria-label="Suivant"
        disabled={page + 1 >= total}
        onClick={() => go(page + 1)}
      >
        <ArrowRight size={16} />
      </button>
    </nav>
  );
}
