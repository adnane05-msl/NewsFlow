import {
  useLocation,
  useParams,
  useSearchParams,
  Link,
} from "react-router-dom";
import { Search } from "lucide-react";
import { useApi } from "../hooks/useApi";
import type { Article, Author, Category, Page } from "../types";
import { Grid, number, Pager, State } from "../components/News";
function Filters({ categories }: { categories: Category[] }) {
  const [params, set] = useSearchParams();
  const tags = useApi<Category[]>("/tags?limit=300");
  const options: [string, string, Category[]][] = [
    ["category", "Toutes les rubriques", categories],
    ["tag", "Tous les tags", tags.data || []],
  ];
  return (
    <form
      key={params.toString()}
      className="filters"
      onSubmit={(e) => {
        e.preventDefault();
        const result = new URLSearchParams();
        new FormData(e.currentTarget).forEach((v, k) => {
          if (String(v).trim()) result.set(k, String(v).trim());
        });
        set(result);
      }}
    >
      <input
        name="q"
        type="search"
        aria-label="Mots-clés"
        placeholder="Titre, sujet, mot-clé…"
        defaultValue={params.get("q") || ""}
      />
      {options.map(([key, title, items]) => (
        <select
          key={key + items.length}
          name={key}
          aria-label={title}
          defaultValue={params.get(key) || ""}
        >
          <option value="">{title}</option>
          {items.map((c) => (
            <option key={c.id} value={c.slug}>
              {c.name}
            </option>
          ))}
        </select>
      ))}
      <select
        name="sort"
        aria-label="Trier"
        defaultValue={params.get("sort") || ""}
      >
        <option value="">Pertinence</option>
        <option value="publishedAt,desc">Plus récents</option>
        <option value="publishedAt,asc">Plus anciens</option>
      </select>
      <button className="primary">
        <Search size={17} />
        Rechercher
      </button>
      <Link className="link" to="/search">
        Effacer
      </Link>
    </form>
  );
}
function AuthorHeader({ id }: { id: string }) {
  const req = useApi<Author>("/authors/" + id);
  return (
    <State request={req}>
      {(a) => (
        <>
          <h1>{a.name}</h1>
          <p>{a.biography}</p>
        </>
      )}
    </State>
  );
}
export function Archive({ categories }: { categories: Category[] }) {
  const { slug, id } = useParams(),
    kind = useLocation().pathname.split("/")[1];
  const [params, set] = useSearchParams();
  const query = new URLSearchParams();
  for (const key of ["q", "category", "tag", "sort", "page"]) {
    const v = params.get(key);
    if (v) query.set(key, v);
  }
  const req = useApi<Page<Article>>(
    "/articles" +
      (kind === "search"
        ? "/search"
        : id
          ? "/author/" + id
          : slug
            ? "/" + kind + "/" + slug
            : "") +
      "?" +
      query,
  );
  const cat = categories.find((c) => c.slug === slug);
  const tag = req.data?.content[0]?.tags.find((t) => t.slug === slug);
  return (
    <>
      <div className="intro">
        <Link className="label" to="/">
          Accueil
        </Link>
        {id ? (
          <AuthorHeader id={id} />
        ) : (
          <h1>
            {kind === "search"
              ? "Recherche"
              : kind === "tag"
                ? "# " + (tag?.name || slug)
                : cat?.name || slug || "Toutes les actualités"}
          </h1>
        )}
        {cat && <p>{cat.description}</p>}
      </div>
      {kind === "search" && <Filters categories={categories} />}
      <State request={req}>
        {(d) => (
          <>
            <div className="flex justify-between items-center my-6">
              <b>
                {number(d.totalElements)} article
                {d.totalElements !== 1 ? "s" : ""}
              </b>
              {kind !== "search" && (
                <select
                  aria-label="Trier"
                  value={params.get("sort") || "publishedAt,desc"}
                  className={kind === "articles" ? "" : "hidden"}
                  onChange={(e) => set({ sort: e.target.value })}
                >
                  <option value="publishedAt,desc">Plus récents</option>
                  <option value="publishedAt,asc">Plus anciens</option>
                </select>
              )}
            </div>
            <Grid items={d.content} />
            <Pager
              page={d.page}
              total={d.totalPages}
              go={(p) => {
                const next = new URLSearchParams(params);
                next.set("page", String(p));
                set(next);
              }}
            />
          </>
        )}
      </State>
    </>
  );
}
