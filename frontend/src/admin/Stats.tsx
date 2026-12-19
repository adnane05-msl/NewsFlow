import { useState } from "react";
import { Link } from "react-router-dom";
import {
  FileText,
  CheckCircle2,
  FilePenLine,
  MessagesSquare,
  ArrowRight,
  Database,
  Server,
  RefreshCw,
  Play,
  Plus,
  TrendingUp,
} from "lucide-react";
import { api } from "../api/client";
import { State, number, path } from "../components/News";
import type { Ranking } from "../types";
import { useApi } from "../hooks/useApi";
import { Confirm, feedback } from "./UI";

type Metrics = {
  mongoStatus: string;
  redisStatus: string;
  mongoLatencyMs: number;
  redisLatencyMs: number;
  redisKeys?: number;
  redisMemoryBytes?: number;
  cacheHits: number;
  cacheMisses: number;
  cacheHitRatio: number;
  mongoQueries: number;
  avg: number;
  p50: number;
  p95: number;
  p99: number;
  readCacheEnabled: boolean;
};
type DashboardData = {
  totalArticles: number;
  publishedArticles: number;
  draftArticles: number;
  totalAuthors: number;
  totalCategories: number;
  totalTags: number;
  totalComments: number;
  pendingComments: number;
  categoryStats: { categoryId: string; name: string; articleCount: number }[];
};
type Sample = {
  mode: string;
  avgMs: number;
  reads: number;
  hits: number;
  misses: number;
};
type Comparison = { requests: number; samples: Sample[] };
const dec = (n: number) =>
  n.toLocaleString("fr-FR", { maximumFractionDigits: 2 });
