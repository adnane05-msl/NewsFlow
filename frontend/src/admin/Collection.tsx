import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { Pencil, Plus, Trash2, Search, Check, X } from "lucide-react";
import { api } from "../api/client";
import { State, Pager, number, date } from "../components/News";
import { useApi } from "../hooks/useApi";
import type { Page, Category, Author, Detail, Message } from "../types";
import { Confirm, Modal, feedback } from "./UI";

type Item = Partial<Detail & Category & Author & Message> & {
  id: string;
  email?: string;
  avatar?: string;
  featured?: boolean;
  breaking?: boolean;
};
type Change = { item: Item; action: "edit" | "delete" };
const labels: Record<string, string> = {
  PUBLISHED: "Publié",
  DRAFT: "Brouillon",
  PENDING: "En attente",
  APPROVED: "Approuvé",
  REJECTED: "Rejeté",
};
const names: Record<string, string> = {
  articles: "un article",
  authors: "un auteur",
  categories: "une rubrique",
  tags: "un tag",
};
function ArticleFields({ item }: { item: Item }) {
  const cats = useApi<Category[]>("/admin/categories"),
    tags = useApi<Category[]>("/admin/tags?limit=300");
  return (
    <>
      <label>
        Titre
        <input
          required
          name="title"
          minLength={5}
          maxLength={220}
          defaultValue={item.title}
        />
      </label>
      <label>
        Résumé
        <textarea
          name="summary"
          required
          minLength={10}
          maxLength={600}
          defaultValue={item.summary}
        />
      </label>
      <label>
        Contenu
        <textarea
          name="content"
          rows={7}
          required
          minLength={20}
          defaultValue={item.content}
        />
      </label>
      <div className="pair">
        <AuthorSelect item={item} />
        <State request={cats}>
          {(values) => (
            <label>
              Rubrique
              <select
                required
                name="categoryId"
                defaultValue={item.category?.id || ""}
              >
                <option value="">Choisir</option>
                {values.map((v) => (
                  <option key={v.id} value={v.id}>
                    {v.name}
                  </option>
                ))}
              </select>
            </label>
          )}
        </State>
      </div>
      <State request={tags}>
        {(values) => (
          <label>
            Tags · sélection multiple
            <select
              name="tagIds"
              multiple
              defaultValue={item.tags?.map((t) => t.id)}
            >
              {[
                ...values,
                ...(item.tags || []).filter(
                  (t) => !values.some((v) => v.id === t.id),
                ),
              ].map((v) => (
                <option key={v.id} value={v.id}>
                  {v.name}
                </option>
              ))}
            </select>
          </label>
        )}
      </State>
      <label>
        Image de couverture
        <input
          name="coverImage"
          maxLength={350}
          defaultValue={item.coverImage}
        />
      </label>
      <label>
        Statut
        <select name="status" defaultValue={item.status || "DRAFT"}>
          <option value="DRAFT">Brouillon</option>
          <option value="PUBLISHED">Publié</option>
        </select>
      </label>
      <div className="pair">
        <label>
          <input
            type="checkbox"
            name="featured"
            defaultChecked={item.featured}
          />{" "}
          À la une
        </label>
        <label>
          <input
            type="checkbox"
            name="breaking"
            defaultChecked={item.breaking}
          />{" "}
          Flash info
        </label>
      </div>
    </>
  );
}
function AuthorSelect({ item }: { item: Item }) {
  const [page, change] = useState(0);
  const req = useApi<Page<Author>>("/admin/authors?size=50&page=" + page);
  const [selected, select] = useState(item.author);
  return (
    <State request={req}>
      {(d) => (
        <div>
          <label>
            Auteur
            <select
              name="authorId"
              value={selected?.id || ""}
              required
              onChange={(e) =>
                select(d.content.find((a) => a.id === e.target.value))
              }
            >
              <option value="">Choisir</option>
              {selected && !d.content.some((a) => a.id === selected.id) && (
                <option value={selected.id}>{selected.name}</option>
              )}
              {d.content.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.name}
                </option>
              ))}
            </select>
          </label>
          {d.totalPages > 1 && (
            <div className="pages">
              <button
                type="button"
                disabled={!page}
                onClick={() => change(page - 1)}
              >
                ‹ Préc.
              </button>{" "}
              {page + 1}/{d.totalPages}{" "}
              <button
                type="button"
                disabled={page + 1 >= d.totalPages}
                onClick={() => change(page + 1)}
              >
                Suiv. ›
              </button>
            </div>
          )}
        </div>
      )}
    </State>
  );
}
function Editor({
  kind,
  item,
  close,
  done,
}: {
  kind: string;
  item: Item;
  close: () => void;
  done: () => void;
}) {
  const [busy, wait] = useState(false),
    [error, setError] = useState("");
  return (
    <Modal
      title={(item.id ? "Modifier " : "Créer ") + names[kind]}
      close={() => {
        if (!busy) close();
      }}
    >
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          const form = new FormData(e.currentTarget);
          if (
            kind === "articles" &&
            ["authorId", "categoryId", "tagIds"].some(
              (k) => !e.currentTarget.elements.namedItem(k),
            )
          ) {
            setError("Attendez le chargement des listes ou réessayez.");
            return;
          }
          const data: Record<string, unknown> = Object.fromEntries(
            [...form].map(([k, v]) => [k, String(v).trim()]),
          );
          if (kind === "articles")
            Object.assign(data, {
              tagIds: form.getAll("tagIds"),
              featured: form.has("featured"),
              breaking: form.has("breaking"),
            });
          wait(true);
          try {
            const url = "/admin/" + kind;
            if (item.id) await api.put(url + "/" + item.id, data);
            else await api.post(url, data);
            done();
          } catch (e) {
            setError(feedback(e));
          } finally {
            wait(false);
          }
        }}
      >
        {kind === "articles" ? (
          <ArticleFields item={item} />
        ) : (
          <label>
            Nom
            <input
              name="name"
              required
              minLength={2}
              maxLength={
                kind === "tags" ? 60 : kind === "categories" ? 80 : 100
              }
              defaultValue={item.name}
            />
          </label>
        )}
        {kind === "authors" ? (
          <>
            <label>
              Adresse e-mail
              <input
                name="email"
                type="email"
                required
                defaultValue={item.email}
              />
            </label>
            <label>
              Biographie
              <textarea
                name="biography"
                maxLength={500}
                defaultValue={item.biography}
              />
            </label>
            <label>
              Avatar
              <input name="avatar" maxLength={300} defaultValue={item.avatar} />
            </label>
          </>
        ) : (
          <label>
            Slug
            <input
              name="slug"
              maxLength={kind === "articles" ? 240 : kind === "tags" ? 80 : 100}
              placeholder="Généré automatiquement"
              defaultValue={item.slug}
            />
          </label>
        )}
        {kind === "categories" && (
          <label>
            Description
            <textarea
              name="description"
              maxLength={300}
              defaultValue={item.description}
            />
          </label>
        )}
        {error && (
          <p role="alert" className="warning">
            {error}
          </p>
        )}
        <div className="actions">
          <button type="button" disabled={busy} onClick={close}>
            Annuler
          </button>
          <button disabled={busy} className="primary">
            Enregistrer
          </button>
        </div>
      </form>
    </Modal>
  );
}
function CategoryFilter({ value }: { value: string }) {
  const req = useApi<Category[]>("/admin/categories");
  return (
    <select
      key={req.data?.length}
      name="categoryId"
      aria-label="Rubrique"
      defaultValue={value}
    >
      <option value="">Toutes les rubriques</option>
      {req.data?.map((c) => (
        <option value={c.id} key={c.id}>
          {c.name}
        </option>
      ))}
    </select>
  );
}
export function Collection({ kind, title }: { kind: string; title: string }) {
  const [params, set] = useSearchParams();
  const [modal, show] = useState<Change | undefined>(
      kind === "articles" && params.has("new")
        ? { action: "edit", item: { id: "" } }
        : undefined,
    ),
    [busy, wait] = useState(false),
    [error, fail] = useState(""),
    [note, notify] = useState("");
  const page = Math.max(0, Math.floor(Number(params.get("page")) || 0));
  const articles = kind === "articles",
    comments = kind === "comments",
    local = ["categories", "tags"].includes(kind);
  const base = "/admin/" + kind;
  const query = new URLSearchParams(params);
  query.delete("new");
  query.set("size", "12");
  if (local) {
    query.delete("page");
    query.set("limit", "300");
  }
  const req = useApi<Page<Item> | Item[]>(base + "?" + query);
  function closeEditor() {
    show(undefined);
    if (params.has("new")) {
      params.delete("new");
      set(params, { replace: true });
    }
  }
  function done(text: string, last = false) {
    closeEditor();
    notify(text);
    fail("");
    if (last && page > 0) {
      params.set("page", String(page - 1));
      set(params);
    }
    req.retry();
  }
  async function run(fn: () => Promise<void>) {
    wait(true);
    fail("");
    notify("");
    try {
      await fn();
    } catch (e) {
      fail(feedback(e));
    } finally {
      wait(false);
    }
  }
  const statuses = articles
    ? ["PUBLISHED", "DRAFT"]
    : ["PENDING", "APPROVED", "REJECTED"];
  function changeStatus(id: string, status: string) {
    run(async () => {
      await api.patch(
        base + "/" + id + (articles ? "/publish" : "/status"),
        articles ? undefined : { status },
      );
      done("Statut mis à jour.", lastRow());
    });
  }
  function lastRow() {
    return (
      req.data &&
      !Array.isArray(req.data) &&
      req.data.content.length === 1 &&
      !!params.get("status")
    );
  }
  return (
    <>
      <div className="toolbar">
        <h1>{title}</h1>
        {!comments && (
          <button
            className="primary"
            onClick={() => {
              fail("");
              notify("");
              show({ action: "edit", item: { id: "" } });
            }}
          >
            <Plus size={17} />
            Créer {names[kind]}
          </button>
        )}
      </div>
      {(articles || comments || kind === "tags") && (
        <form
          key={params.toString()}
          className="bar"
          onSubmit={(e) => {
            e.preventDefault();
            const next = new URLSearchParams();
            new FormData(e.currentTarget).forEach((v, k) => {
              if (v) next.set(k, String(v).trim());
            });
            set(next);
            notify("");
          }}
        >
          {!comments && (
            <input
              type="search"
              name="q"
              placeholder={articles ? "Titre ou slug…" : "Rechercher un tag…"}
              defaultValue={params.get("q") || ""}
            />
          )}
          {articles && (
            <CategoryFilter value={params.get("categoryId") || ""} />
          )}
          {(articles || comments) && (
            <select
              name="status"
              aria-label="Statut"
              defaultValue={params.get("status") || ""}
            >
              <option value="">Tous les statuts</option>
              {statuses.map((v) => (
                <option key={v} value={v}>
                  {labels[v]}
                </option>
              ))}
            </select>
          )}
          <button className="secondary-btn">
            <Search size={16} />
            Filtrer
          </button>
          <button type="button" onClick={() => set({})}>
            Effacer
          </button>
        </form>
      )}
      {note && (
        <p role="status" className="success">
          {note}
        </p>
      )}
      {error && !modal && (
        <p role="alert" className="warning">
          {error}
        </p>
      )}
      <State request={req}>
        {(d) => {
          const list = Array.isArray(d)
            ? d.slice(page * 12, page * 12 + 12)
            : d.content;
          const total = Array.isArray(d) ? d.length : d.totalElements;
          return (
            <div className="panel">
              <div className="table-count">
                {number(total)} résultat{total === 1 ? "" : "s"}
              </div>
              {!list.length ? (
                <p className="notice">Aucun résultat.</p>
              ) : (
                <div className="scroll">
                  <table>
                    <thead>
                      <tr>
                        <th>
                          {articles
                            ? "Titre"
                            : comments
                              ? "Commentaire"
                              : "Nom"}
                        </th>
                        <th>
                          {articles
                            ? "Rubrique"
                            : comments
                              ? "Auteur"
                              : kind === "authors"
                                ? "E-mail"
                                : "Slug"}
                        </th>
                        {(articles || comments) && <th>Statut</th>}
                        <th>Actions</th>
                      </tr>
                    </thead>
                    <tbody>
                      {list.map((row) => (
                        <tr key={row.id}>
                          <td>
                            <b>{row.title || row.content || row.name}</b>
                            {(row.publishedAt || row.createdAt) && (
                              <small>
                                {date(row.publishedAt || row.createdAt!)}
                              </small>
                            )}
                          </td>
                          <td>
                            {row.category?.name ||
                              row.username ||
                              row.email ||
                              row.slug}
                          </td>
                          {(articles || comments) && (
                            <td>
                              <span className={"pill " + row.status}>
                                {labels[row.status!]}
                              </span>
                            </td>
                          )}
                          <td>
                            <div className="controls">
                              {articles && row.status === "DRAFT" && (
                                <button
                                  disabled={busy}
                                  onClick={() =>
                                    changeStatus(row.id, "PUBLISHED")
                                  }
                                >
                                  Publier
                                </button>
                              )}
                              {comments ? (
                                <>
                                  {row.status !== "APPROVED" && (
                                    <button
                                      aria-label="Approuver"
                                      disabled={busy}
                                      onClick={() =>
                                        changeStatus(row.id, "APPROVED")
                                      }
                                    >
                                      <Check size={18} />
                                    </button>
                                  )}
                                  {row.status !== "REJECTED" && (
                                    <button
                                      aria-label="Rejeter"
                                      disabled={busy}
                                      onClick={() =>
                                        changeStatus(row.id, "REJECTED")
                                      }
                                    >
                                      <X size={18} />
                                    </button>
                                  )}
                                </>
                              ) : (
                                <button
                                  aria-label="Modifier"
                                  disabled={busy}
                                  onClick={() =>
                                    run(async () =>
                                      show({
                                        item: (
                                          await api.get(base + "/" + row.id)
                                        ).data,
                                        action: "edit",
                                      }),
                                    )
                                  }
                                >
                                  <Pencil size={16} />
                                </button>
                              )}
                              <button
                                className="remove"
                                disabled={busy}
                                aria-label="Supprimer"
                                onClick={() => {
                                  fail("");
                                  show({ item: row, action: "delete" });
                                }}
                              >
                                <Trash2 size={16} />
                              </button>
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
              <Pager
                page={page}
                total={Math.ceil(total / 12)}
                go={(n) => {
                  params.set("page", String(n));
                  set(params);
                  window.scrollTo(0, 0);
                }}
              />
              {modal?.action === "delete" && (
                <Confirm
                  text={
                    "Supprimer définitivement « " +
                    (modal.item.title ||
                      modal.item.name ||
                      modal.item.content) +
                    " »" +
                    (articles ? " et tous ses commentaires" : "") +
                    " ?"
                  }
                  busy={busy}
                  error={error}
                  cancel={() => {
                    if (!busy) {
                      show(undefined);
                      fail("");
                    }
                  }}
                  accept={() =>
                    run(async () => {
                      await api.delete(base + "/" + modal.item.id);
                      done("Suppression effectuée.", list.length === 1);
                    })
                  }
                />
              )}
            </div>
          );
        }}
      </State>
      {modal?.action === "edit" && (
        <Editor
          kind={kind}
          item={modal.item}
          close={closeEditor}
          done={() => done("Enregistrement effectué.")}
        />
      )}
    </>
  );
}
