# Modélisation des Données — MongoDB & Redis

## 1. Base de données MongoDB : `newsflow`

### 1.1 Schéma des collections et relations

```mermaid
erDiagram
    AUTHORS ||--o{ ARTICLES : "rédige (authorId)"
    CATEGORIES ||--o{ ARTICLES : "classe (categoryId)"
    TAGS ||--o{ ARTICLES : "étiquette (extended ref)"
    ARTICLES ||--o{ COMMENTS : "reçoit (articleId)"

    AUTHORS {
        ObjectId _id PK
        string name
        string email UK
        string biography
        string avatar
    }

    CATEGORIES {
        ObjectId _id PK
        string name
        string slug UK
        string description
    }

    TAGS {
        ObjectId _id PK
        string name
        string slug UK
    }

    ARTICLES {
        ObjectId _id PK
        string title
        string slug UK
        string summary
        string content
        string coverImage
        ObjectId authorId FK
        ObjectId categoryId FK
        array tags "Embedded [{tagId, name, slug}]"
        string status "DRAFT | PUBLISHED"
        boolean featured
        boolean breaking
        long viewCount "Snapshot synchronisé depuis Redis"
        date createdAt "BSON Date"
        date publishedAt "BSON Date"
        date updatedAt "BSON Date"
    }

    COMMENTS {
        ObjectId _id PK
        ObjectId articleId FK
        string username
        string content
        string status "PENDING | APPROVED | REJECTED"
        date createdAt "BSON Date"
    }

    ADMINS {
        ObjectId _id PK
        string name
        string email UK
        string passwordHash "BCrypt"
        string role "ROLE_ADMIN"
    }
```

---

## 2. Justification des choix NoSQL (Embedding vs Referencing)

### 2.1 Pourquoi séparer `comments` (Referencing via `articleId`) ?
- **Éviter le *Unbounded Array Anti-Pattern*** : un article viral peut recevoir des milliers de commentaires. Les embarquer ferait croître le document `Article` au-delà de la limite BSON de **16 Mo**, provoquerait des réallocations disque coûteuses (*document relocation*) et alourdirait chaque lecture de liste.
- **Pagination et modération indépendantes** : la collection `comments` permet une pagination efficace (`{ articleId, status, createdAt: -1 }`) et un workflow de modération isolé sans verrouiller ni réécrire le document `Article`.

### 2.2 Pourquoi référencer `authors` et `categories` (`ObjectId`) ?
- **Cohérence et cardinalité** : 100 auteurs et 10 rubriques sont partagés par 50 000 articles. Modifier la biographie d'un auteur ou la description d'une rubrique ne doit pas déclencher 5 000 mises à jour en cascade.
- **Récupération optimisée** : l'agrégation `$lookup` ou la résolution en batch (`findAllById`) reste très rapide car les 10 rubriques et les auteurs consultés sont peu nombreux et bénéficient en plus du cache Redis sur les pages assemblées (`homepage`, `article`, `category`).

### 2.3 Pourquoi une stratégie hybride (*Extended Reference*) pour `tags` ?
- **Collection `tags`** : sert de référentiel canonique (200 tags, CRUD admin, unicité du slug, liste pour les filtres).
- **Sous-documents embarqués dans `articles.tags`** : chaque article stocke `[{ tagId: ObjectId, name: String, slug: String }]` (en moyenne 2 à 5 tags, taille bornée et négligeable).
- **Bénéfice performance** :
  - L'affichage des badges de tags sur la grille d'articles ne nécessite **aucune jointure (`$lookup`)**.
  - La requête `GET /api/articles/tag/{slug}` filtre directement sur `tags.slug` via un index composé multikey.
  - La présence de `tagId` permet de propager un éventuel renommage depuis l'administration via `updateMany`.

### 2.4 Types BSON utilisés
- Tous les identifiants relationnels (`authorId`, `categoryId`, `articleId`, `tags.tagId`) utilisent `ObjectId` natif (12 octets, index compacts).
- Toutes les dates (`createdAt`, `publishedAt`, `updatedAt`) utilisent le type **BSON Date** (UTC) et non des chaînes ISO, permettant les tris chronologiques natifs et les requêtes de plage efficaces.

---

## 3. Stratégie d'indexation MongoDB

