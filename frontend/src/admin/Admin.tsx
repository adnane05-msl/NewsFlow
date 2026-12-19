import { useEffect, useState } from "react";
import {
  Link,
  Navigate,
  NavLink,
  Route,
  Routes,
  useLocation,
  useNavigate,
} from "react-router-dom";
import {
  LayoutDashboard,
  FileText,
  Users,
  Layers,
  Tags,
  MessagesSquare,
  Activity,
  LogOut,
  ArrowUpRight,
  Menu,
  X,
  LockKeyhole,
  ArrowRight,
} from "lucide-react";
import { api } from "../api/client";
import { Dashboard, Monitor } from "./Stats";
import { Collection } from "./Collection";
import "./admin.css";

const key = "newsflow.admin";
type Profile = { name: string; role: string };
type Session = { token: string; until: number };
function read(): Session | null {
  try {
    const s = JSON.parse(sessionStorage.getItem(key) || "null");
    return s?.token && s.until > Date.now() ? s : null;
  } catch {
    return null;
  }
}
function protectedUrl(url = "") {
  return url.startsWith("/admin/") || url === "/auth/me";
}
api.interceptors.request.use((config) => {
  if (protectedUrl(config.url)) {
    const s = read();
    if (s) config.headers.Authorization = "Bearer " + s.token;
  }
  return config;
});
api.interceptors.response.use(
  (r) => r,
  (e) => {
    if (
      protectedUrl(e.config?.url) &&
      [401, 403].includes(e.response?.status)
    ) {
      const s = read();
      if (!s || e.config.headers.Authorization === "Bearer " + s.token)
        window.dispatchEvent(new Event("session-end"));
    }
    return Promise.reject(e);
  },
);
const sections = [
  ["", "Tableau de bord", LayoutDashboard],
  ["articles", "Articles", FileText],
  ["authors", "Auteurs", Users],
  ["categories", "Rubriques", Layers],
  ["tags", "Tags", Tags],
  ["comments", "Commentaires", MessagesSquare],
  ["monitoring", "Monitoring", Activity],
] as const;
function Logo() {
  return (
    <Link to="/" className="brand">
      News<span>Flow</span>
    </Link>
  );
}
export default function Admin() {
  const [user, setUser] = useState<Profile>(),
    [pending, check] = useState(!!read()),
    [busy, wait] = useState(false),
    [message, notify] = useState(""),
    [menu, open] = useState(false);
  const nav = useNavigate(),
    loc = useLocation();
  const current = loc.pathname.split("/")[2] || "";
  function clear(reason: string) {
    sessionStorage.removeItem(key);
    setUser(undefined);
    notify(reason);
    check(false);
  }
  useEffect(() => {
    const expire = () => clear("Session expirée. Veuillez vous reconnecter.");
    window.addEventListener("session-end", expire);
    const controller = new AbortController();
    if (read())
      api
        .get<Profile>("/auth/me", { signal: controller.signal })
        .then(({ data }) => {
          if (data.role === "ROLE_ADMIN" && read()) setUser(data);
          else expire();
        })
        .catch(() => {
          if (!controller.signal.aborted) expire();
        })
        .finally(() => check(false));
    return () => {
      controller.abort();
      window.removeEventListener("session-end", expire);
    };
  }, []);
  useEffect(() => {
    if (!user) return;
    const timer = setTimeout(
      () => clear("Session expirée. Veuillez vous reconnecter."),
      Math.max(0, (read()?.until || 0) - Date.now()),
    );
    return () => clearTimeout(timer);
  }, [user]);
  useEffect(() => {
    open(false);
    window.scrollTo(0, 0);
    document.title =
      (sections.find((s) => s[0] === current)?.[1] || "Connexion") +
      " · NewsFlow";
  }, [current]);
  if (pending) return <div className="notice">Vérification de la session…</div>;
  if (!user) {
    if (current !== "login")
      return (
        <Navigate
          to="/admin/login"
          replace
          state={{ from: loc.pathname + loc.search }}
        />
      );
    return (
      <div className="office sign">
        <div className="sign-art">
          <Logo />
          <div>
            <span>ESPACE RÉDACTION</span>
            <h1>Le journal, côté rédaction.</h1>
          </div>
        </div>
        <div className="sign-form">
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              const data = Object.fromEntries(new FormData(e.currentTarget));
              wait(true);
              notify("");
              try {
                const { data: r } = await api.post<{
                  token: string;
                  expiresIn: number;
                  admin: Profile;
                }>("/auth/login", data);
                if (r.admin.role !== "ROLE_ADMIN") throw Error();
                sessionStorage.setItem(
                  key,
                  JSON.stringify({
                    token: r.token,
                    until: Date.now() + r.expiresIn,
                  }),
                );
                setUser(r.admin);
              } catch {
                notify(
                  "Connexion impossible. Vérifiez vos identifiants ou réessayez plus tard.",
                );
              } finally {
                wait(false);
              }
            }}
          >
            <LockKeyhole className="emblem" />
            <h1>Connexion</h1>
            <p>Accès réservé à la rédaction de NewsFlow.</p>
            <label>
              Adresse e-mail
              <input
                name="email"
                type="email"
                autoComplete="username"
                required
              />
            </label>
            <label>
              Mot de passe
              <input
                name="password"
                type="password"
                autoComplete="current-password"
                required
              />
            </label>
            {message && (
              <p className="warning" role="alert">
                {message}
              </p>
            )}
            <button disabled={busy} className="primary">
              Se connecter <ArrowRight size={18} />
            </button>
            <Link className="link" to="/">
              Retour au journal
            </Link>
          </form>
        </div>
      </div>
    );
  }
  if (current === "login") {
    const from = loc.state?.from;
    return (
      <Navigate
        replace
        to={
          typeof from === "string" &&
          from.startsWith("/admin/") &&
          !from.startsWith("/admin/login")
            ? from
            : "/admin"
        }
      />
    );
  }
  return (
    <div className="office shell">
      <aside className={menu ? "expanded" : ""}>
        <Logo />
        <small>RÉDACTION</small>
        <nav>
          {sections.map(([slug, name, Icon]) => (
            <NavLink
              key={slug}
              to={"/admin" + (slug ? "/" + slug : "")}
              end
              onClick={() => open(false)}
            >
              <Icon size={19} />
              {name}
            </NavLink>
          ))}
        </nav>
        <button
          className="logout"
          onClick={() => {
            clear("");
            nav("/admin/login", { replace: true });
          }}
        >
          <LogOut size={18} />
          Déconnexion
        </button>
      </aside>
      <div className="desk">
        <div className="topbar">
          <button
            aria-label="Menu"
            aria-expanded={menu}
            onClick={() => open(!menu)}
          >
            {menu ? <X /> : <Menu />}
          </button>
          <b>Administration</b>
          <Link to="/" target="_blank">
            Voir le journal <ArrowUpRight size={16} />
          </Link>
          <strong>{user.name.slice(0, 1)}</strong>
          <span>{user.name}</span>
        </div>
        <main>
          <Routes>
            <Route index element={<Dashboard />} />
            <Route path="monitoring" element={<Monitor />} />
            {sections.slice(1, 6).map(([slug, name]) => (
              <Route
                key={slug}
                path={slug}
                element={<Collection key={slug} kind={slug} title={name} />}
              />
            ))}
            <Route path="*" element={<Navigate replace to="/admin" />} />
          </Routes>
        </main>
      </div>
    </div>
  );
}
