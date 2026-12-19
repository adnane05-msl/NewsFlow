import { Link, useSearchParams } from "react-router-dom";
import {
  ArrowRight,
  ChevronLeft,
  ChevronRight,
  TrendingUp,
  Radio,
  Eye,
} from "lucide-react";
import { useState } from "react";
import type { Article, Home, Ranking, Page } from "../types";
import { useApi } from "../hooks/useApi";
import {
  Card,
  State,
  Grid,
  Cover,
  Meta,
  path,
  number,
  Pager,
} from "../components/News";
function Breaking({ items }: { items: Article[] }) {
  const [i, set] = useState(0);
  if (!items.length) return null;
  const a = items[i % items.length];
  return (
    <div className="breaking">
      <strong>
        <Radio size={17} />
        Flash info
      </strong>
      <Link to={path(a)}>{a.title}</Link>
      <button
        aria-label="Info précédente"
        onClick={() => set((i + items.length - 1) % items.length)}
      >
        <ChevronLeft size={18} />
      </button>
      <button
        aria-label="Info suivante"
        onClick={() => set((i + 1) % items.length)}
      >
        <ChevronRight size={18} />
      </button>
    </div>
  );
}
export function Popular({
  side = false,
  latest = [],
}: {
  side?: boolean;
  latest?: Article[];
}) {
  const request = useApi<Ranking>("/trending/hourly", 60000);
  const Tag = side ? "h2" : "h1";
  return (
    <aside className={side ? "ranking" : "ranking full"}>
      <Tag>
        <TrendingUp size={24} />
        Les plus lus de l’heure
      </Tag>
      <State request={request}>
        {(r) => (
          <>
            {r.items.length ? (
              <>
                <p className="muted">
                  Depuis{" "}
                  {new Date(r.hourUtc).toLocaleTimeString("fr-FR", {
                    hour: "2-digit",
                    minute: "2-digit",
                  })}{" "}
                  · Heure locale
                </p>
                {r.items.map(
                  ({ rank, article: a, hourlyViews, totalViews }) => (
                    <Link className="row" key={a.id} to={path(a)}>
                      <b>{String(rank).padStart(2, "0")}</b>
                      {!side && <Cover a={a} />}
                      <div>
                        <span className="label">{a.category.name}</span>
                        <h3>{a.title}</h3>
                        <div className="meta">
                          <Eye size={14} />
                          {number(hourlyViews)} cette heure{" "}
                          {!side && " · " + number(totalViews) + " au total"}
                        </div>
                      </div>
                    </Link>
                  ),
                )}
              </>
            ) : (
              <p className="muted">
                Aucun classement disponible pour cette heure.
              </p>
            )}
            {side ? (
              <Link className="link" to="/trending">
                Tout le classement <ArrowRight size={16} />
              </Link>
            ) : (
              <Link className="link" to="/articles">
                Parcourir les actualités <ArrowRight size={16} />
              </Link>
            )}
          </>
        )}
      </State>
      {side && latest.length > 0 && (request.data?.items.length ?? 0) < 4 && (
        <section className="feed">
          <h2>
            <i />
            En continu
          </h2>
          {latest.slice(0, 4).map((a) => (
            <Link key={a.id} className="row" to={path(a)}>
              <time>
                {new Date(a.publishedAt).toLocaleTimeString("fr-FR", {
                  hour: "2-digit",
                  minute: "2-digit",
                })}
              </time>
              <h3>{a.title}</h3>
            </Link>
          ))}
        </section>
      )}
    </aside>
  );
}
function Latest() {
  const [params, set] = useSearchParams();
  const page = Number(params.get("page")) || 0;
  const req = useApi<Page<Article>>(
    "/articles?size=6&page=" + Math.max(0, Math.floor(page)),
  );
  return (
    <section id="latest">
      <h2 className="heading">
        Dernières actualités
        <Link to="/articles">
          Tout voir <ArrowRight size={16} />
        </Link>
      </h2>
      <State request={req}>
        {(d) => (
          <>
            <Grid items={d.content} />
            <Pager
              page={d.page}
              total={d.totalPages}
              go={(p) => {
                set({ page: String(p) });
                setTimeout(
                  () => document.getElementById("latest")?.scrollIntoView(),
                  60,
                );
              }}
            />
          </>
        )}
      </State>
    </section>
  );
}
export function HomePage() {
  const req = useApi<Home>("/homepage");
  return (
    <State request={req}>
      {(h) => {
        const a = h.featuredArticle || h.latestArticles[0];
        return (
          <>
            <Breaking items={h.breakingArticles} />
            <div className="columns">
              <div>
                {a && (
                  <Link className="hero" to={path(a)}>
                    <Cover a={a} large />
                    <div className="lead">
                      <div className="flex items-center gap-3">
                        <strong>À la une</strong>
                        <span>{a.category.name}</span>
                      </div>
                      <h1>{a.title}</h1>
                      <p>{a.summary}</p>
                      <div className="flex flex-wrap items-center gap-x-4">
                        <b>{a.author.name}</b>
                        <Meta a={a} />
                      </div>
                    </div>
                  </Link>
                )}
                <div className="secondary">
                  {h.secondaryArticles.slice(0, 2).map((item) => (
                    <Card key={item.id} a={item} compact />
                  ))}
                </div>
              </div>
              <Popular side latest={h.latestArticles} />
            </div>
            <Latest />
            {h.categorySections
              .filter((s) => s.articles.length)
              .map((s) => (
                <section key={s.category.id}>
                  <h2 className="heading">
                    {s.category.name}
                    <Link to={"/category/" + s.category.slug}>
                      Tout voir <ArrowRight size={16} />
                    </Link>
                  </h2>
                  <Grid items={s.articles.slice(0, 3)} />
                </section>
              ))}
          </>
        );
      }}
    </State>
  );
}