| Collection | Index (définition exacte) | Justification / Requêtes couvertes |
| :--- | :--- | :--- |
| `articles` | `{ slug: 1 }` (**unique**) | Lookup O(log N) par slug (`GET /api/articles/{slug}`) et garantie d'unicité. |
| `articles` | `{ status: 1, publishedAt: -1 }` | Derniers articles publiés (page d'accueil, `/api/articles` paginé). |
| `articles` | `{ status: 1, categoryId: 1, publishedAt: -1 }` | Filtrage par rubrique + tri chronologique (`IXSCAN` sans `SORT` en mémoire grâce à l'ordre ESR : Equality-Sort-Range). |
| `articles` | `{ status: 1, "tags.slug": 1, publishedAt: -1 }` | Index multikey pour `GET /api/articles/tag/{slug}` et recherche d'articles liés par tags communs. |
| `articles` | `{ status: 1, featured: 1, publishedAt: -1 }` | Sélection rapide de l'article À la une sur la page d'accueil. |
| `articles` | `{ title: "text", summary: "text", content: "text" }` (poids : `title: 10, summary: 5, content: 1`, langue par défaut `french` ou `none` selon corpus) | Recherche plein texte `/api/articles/search` avec tri par `textScore`. |
| `comments` | `{ articleId: 1, status: 1, createdAt: -1 }` | Commentaires approuvés d'un article triés du plus récent au plus ancien. |
| `comments` | `{ status: 1, createdAt: -1 }` | File de modération côté administrateur. |
| `categories` | `{ slug: 1 }` (**unique**) | Résolution rapide de `categorySlug -> categoryId`. |
| `tags` | `{ slug: 1 }` (**unique**) | Résolution rapide et unicité des tags. |
| `authors` | `{ email: 1 }` (**unique**) | Unicité des auteurs. |
| `admins` | `{ email: 1 }` (**unique**) | Authentification administrateur. |

> **Analyse de performance (`explain("executionStats")`)** : chaque requête critique du dossier `database/mongodb/` sera validée sur le jeu de 50 000 articles afin de vérifier l'absence de `COLLSCAN`, un ratio `totalDocsExamined / nReturned` proche de `1` et l'absence de stage `SORT` bloquant en mémoire.

---

## 4. Modélisation Redis

### 4.1 Compteurs cumulés vs Classement horaire UTC

| Aspect | Compteur cumulé (`newsflow:views:total:{id}`) | Classement horaire (`newsflow:trending:{yyyyMMddHH}`) |
| :--- | :--- | :--- |
| **Structure Redis** | `STRING` (entier 64 bits) | `ZSET` (Sorted Set) |
| **Commande d'écriture** | `INCR newsflow:views:total:{id}` + `SADD newsflow:views:dirty {id}` | `ZINCRBY newsflow:trending:{yyyyMMddHH} 1 {id}` |
| **Commande de lecture** | `GET` / `MGET` | `ZRANGE newsflow:trending:{yyyyMMddHH} 0 9 REV WITHSCORES` |
| **Granularité temporelle** | Toute la durée de vie de l'article | Heure civile UTC en cours (`yyyyMMddHH`, ex: `2026121723`) |
| **Expiration (TTL)** | Aucune (sauvegardé périodiquement dans `articles.viewCount`) | 48 heures (`EXPIRE ... 172800`) posé à la création de la clé horaire |
| **Utilité métier** | Popularité historique totale affichée sur l'article | Tendances « Les plus lus de l'heure » (Top 10 temps réel) |

### 4.2 Justification de l'heure civile UTC vs fenêtre glissante
- **Complexité O(log M)** : un `ZINCRBY` sur un `ZSET` horaire coûte `O(log M)` (où `M` est le nombre d'articles consultés dans l'heure), et le Top 10 coûte `O(log M + 10)`.
- Une fenêtre glissante de 60 minutes nécessiterait soit de stocker chaque événement de vue horodaté (coût mémoire massif sous fort trafic), soit d'agréger 60 buckets par minute (`ZUNIONSTORE`). L'heure civile UTC est le standard industriel simple, atomique et prédictible ; le frontend convertit l'intervalle UTC (ex. `23:00–24:00 UTC`) vers le fuseau horaire du visiteur.
