# Spécification de l'API REST — NewsFlow

Base URL locale : `http://localhost:8080/api`  
Documentation interactive Swagger / OpenAPI : `http://localhost:8080/swagger-ui.html`

---

## 1. Conventions générales

- **Format** : JSON UTF-8 (`Content-Type: application/json`).
- **Pagination standard** : paramètres `page` (0-indexé, défaut `0`) et `size` (défaut `12`, max `50`).
- **Réponse paginée standard (`PagedResponse<T>`)** :
  ```json
  {
    "content": [],
    "page": 0,
    "size": 12,
    "totalElements": 50000,
    "totalPages": 4167,
    "last": false
  }
  ```
- **Gestion centralisée des erreurs (`ApiError`)** : codes HTTP `400` (validation), `401` (non authentifié), `403` (interdit), `404` (introuvable), `409` (conflit slug/email), `429` (rate limit), `500` (erreur serveur).

---

## 2. Endpoints Publics (Visiteurs)

### 2.1 Page d'accueil & Articles
| Méthode | Endpoint | Description | Cache Redis |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/homepage` | Retourne `{ breakingArticles, featuredArticle, secondaryArticles, latestArticles, categorySections }` | `newsflow:homepage` (TTL 60s) |
| `GET` | `/api/articles` | Liste paginée des articles publiés (`page`, `size`, `sort=publishedAt,desc`) | Non (ou page 0) |
| `GET` | `/api/articles/{slug}` | Détail complet d'un article publié + incrémente `INCR` et `ZINCRBY` (paramètre optionnel `trackView=true`) | `newsflow:article:slug:{slug}` (TTL 600s) |
| `GET` | `/api/articles/id/{id}` | Récupération d'un article publié par ObjectId | `newsflow:article:id:{id}` (TTL 600s) |
| `GET` | `/api/articles/author/{id}` | Articles publiés de l’auteur, par date décroissante, pagination standard. Identifiant invalide 400, auteur absent 404. | Non |
| `GET` | `/api/authors/{id}` | Profil public de l’auteur | Non |
| `GET` | `/api/articles/category/{slug}` | Articles publiés d'une rubrique (`page`, `size`) | `newsflow:category:{slug}:page:{page}:size:{size}` (TTL 120s) |
| `GET` | `/api/articles/tag/{slug}` | Articles publiés associés à un tag (`page`, `size`) | Non (ou TTL court) |
| `GET` | `/api/articles/search` | Recherche plein texte (`q`, `category`, `tag`, `page`, `size`, `sort`) via index `$text` MongoDB | Non |
| `GET` | `/api/articles/{id}/related` | Top 4 articles publiés partageant le plus de tags communs | `newsflow:related:{id}` (TTL 300s) |

Le paramètre `sort` accepte `publishedAt,asc` et `publishedAt,desc` pour la liste et la recherche. Le tri par défaut est antéchronologique. Avec un texte `q` non vide, la recherche trie par pertinence décroissante (`textScore,desc`) par défaut. Un tri inconnu ou un tri par pertinence sans texte renvoie HTTP 400.

### 2.2 Commentaires
| Méthode | Endpoint | Description | Contraintes |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/articles/{id}/comments` | Liste paginée des commentaires `APPROVED` d'un article (`page`, `size`) | Tri `createdAt DESC` |
| `POST` | `/api/articles/{id}/comments` | Ajout d'un commentaire (`{ username, content }`) | Validation taille, nettoyage XSS, Rate Limit par IP |

