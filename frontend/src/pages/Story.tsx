import { useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { Link2, Share2, Send } from "lucide-react";
import { useApi } from "../hooks/useApi";
import { publish, errorMessage } from "../api/client";
import type { Detail, Message, Page, Article } from "../types";
import { State, Pager, Grid, Meta, Cover, date } from "../components/News";
import { Popular } from "./Home";
function Comments({ id }: { id: string }) {
  const [page, setPage] = useState(0),
    [message, change] = useState(""),
    [feedback, notify] = useState(""),
    [busy, wait] = useState(false);
  const req = useApi<Page<Message>>(
    "/articles/" + id + "/comments?page=" + page,
  );
  return (
    <section id="comments">
      <h2 className="heading">Commentaires {req.data?.totalElements}</h2>
      <form
        className="comment"
        onSubmit={async (e) => {
          e.preventDefault();
          const form = e.currentTarget;
          const name = String(new FormData(form).get("username")).trim();
          if (name.length < 2 || message.trim().length < 3) {
            notify("Indiquez un nom et un commentaire valides.");
            return;
          }
          wait(true);
          try {
            const result = await publish(id, name, message.trim());
            change("");
            form.reset();
            if (result.status === "APPROVED") {
              notify("Votre commentaire est publié.");
              if (page) setPage(0);
              else req.retry();
            } else
              notify("Merci, votre commentaire est en attente de modération.");
          } catch (err) {
            notify(errorMessage(err));
          } finally {
            wait(false);
          }
        }}
      >
        <label>
          Pseudonyme
          <input
            required
            minLength={2}
            maxLength={50}
            name="username"
            placeholder="Votre nom"
          />
        </label>
        <label>
          Commentaire
          <textarea
            rows={4}
            required
            minLength={3}
            maxLength={1000}
            value={message}
            onChange={(e) => change(e.target.value)}
            placeholder="Partagez votre point de vue…"
          />
        </label>
        <div className="flex items-center justify-between">
          <small>{message.length} / 1 000</small>
          <button disabled={busy} className="primary">
            <Send size={16} />
            Publier
          </button>
        </div>
        <p role="status">{feedback}</p>
      </form>
      <State request={req}>
        {(d) => (
          <>
            {!d.totalElements && (
              <p className="notice">Soyez le premier à réagir.</p>
            )}
            {d.content.map((m) => (
              <div key={m.id} className="message">
                <b>{m.username}</b> <small>{date(m.createdAt)}</small>
                <p>{m.content}</p>
              </div>
            ))}
            <Pager
              page={page}
              total={d.totalPages}
              go={(p) => {
                setPage(p);
                document.getElementById("comments")?.scrollIntoView();
              }}
            />
          </>
        )}
      </State>
    </section>
  );
}
function Body({ a }: { a: Detail }) {
  const related = useApi<Article[]>("/articles/" + a.id + "/related");
  const [status, set] = useState("");
  async function share(native: boolean) {
    try {
      if (native && navigator.share) {
        await navigator.share({ title: a.title, url: location.href });
        return;
      }
      await navigator.clipboard.writeText(location.href);
      set("Lien copié");
    } catch (e) {
      if ((e as Error).name !== "AbortError")
        set("Copiez l’adresse depuis votre navigateur.");
    }
  }
  return (
    <>
      <div className="crumb">
        <Link to="/">Accueil</Link> /{" "}
        <Link to={"/category/" + a.category.slug}>{a.category.name}</Link> /{" "}
        {a.title}
      </div>
      <div className="columns">
        <article>
          <Link className="label" to={"/category/" + a.category.slug}>
            {a.category.name}
          </Link>
          <h1>{a.title}</h1>
          <p className="summary">{a.summary}</p>
          <div className="byline">
            <Link to={"/author/" + a.author.id}>
              <strong>
                {a.author.name
                  .split(" ")
                  .map((w) => w[0])
                  .slice(0, 2)
                  .join("")}
              </strong>
              {a.author.name}
            </Link>
            <Meta a={a} />
            <button aria-label="Copier le lien" onClick={() => share(false)}>
              <Link2 size={20} />
            </button>
            <button aria-label="Partager" onClick={() => share(true)}>
              <Share2 size={19} />
            </button>
          </div>
          <small role="status">{status}</small>
          <Cover a={a} large />
          <div className="prose">
            {a.content.split(/\n+/).map((line, i) => (
              <p key={i}>{line}</p>
            ))}
          </div>
          <div className="flex flex-wrap gap-2">
            {a.tags.map((t) => (
              <Link className="tag" key={t.id} to={"/tag/" + t.slug}>
                # {t.name}
              </Link>
            ))}
          </div>
          <Comments id={a.id} />
        </article>
        <Popular side />
      </div>
      <State request={related}>
        {(items) =>
          items.length ? (
            <section>
              <h2 className="heading">À lire aussi</h2>
              <Grid items={items} />
            </section>
          ) : null
        }
      </State>
    </>
  );
}
export function Story() {
  const { slug } = useParams();
  const [params] = useSearchParams();
  // Capture tracking once per navigation; changing local state never triggers another view.
  const [endpoint] = useState(
    () =>
      "/articles/" +
      slug +
      "?trackView=" +
      (params.get("trackView") !== "false"),
  );
  const req = useApi<Detail>(endpoint);
  return <State request={req}>{(a) => <Body a={a} />}</State>;
}