const ms = (n: number) => dec(n) + " ms";
function Bars({
  rows,
  unit = "",
}: {
  rows: [string, number][];
  unit?: string;
}) {
  const max = Math.max(...rows.map((r) => r[1]), 0.01);
  return (
    <div className="bars">
      {rows.map(([name, n]) => (
        <div key={name}>
          <span>{name}</span>
          <div>
            <i style={{ width: (100 * n) / max + "%" }} />
          </div>
          <b>
            {dec(n)}
            {unit}
          </b>
        </div>
      ))}
    </div>
  );
}
function Health({ m }: { m: Metrics }) {
  return (
    <div className="health">
      {(["mongo", "redis"] as const).map((k) => (
        <div key={k}>
          {k === "mongo" ? <Database size={19} /> : <Server size={19} />}
          <b>{k === "mongo" ? "MongoDB" : "Redis"}</b>
          <span
            className={
              "pill " + m[(k + "Status") as "mongoStatus" | "redisStatus"]
            }
          >
            {m[(k + "Status") as "mongoStatus" | "redisStatus"] === "UP"
              ? "En ligne"
              : "Hors ligne"}
          </span>
          <small>
            {ms(k === "mongo" ? m.mongoLatencyMs : m.redisLatencyMs)}
          </small>
        </div>
      ))}
    </div>
  );
}
export function Dashboard() {
  const stats = useApi<DashboardData>("/admin/dashboard"),
    health = useApi<Metrics>("/admin/metrics", 30000),
    top = useApi<Ranking>("/trending/hourly", 60000);
  return (
    <>
      <div className="toolbar">
        <h1>Tableau de bord</h1>
        <Link className="primary" to="/admin/articles?new=1">
          <Plus size={18} />
          Nouvel article
        </Link>
      </div>
      <State request={stats}>
        {(d) => (
          <>
            <div className="kpis">
              {(
                [
                  ["Articles", d.totalArticles, FileText, "articles"],
                  [
                    "Publiés",
                    d.publishedArticles,
                    CheckCircle2,
                    "articles?status=PUBLISHED",
                  ],
                  [
                    "Brouillons",
                    d.draftArticles,
                    FilePenLine,
                    "articles?status=DRAFT",
                  ],
                  ["Commentaires", d.totalComments, MessagesSquare, "comments"],
                ] as const
              ).map(([name, n, Icon, url]) => (
                <Link className="panel" key={name} to={"/admin/" + url}>
                  <Icon size={20} />
                  {name}
                  <strong>{number(n)}</strong>
                </Link>
              ))}
            </div>
            <div className="split">
              <div className="panel">
                <h2>Articles publiés par rubrique</h2>
                {d.categoryStats.length ? (
                  <Bars
                    rows={d.categoryStats.map((s) => [s.name, s.articleCount])}
                  />
                ) : (
                  <p>Aucune publication.</p>
                )}
              </div>
              <div className="stack">
                <div className="panel">
                  <h2>Rédaction</h2>
                  <Link className="pending" to="/admin/comments?status=PENDING">
                    <b>{number(d.pendingComments)}</b> en attente de modération{" "}
                    <ArrowRight size={16} />
                  </Link>
                  {(
                    [
                      ["Auteurs", d.totalAuthors, "authors"],
                      ["Rubriques", d.totalCategories, "categories"],
                      ["Tags", d.totalTags, "tags"],
                    ] as const
                  ).map(([name, n, url]) => (
                    <Link className="statline" key={name} to={"/admin/" + url}>
                      {name}
                      <b>{number(n)}</b>
                    </Link>
                  ))}
                </div>
                <div className="panel">
                  <h2>État des services</h2>
                  <State request={health}>{(m) => <Health m={m} />}</State>
                  <Link className="link" to="/admin/monitoring">
                    Voir le monitoring <ArrowRight size={15} />
                  </Link>
                </div>
              </div>
            </div>
          </>
        )}
      </State>
      <div className="panel">
        <h2>
          <TrendingUp size={19} />
          Les plus lus de l’heure
        </h2>
        <State request={top}>
          {(r) =>
            r.items.length ? (
              r.items.map((v) => (
                <Link
                  className="statline"
                  key={v.article.id}
                  target="_blank"
                  to={path(v.article) + "?trackView=false"}
                >
                  {v.rank}. {v.article.title}
                  <b>{number(v.hourlyViews)} vues</b>
                </Link>
              ))
            ) : (
              <p>Aucun classement disponible pour cette heure.</p>
            )
          }
        </State>
      </div>
    </>
  );
}
function gain(ref: number, n: number) {
  return ref ? dec((100 * (ref - n)) / ref) + " %" : "—";
}
function Results({ data }: { data: Comparison }) {
  const [off, cold, warm] = data.samples;
  if (!data.requests) return <p>Aucun article publié.</p>;
  if (warm.hits !== data.requests || cold.misses !== data.requests)
    return (
      <p className="warning">
        Cache incomplet. Comparaison non concluante, vérifiez Redis.
      </p>
    );
  const labels = ["Sans cache", "Cache froid", "Cache chaud"];
  return (
    <>
      <p>
        {data.requests} articles par série · Temps moyen de lecture côté serveur
      </p>
      <Bars
        rows={data.samples.map((s, i) => [labels[i], s.avgMs])}
        unit=" ms"
      />
      <div className="scroll">
        <table>
          <thead>
            <tr>
              <th>Scénario</th>
              <th>Hits / Misses</th>
              <th>Lectures MongoDB</th>
              <th>Gain de temps</th>
              <th>Réduction des lectures</th>
            </tr>
          </thead>
          <tbody>
            {data.samples.map((s, i) => (
              <tr key={s.mode}>
                <td>{labels[i]}</td>
                <td>
                  {s.hits} / {s.misses}
                </td>
                <td>{s.reads}</td>
                <td>{i ? gain(off.avgMs, s.avgMs) : "Référence"}</td>
                <td>{i ? gain(off.reads, s.reads) : "—"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
export function Monitor() {
  const req = useApi<Metrics>("/admin/metrics", 15000);
  const [busy, wait] = useState(false),
    [confirm, ask] = useState(false),
    [result, save] = useState<Comparison>(),
    [error, fail] = useState(""),
    [note, notify] = useState("");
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
  return (
    <>
      <div className="toolbar">
        <h1>Monitoring</h1>
        <button className="secondary-btn" onClick={req.retry}>
          <RefreshCw size={15} />
          Actualiser
        </button>
      </div>
      <p>
        Actualisation toutes les 15 secondes · Latences API sur les 1 000
        dernières requêtes hors administration
      </p>
      {error && !confirm && (
        <p role="alert" className="warning">
          {error}
        </p>
      )}
      {note && (
        <p role="status" className="success">
          {note}
        </p>
      )}
      <State request={req}>
        {(m) => (
          <>
            <div className="toolbar panel">
              <div>
                <b>Cache de lecture</b>{" "}
                <span className={"pill " + (m.readCacheEnabled ? "UP" : "")}>
                  {m.readCacheEnabled ? "Activé" : "Désactivé"}
                </span>
              </div>
              <div className="controls">
                <button
                  disabled={busy}
                  onClick={() =>
                    run(async () => {
                      await api.patch("/admin/cache/toggle", {
                        enabled: !m.readCacheEnabled,
                      });
                      req.retry();
                      notify("Mode de lecture mis à jour.");
                    })
                  }
                >
                  {m.readCacheEnabled ? "Désactiver" : "Activer"} le cache
                </button>
                <button
                  disabled={busy}
                  onClick={() => {
                    fail("");
                    ask(true);
                  }}
                >
                  Réinitialiser
                </button>
              </div>
            </div>
            {m.redisStatus !== "UP" && (
              <p className="warning">
                Redis indisponible. Les lectures utilisent MongoDB.
              </p>
            )}
            <div className="kpis">
              {[
                ["Cache hits", number(m.cacheHits)],
                ["Cache misses", number(m.cacheMisses)],
                ["Taux de succès", dec(m.cacheHitRatio) + " %"],
                ["Lectures MongoDB", number(m.mongoQueries)],
              ].map(([label, value]) => (
                <div className="panel" key={label}>
                  {label}
                  <strong>{value}</strong>
                </div>
              ))}
            </div>
            <div className="split">
              <div className="panel">
                <h2>Latences API</h2>
                <Bars
                  rows={[
                    ["Moyenne", m.avg],
                    ["P50", m.p50],
                    ["P95", m.p95],
                    ["P99", m.p99],
                  ]}
                  unit=" ms"
                />
              </div>
              <div className="panel">
                <h2>État des services</h2>
                <Health m={m} />
                <div className="statline">
                  Mémoire Redis
                  <b>
                    {m.redisMemoryBytes == null
                      ? "—"
                      : dec(m.redisMemoryBytes / 1048576) + " Mio"}
                  </b>
                </div>
                <div className="statline">
                  Clés Redis
                  <b>{m.redisKeys == null ? "—" : number(m.redisKeys)}</b>
                </div>
              </div>
            </div>
            <div className="panel">
              <div className="toolbar">
                <h2>Comparaison du cache</h2>
                <button
                  disabled={busy || m.redisStatus !== "UP"}
                  className="primary"
                  onClick={() =>
                    run(async () => {
                      save(undefined);
                      save((await api.post("/admin/cache/compare")).data);
                    })
                  }
                >
                  <Play size={15} />
                  Comparer
                </button>
              </div>
              <p>
                Trois lectures successives du même lot de cinq articles maximum.
                Les clés sont isolées et le réglage du site reste inchangé.
              </p>
              {result && <Results data={result} />}
            </div>
          </>
        )}
      </State>
      {confirm && (
        <Confirm
          text="Remettre à zéro les compteurs et latences de toutes les sessions ? Les données et les clés seront conservées."
          busy={busy}
          error={error}
          cancel={() => {
            if (!busy) {
              ask(false);
              fail("");
            }
          }}
          accept={() =>
            run(async () => {
              await api.post("/admin/metrics/reset");
              ask(false);
              save(undefined);
              req.retry();
              notify("Métriques réinitialisées.");
            })
          }
        />
      )}
    </>
  );
}