### 2.3 Référentiels & Classement horaire
| Méthode | Endpoint | Description | Détails |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/categories` | Liste toutes les rubriques (avec compteur optionnel) | Tri alphabétique |
| `GET` | `/api/tags` | Liste des tags (`q` optionnel pour autocomplétion, `limit`) | Tri par nom |
| `GET` | `/api/trending/hourly` | Top 10 des articles les plus lus de l'heure civile UTC en cours | Lit `newsflow:trending:{yyyyMMddHH}` (`ZRANGE ... REV WITHSCORES`), retourne `{ hourUtc, items: [{ rank, article, hourlyViews, totalViews }] }` |

---

## 3. Authentification & Endpoints Administrateurs (`/api/admin/**`)

Tous les endpoints `/api/admin/**` exigent un header `Authorization: Bearer <jwt>` avec le rôle `ROLE_ADMIN`.

### 3.1 Authentification
| Méthode | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/auth/login` | Authentifie un admin (`{ email, password }`) et retourne `{ token, expiresIn, admin: { id, name, email, role } }`. Protégé par rate limiting. |
| `GET` | `/api/auth/me` | Retourne le profil de l'administrateur connecté (protégé JWT). |

### 3.2 Gestion Éditoriale (CRUD + Invalidation Cache)
| Méthode | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/admin/articles` | Liste paginée tous statuts (`status`, `categoryId`, `q`, `page`, `size`) |
| `GET` | `/api/admin/articles/{id}` | Détail d'un article (brouillon ou publié) pour édition |
| `POST` | `/api/admin/articles` | Création d'un article (génération auto/vérif du `slug`) + invalidation cache |
| `PUT` | `/api/admin/articles/{id}` | Mise à jour complète d'un article + invalidation cache (ancien + nouvel état) |
| `DELETE` | `/api/admin/articles/{id}` | Suppression d'un article + ses commentaires + invalidation cache |
| `GET/POST/PUT/DELETE` | `/api/admin/authors`, `/api/admin/authors/{id}` | CRUD des auteurs |
| `GET/POST/PUT/DELETE` | `/api/admin/categories`, `/api/admin/categories/{id}` | CRUD des rubriques + invalidation cache rubrique |
| `GET/POST/PUT/DELETE` | `/api/admin/tags`, `/api/admin/tags/{id}` | CRUD des tags + synchronisation `articles.tags` |

### 3.3 Modération, Statistiques & Monitoring Redis/MongoDB
| Méthode | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/admin/comments` | Liste paginée des commentaires filtrables par `status` (`PENDING`, `APPROVED`, `REJECTED`) |
| `PATCH` | `/api/admin/comments/{id}/status` | Met à jour le statut d'un commentaire (`{ status }`) |
| `DELETE` | `/api/admin/comments/{id}` | Supprime définitivement un commentaire |
| `GET` | `/api/admin/stats/categories` | Statistiques par rubrique (nombre d'articles, vues totales) via **Aggregation Pipeline** MongoDB |
| `GET` | `/api/admin/metrics` | Métriques **réelles** : état MongoDB & Redis (`UP/DOWN`, latence), `cacheHits`, `cacheMisses`, `cacheHitRatio`, `mongoQueries`, latences (avg, p50, p95, p99), mémoire/clés Redis, `readCacheEnabled` |
| `POST` | `/api/admin/metrics/reset` | Réinitialise les compteurs d'observation en mémoire avant une campagne de mesure |
| `PATCH` | `/api/admin/cache/toggle` | Active/désactive dynamiquement le cache de lecture (`{ enabled: boolean }`) pour comparer Scénario A vs B |

### Mesures de la phase 6

Le rôle administrateur est requis. Le GET des métriques expose `mongoStatus`, `redisStatus`, `mongoLatencyMs`, `redisLatencyMs`, `redisMemoryBytes`, `redisKeys` (base sélectionnée), `cacheHits`, `cacheMisses`, `cacheHitRatio` (pourcentage), `mongoQueries`, `readCacheEnabled` et les durées `avg`, `p50`, `p95`, `p99` en ms. La mémoire et le nombre de clés peuvent être absents en cas de panne. Les sondes incluent le coût éventuel de la première connexion.

Les durées portent sur les 1 000 dernières requêtes API hors administration. Les lectures MongoDB comptent les commandes find, aggregate, count, distinct et getMore du pilote, y compris celles de l’authentification. Un accès Redis en erreur compte comme un échec de lecture. Les lectures désactivées contournent les compteurs de cache.

Le PATCH accepte `{"enabled":false}` ou `{"enabled":true}` et retourne `readCacheEnabled`. Ce réglage est local au processus et revient à la configuration initiale au démarrage. Le POST de remise à zéro répond 204 et conserve les données et les clés.

### Consultation et classement (phase 7)

Seul un GET réussi par slug compte une vue par défaut. Utiliser `?trackView=false` pour une prévisualisation. La route par identifiant et les listes ne comptent aucune vue. Le paramètre de cache de lecture ne désactive pas le comptage.

`GET /api/trending/hourly` est public. `hourUtc` est le début de l’heure civile au format ISO 8601 UTC. Les rangs commencent à 1. La réponse contient au plus dix articles encore publiés, par score horaire décroissant. À égalité, Redis départage par identifiant en ordre lexicographique inverse. En cas de panne Redis ou en début d’heure sans vue, `items` est vide. Les détails restent consultables avec le dernier total disponible, sans rejouer les incréments incertains.

### Administration et démonstration du cache

- `GET /api/admin/dashboard` fournit les volumes éditoriaux et les agrégations par rubrique.
- `PATCH /api/admin/articles/{id}/publish` publie le brouillon. Le retour en brouillon passe par la mise à jour complète.
- `POST /api/admin/cache/compare` exige le rôle administrateur. La réponse donne `requests` (taille de chaque série, 0 à 5) et `samples` (mode off, cold ou warm, avgMs, reads, hits, misses). La sélection initiale des publications est exclue du chronométrage. Les trois séries lisent les mêmes identifiants dans le même ordre, sans incrémenter les vues. Les durées couvrent le service de lecture et le cache côté serveur, hors transport HTTP et rendu. Les lectures sont comptées par le pilote MongoDB sur le fil de la démonstration. Elles contribuent aussi au compteur global. Les hits et misses de la démonstration sont séparés de ceux des visiteurs.
- Le préfixe temporaire de chaque comparaison contient un UUID. Les valeurs expirent après 60 secondes et les registres associés suivent leur TTL habituel. Si les succès attendus ne sont pas observés, la comparaison est signalée comme non concluante.
- `expiresIn` de la connexion est exprimé en millisecondes.
