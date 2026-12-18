# MongoDB — Scripts, Indexation et Résultats `explain("executionStats")`

Ce dossier regroupe les scripts d'initialisation, les requêtes de référence et l'analyse des performances sur la base **`newsflow`** (conteneur Docker sur `127.0.0.1:27018`).

---

## 1. Fichiers du dossier

| Script | Rôle |
| :--- | :--- |
| `init-indexes.js` | Crée les 6 collections et l'ensemble des index (dont l'index textuel français `idx_articles_text_fr`). |
| `queries.js` | Exécute les 8 requêtes obligatoires (pagination, slug/id, rubrique, tag, plein texte FR, articles liés, commentaires, agrégation par rubrique). |
| `explain-analysis.js` | Analyse les plans d'exécution réels avec `explain("executionStats")`. |
| `verify-integrity.js` | Contrôle la volumétrie, la cohérence des références (`ObjectId`), les types `BSON Date` et l'exclusion des brouillons (`DRAFT`) côté public. |

---

## 2. Commandes d'exécution (PowerShell)

```powershell
# Charger les variables de .env dans la session PowerShell (sans afficher les secrets)
Get-Content .env | Where-Object { $_ -match '^[^#].*=' } | ForEach-Object {
  $k, $v = $_ -split '=', 2
  [Environment]::SetEnvironmentVariable($k, $v, 'Process')
}

# 1. Créer les collections et index
mongosh $env:MONGO_URI --quiet --file database/mongodb/init-indexes.js

# 2. Générer le jeu de données (Python 3.14 + .venv)
.\.venv\Scripts\python.exe scripts/generate_data.py

# 3. Exécuter les requêtes de référence
mongosh $env:MONGO_URI --quiet --file database/mongodb/queries.js

# 4. Analyser les plans d'exécution
mongosh $env:MONGO_URI --quiet --file database/mongodb/explain-analysis.js

# 5. Vérifier l'intégrité référentielle et BSON
mongosh $env:MONGO_URI --quiet --file database/mongodb/verify-integrity.js
```

---

## 3. Volumétrie réelle et intégrité vérifiée (`seed=42`)

| Collection / Contrôle | Résultat mesuré |
| :--- | :--- |
| `articles` | **50 000** (`46 500` `PUBLISHED`, `3 500` `DRAFT`, `25` `featured`, `8` `breaking`) |
| `authors` | **100** |
| `categories` | **10** |
| `tags` | **200** |
| `comments` | **100 000** (`85 212` `APPROVED`, `9 782` `PENDING`, `5 006` `REJECTED`) |
| `admins` | **1** |
| Références orphelines (`authorId`, `categoryId`, `articleId`) | **0** |
| Types BSON invalides (`ObjectId` / `Date`) | **0** |
| Brouillon exposé via requête publique (`status: "PUBLISHED"`) | **0** (`null`) |

---

## 4. Résultats réels `explain("executionStats")`

Mesures obtenues sur le jeu complet (50 000 articles, 100 000 commentaires) :

| Requête | Plan gagnant | Index utilisé | `nReturned` | `totalKeysExamined` | `totalDocsExamined` | Temps | Tri mémoire (`SORT`) |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| Derniers articles publiés (limit 12) | `LIMIT -> FETCH -> IXSCAN` | `idx_articles_status_publishedAt` | 12 | 12 | 12 | **1 ms** | Non |
| Article publié par `slug` | `FETCH -> IXSCAN` | `idx_articles_slug_unique` | 1 | 1 | 1 | **0 ms** | Non |
| Articles par rubrique (skip 20, limit 12) | `LIMIT -> FETCH -> SKIP -> IXSCAN` | `idx_articles_status_category_publishedAt` | 12 | 32 | 12 | **2 ms** | Non |
| Articles par tag (limit 12) | `LIMIT -> FETCH -> IXSCAN` | `idx_articles_status_tags_slug_publishedAt` | 12 | 12 | 12 | **1 ms** | Non |
| Recherche plein texte FR (`'énergie renouvelable Maroc'`) | `PROJECTION_DEFAULT -> SORT -> FETCH -> TEXT_MATCH` | `idx_articles_text_fr` | 12 | 65 202 | 100 000 | **542 ms** | Oui (calcul `textScore`) |
| Commentaires approuvés d'un article | `LIMIT -> FETCH -> IXSCAN` | `idx_comments_article_status_createdAt` | 15 | 15 | 15 | **0 ms** | Non |
| Articles `featured` publiés | `LIMIT -> FETCH -> IXSCAN` | `idx_articles_status_featured_publishedAt` | 5 | 5 | 5 | **1 ms** | Non |

### Analyse technique
- **Règle ESR (Equality-Sort-Range)** respectée sur tous les index de liste : l'ordre `(status, categoryId, publishedAt: -1)` et `(status, "tags.slug", publishedAt: -1)` permet à MongoDB de parcourir l'index déjà trié, avec un ratio `totalDocsExamined / nReturned = 1.0` et **0 ms à 2 ms** sans stage `SORT` bloquant.
- **Recherche plein texte (`542 ms`)** : les termes larges présents dans presque tout le corpus (comme `Maroc`) génèrent un grand nombre d'entrées dans l'index inversé `$text` et nécessitent un tri mémoire sur `textScore`. Cela justifie encore davantage l'architecture **MongoDB + Redis** pour décharger les consultations répétitives.
