# Design System et Architecture UI/UX — NewsFlow

## 1. Direction artistique et identité éditoriale

**NewsFlow** adopte une esthétique de **presse internationale moderne** (inspiration sobre type *Financial Times* / *Reuters* / *The Economist*, sans surcharge visuelle ni dégradés artificiels) :
- Lisibilité maximale grâce au contraste fort et à une hiérarchie typographique marquée (empattement éditorial pour les titres, sans-serif nette pour l'interface et les métadonnées).
- Densité d'information maîtrisée : grilles structurées, cartes épurées, ombres subtiles, bordures fines.
- **Mode clair** par défaut (fond `#F1F5F9` / cartes `#FFFFFF`) + **mode sombre** optionnel via bouton dans le header (persistance `localStorage`).

---

## 2. Tokens visuels (Palette & Typographie)

### 2.1 Palette de couleurs
| Rôle | Couleur Hex | Usage principal |
| :--- | :--- | :--- |
| **Bleu nuit principal** | `#0F172A` | Header éditorial, titres principaux (mode clair), fond du mode sombre, sidebar admin |
| **Bleu accent** | `#2563EB` | Liens actifs, boutons primaires, badges de catégorie, focus clavier |
| **Rouge alerte / Urgent** | `#DC2626` | Bandeau *Breaking News*, indicateur LIVE, actions de suppression admin |
| **Fond clair** | `#F1F5F9` | Arrière-plan global de l'application (mode clair) |
| **Surface / Carte** | `#FFFFFF` | Cartes d'articles, panneaux admin, modales, barre de navigation |
| **Texte secondaire** | `#64748B` | Dates, temps de lecture, compteurs de vues, légendes, sous-titres |
| **Bordures subtiles** | `#E2E8F0` | Séparateurs éditoriaux et contours de cartes |

### 2.2 Typographie (Google Fonts / locale)
- **Titres éditoriaux (`font-serif`)** : `Merriweather` (graisses `700`, `900`) — utilisé pour le titre À la une, les titres d'articles et les rubriques majeures.
- **Interface & corps de texte (`font-sans`)** : `Inter` (graisses `400`, `500`, `600`, `700`) — utilisé pour la navigation, les métadonnées, les tableaux admin et le corps d'article confortable (`max-w-[68ch]`, interlignage `1.75`).

---

## 3. Architecture des pages et wireframes structurels

### 3.1 Header global (sticky, accessible au clavier)
1. **Ligne supérieure** : Logo typographique **NewsFlow**, date du jour, lien discret « Espace Rédaction / Admin », bouton bascule thème clair/sombre.
2. **Ligne principale** : Menu horizontal des rubriques (scrollable sur tablette, tiroir mobile hamburger sur smartphone) + barre de recherche extensible / champ direct avec soumission vers `/search?q=...`.
3. **Bandeau « Informations importantes »** : barre fine `#DC2626` (ou accent rouge sur fond `#0F172A`) affichant les titres marqués `breaking: true` avec lien direct vers l'article.

### 3.2 Page d'accueil (`/`)
- **Grille éditoriale haute (12 colonnes sur desktop)** :
  - **8 colonnes** : Grand article *À la une* (image 16:9, badge rubrique, titre Merriweather XL, résumé, auteur + vues) + 2 articles secondaires en dessous.
  - **4 colonnes** : Sidebar **« Les plus lus de l'heure »** (classement numéroté `01` à `10`, titre concis, badge vues horaires, heure UTC convertie en local, lien vers `/trending`).
- **Grille des dernières actualités** : cartes 3 colonnes avec image, rubrique, titre, résumé tronqué à 2 lignes, date relative et vues + pagination.
- **Blocs par rubrique** : sections dédiées aux principales rubriques avec lien « Voir tout → ».
- **Footer professionnel** : rappel des rubriques, liens techniques (API Swagger, Populaires), mention projet universitaire NoSQL.

### 3.3 Page de détail d'un article (`/article/:slug`)
- Fil d'Ariane (`Accueil > Rubrique > Titre`).
- Titre `Merriweather`, résumé chapeau, barre de métadonnées (avatar + auteur, date, rubrique, compteur de vues temps réel, boutons de partage).
- Grande image de couverture avec gestion `onError` (fallback SVG/image locale propre, jamais d'icône cassée).
- Corps d'article structuré en colonne de lecture (`~68` caractères/ligne) + tags cliquables en bas d'article.
- Sur desktop (`lg:grid-cols-12`) : contenu sur 8 colonnes + sidebar « Les plus lus de l'heure » sur 4 colonnes.
- Section **Articles liés** (grille de 3 à 4 cartes issues du cache `newsflow:related:{id}`).
- Section **Commentaires** : formulaire validé (pseudo, message, compteur de caractères, retour visuel immédiat) + liste des commentaires approuvés.

### 3.4 Dashboard Administrateur (`/admin/*`)
- **Sidebar fixe** : Vue d'ensemble, Articles, Auteurs, Rubriques, Tags, Commentaires, **Monitoring Redis & MongoDB**.
- **Tableau de bord** : Cartes KPI + graphique de répartition des articles par rubrique (issu du pipeline d'agrégation MongoDB) + top 10 horaire.
- **Page Monitoring Technique (`/admin/monitoring`)** :
  - Pastilles d'état temps réel : **MongoDB (`UP/DOWN`, latence ms)** et **Redis (`UP/DOWN`, latence ms, mémoire utilisée)**.
  - Jauge **Cache Hit Ratio (%)**, compteurs **Cache Hits**, **Cache Misses**, **Requêtes MongoDB évitées vs exécutées**.
  - Tableau et graphique comparatif des temps de réponse mesurés (P50 / P95 / P99 / Moyenne) et bouton/indicateur de l'état du cache de lecture (`enabled` / `disabled`).

---

## 4. Composants réutilisables du Design System

- `Button` (variantes : `primary`, `secondary`, `ghost`, `danger`, tailles `sm/md/lg`, état `loading`).
- `Badge` (rubrique, tag, statut `PUBLISHED`/`DRAFT`, `BREAKING`).
- `ArticleCard` (variantes : `hero`, `compact`, `horizontal`, `grid`, avec gestion fallback image).
- `SkeletonCard` & `SkeletonArticleDetail` (états de chargement fluides sans décalage de mise en page).
- `EmptyState` & `ErrorBanner` (messages clairs avec action « Réessayer »).
- `Pagination` (accessible clavier `aria-label`, affichage borné avec ellipses).
- `DataTable` & `Modal` (pour les opérations CRUD de l'administration).
