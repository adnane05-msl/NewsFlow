import { createRoot } from "react-dom/client";
import {
  BrowserRouter,
  Routes,
  Route,
  Link,
  NavLink,
  useLocation,
  useNavigate,
} from "react-router-dom";
import { lazy, Suspense, useEffect, useState } from "react";
import {
  Search,
  Sun,
  Moon,
  Menu,
  X,
  TrendingUp,
  Newspaper,
} from "lucide-react";
import "@fontsource-variable/inter/index.css";
import "@fontsource-variable/merriweather/index.css";
import "./style.css";
import { useApi } from "./hooks/useApi";
import { HomePage, Popular } from "./pages/Home";
import { Archive } from "./pages/Archive";
import { Story } from "./pages/Story";
import type { Category } from "./types";
const Admin = lazy(() => import("./admin/Admin"));
function Brand() {
  return (
    <Link className="brand" to="/">
      News<span>Flow</span>
    </Link>
  );
}
function App() {
  const { pathname, search } = useLocation(),
    navigate = useNavigate();
  const [menu, open] = useState(false),
    [dark, theme] = useState(() => localStorage.getItem("theme") === "dark");
  const categories = useApi<Category[]>("/categories");
  const cats = categories.data || [];
  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    localStorage.setItem("theme", dark ? "dark" : "light");
  }, [dark]);
  useEffect(() => {
    open(false);
    window.scrollTo(0, 0);
    document.title = "NewsFlow — L’actualité en continu";
  }, [pathname, search]);
  const links = cats.map((c) => (
    <NavLink key={c.id} to={"/category/" + c.slug}>
      <span className="long-name">{c.name}</span>
      <span className="short-name">{c.name.split(" & ")[0]}</span>
    </NavLink>
  ));
  return (
    <>
      <a className="sr-only focus:not-sr-only" href="#main">
        Aller au contenu
      </a>
      <header>
        <div className="mast">
          <div className="wrap flex items-center justify-between gap-5">
            <button
              aria-expanded={menu}
              aria-label="Rubriques"
              className="mobile"
              onClick={() => open(!menu)}
            >
              {menu ? <X /> : <Menu />}
            </button>
            <Brand />
            <div className="tools">
              <Link to="/trending">
                <TrendingUp size={17} />
                Populaires
              </Link>
              <form
                role="search"
                onSubmit={(e) => {
                  e.preventDefault();
                  navigate(
                    "/search?q=" +
                      encodeURIComponent(
                        String(new FormData(e.currentTarget).get("q")).trim(),
                      ),
                  );
                }}
              >
                <input
                  key={search}
                  type="search"
                  name="q"
                  aria-label="Rechercher"
                  placeholder="Rechercher"
                  defaultValue={new URLSearchParams(search).get("q") || ""}
                />
                <button aria-label="Lancer la recherche">
                  <Search size={19} />
                </button>
              </form>
              <button
                className="mobile"
                aria-label="Recherche"
                onClick={() => navigate("/search")}
              >
                <Search />
              </button>
              <button
                aria-label="Changer de thème"
                aria-pressed={dark}
                onClick={() => theme(!dark)}
              >
                {dark ? <Sun size={20} /> : <Moon size={20} />}
              </button>
            </div>
          </div>
        </div>
        <nav
          aria-label="Navigation principale"
          className={"sections " + (menu ? "opened" : "")}
          onClick={() => open(false)}
        >
          <div className="wrap">
            <NavLink to="/">Accueil</NavLink>
            <NavLink to="/articles">Actualités</NavLink>
            {links}
            <NavLink className="mobile" to="/trending">
              Populaires
            </NavLink>
          </div>
        </nav>
      </header>
      <main id="main" className="wrap">
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/trending" element={<Popular />} />
          {[
            "articles",
            "search",
            "category/:slug",
            "tag/:slug",
            "author/:id",
          ].map((route) => (
            <Route
              key={route}
              path={"/" + route}
              element={<Archive categories={cats} />}
            />
          ))}
          <Route path="/article/:slug" element={<Story key={pathname} />} />
          <Route
            path="*"
            element={
              <div className="notice">
                <Newspaper className="mx-auto" />
                <h1>404 · Page introuvable</h1>
                <Link className="link" to="/">
                  Retour à l’accueil
                </Link>
              </div>
            }
          />
        </Routes>
      </main>
      <footer>
        <div className="wrap">
          <Brand />
          <div className="flex flex-wrap gap-5 my-6">{links}</div>
          <div className="flex flex-wrap gap-x-5 gap-y-3 border-t border-slate-700 pt-5">
            <span className="mr-auto">NewsFlow</span>
            <Link to="/articles">Toutes les actualités</Link>
            <Link to="/trending">Populaires</Link>
            <a href="http://localhost:8080/swagger-ui.html">API Swagger</a>
          </div>
        </div>
      </footer>
    </>
  );
}
// One mount per slug. Theme, menus and comments never remount the story.
createRoot(document.getElementById("root")!).render(
  <BrowserRouter>
    <Routes>
      <Route
        path="/admin/*"
        element={
          <Suspense fallback={<div className="skeleton" />}>
            <Admin />
          </Suspense>
        }
      />
      <Route path="*" element={<App />} />
    </Routes>
  </BrowserRouter>,
);
