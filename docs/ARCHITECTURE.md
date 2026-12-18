# Architecture Technique — NewsFlow

## 1. Choix architectural : Monolithe modulaire

Conformément au cahier des charges, **NewsFlow** adopte une architecture **monolithique modulaire** (et non microservices), idéale pour :
- Éviter la latence réseau inter-services et la complexité opérationnelle (service discovery, transactions distribuées).
- Faciliter le déploiement local via Docker Compose et l'analyse rigoureuse des performances MongoDB vs Redis.
- Isoler proprement les responsabilités métier dans le code Java/Spring Boot.

---

## 2. Vue d'ensemble du système

```mermaid
flowchart TB
    subgraph Clients
        U[Navigateur Visiteur / Admin<br/>React 19 + Vite + TypeScript]
        K6[Tests de charge<br/>Docker grafana/k6]
    end

    subgraph Backend["Backend Spring Boot 3 (Java 21 LTS)"]
        SEC[Spring Security + JWT Filter<br/>+ Rate Limiter]
        CTRL[REST Controllers + OpenAPI]
        SVC[Services Métier<br/>Article, Category, Tag, Comment, Auth]
        CACHE[Cache & Analytics Layer<br/>Cache-Aside, Invalidation, Counters, Metrics]
        SYNC[Scheduler<br/>Sync Vues Redis -> MongoDB]
    end

    subgraph Data["Persistance & Cache (Docker Compose)"]
        REDIS[(Redis 7<br/>Cache, INCR, ZSET Trending)]
        MONGO[(MongoDB 7<br/>Base 'newsflow' - 6 collections)]
    end

    U -->|HTTPS / REST JSON| SEC
    K6 -->|HTTP / REST JSON| SEC
    SEC --> CTRL
    CTRL --> SVC
    SVC -->|Lecture / Écriture cache & compteurs| CACHE
    SVC -->|Requêtes & Agrégations| MONGO
    CACHE -->|GET / SETEX / UNLINK / INCR / ZINCRBY| REDIS
    CACHE -.->|Fallback si Redis indisponible| MONGO
    SYNC -->|Bulk Update viewCount| MONGO
    SYNC -->|Lecture newsflow:views:dirty| REDIS
```

---

## 3. Structure du dépôt

```text
newsflow/
├── frontend/                  # Application React + TypeScript + Vite + Tailwind CSS
│   ├── src/
│   │   ├── api/               # Client Axios + endpoints typés
│   │   ├── components/        # Design system réutilisable + composants métier
│   │   ├── context/           # Thème (clair/sombre), Authentification admin
│   │   ├── hooks/             # Hooks custom (debounce, pagination, polling trending)
│   │   ├── layouts/           # PublicLayout, AdminLayout
│   │   ├── pages/             # Pages visiteur & pages admin
│   │   ├── types/             # Interfaces TypeScript alignées sur les DTOs
│   │   └── utils/             # Formatage dates UTC->local, fallback images
│   └── package.json
├── backend/                   # API REST Spring Boot (Java 21 + Maven Wrapper)
│   ├── mvnw / mvnw.cmd
│   ├── pom.xml
│   └── src/main/java/com/newsflow/
│       ├── controller/        # Endpoints REST publics et /api/admin/**
│       ├── service/           # Logique métier et orchestration
│       ├── repository/        # Spring Data MongoDB Repositories + requêtes custom
│       ├── model/             # Documents MongoDB (@Document)
│       ├── dto/               # Objets de requête et réponse validés
│       ├── mapper/            # Conversion Document <-> DTO
│       ├── cache/             # Service Redis (cache-aside, invalidation, compteurs, métriques)
│       ├── config/            # MongoConfig, RedisConfig, OpenApiConfig, CorsConfig
│       ├── security/          # JwtService, JwtAuthFilter, SecurityConfig, RateLimitFilter
│       └── exception/         # GlobalExceptionHandler & exceptions métier
├── scripts/
│   ├── generate_data.py       # Générateur Faker + PyMongo (50k articles, ~100k commentaires)
│   └── requirements.txt
├── database/
│   ├── mongodb/               # Scripts d'indexation, requêtes de référence, explain()
│   └── redis/                 # Documentation des clés, TTL et commandes Redis
├── load-tests/                # Scripts k6 (Scénario A sans cache, Scénario B avec cache)
├── docs/                      # Documentation d'architecture, BDD, API, design, tâches
├── docker-compose.yml         # MongoDB 7 + Redis 7 (+ Mongo Express / RedisInsight optionnels)
├── .env.example
├── .gitignore
└── README.md
```

---

## 4. Stratégie Redis : Cache-Aside, Compteurs et Résilience

### 4.1 Flux Cache-Aside en lecture (ex. `GET /api/articles/{slug}`)

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant S as ArticleService
    participant M as MetricsService
    participant R as Redis
    participant DB as MongoDB

    C->>S: GET /api/articles/{slug}
    alt app.cache.read-enabled == true
        S->>R: GET newsflow:article:slug:{slug}
        alt Cache Hit (donnée présente)
            R-->>S: JSON ArticleDetailDto
            S->>M: recordCacheHit()
        else Cache Miss ou Redis indisponible
            S->>M: recordCacheMiss()
            S->>DB: findBySlugAndStatus(slug, PUBLISHED)
            DB-->>S: Article + Author + Category
            S->>M: recordMongoQuery()
            S->>R: SETEX newsflow:article:slug:{slug} 600 JSON (best-effort)
        end
    else app.cache.read-enabled == false (Scénario A k6)
        S->>DB: findBySlugAndStatus(slug, PUBLISHED)
        DB-->>S: Article + Author + Category
        S->>M: recordMongoQuery()
    end
    S->>R: INCR newsflow:views:total:{id} & ZINCRBY newsflow:trending:{yyyyMMddHH} 1 {id}
    S-->>C: 200 OK (ArticleDetailDto avec vues temps réel)
```

### 4.2 Conventions de nommage et TTL

| Clé Redis | Type Redis | TTL | Contenu |
| :--- | :--- | :--- | :--- |
| `newsflow:article:slug:{slug}` | String (JSON) | 600 s | Détail complet de l'article publié |
| `newsflow:article:id:{id}` | String (JSON) | 600 s | Détail complet indexé par ID |
| `newsflow:homepage` | String (JSON) | 60 s | Breaking, Featured, Latest, Blocs rubriques |
| `newsflow:category:{slug}:page:{page}:size:{size}` | String (JSON) | 120 s | Page d'articles d'une rubrique |
| `newsflow:related:{id}` | String (JSON) | 300 s | Liste des articles similaires |
| `newsflow:cache-keys:category:{slug}` | Set | 300 s | Clés de pages actives pour invalidation sans `KEYS` |
| `newsflow:views:total:{id}` | String (Counter) | Persistant | Compteur cumulé de vues (`INCR`) |
| `newsflow:views:dirty` | Set | Persistant | IDs d'articles dont les vues doivent être synchronisées vers MongoDB |
| `newsflow:trending:{yyyyMMddHH}` | Sorted Set | 48 h | Score horaire UTC par `articleId` (`ZINCRBY`) |
| `newsflow:ratelimit:{scope}:{ip}` | String (Counter) | 60 s | Compteur anti-abus (login, commentaires) |

### 4.3 Stratégie d'invalidation et limites de cohérence
Lorsqu'un administrateur crée, modifie ou supprime un article :
1. L'opération est d'abord validée et persistée dans **MongoDB** (source de vérité).
2. En cas de succès, le `CacheInvalidationService` capture l'état **avant** et **après** modification (ancien `slug` vs nouveau `slug`, ancienne `categoryId` vs nouvelle `categoryId`, anciens tags vs nouveaux tags) et supprime via `UNLINK` (non-bloquant) :
   - `newsflow:article:slug:{oldSlug}`, `newsflow:article:slug:{newSlug}`, `newsflow:article:id:{id}`
   - `newsflow:homepage`
   - `newsflow:related:{id}`
   - Toutes les clés listées dans `newsflow:cache-keys:category:{oldCatSlug}` et `{newCatSlug}` via `SMEMBERS` + `UNLINK`.
3. **Limites assumées et documentées** :
   - *Eventually consistent* : les listes `newsflow:related:{otherId}` d'autres articles pointant vers l'article modifié ou supprimé expirent naturellement au bout de **300 secondes** (compromis coût/cohérence).
   - *Race condition lecture/écriture* : une lecture concurrente démarrée juste avant la mise à jour MongoDB peut réinjecter une ancienne valeur pendant au plus la durée du TTL (classique dans tout schéma *cache-aside*).
   - *Perte Redis* : les compteurs cumulés sont sauvegardés toutes les 5 minutes dans MongoDB (`viewCount`). En cas de crash brutal de Redis sans AOF/RDB, la perte maximale est bornée à la fenêtre de synchronisation (5 min).

### 4.4 Résilience (Circuit-safe / Fail-open)
- Connexion Lettuce configurée avec `commandTimeout = 800 ms` et `connectTimeout = 1000 ms`.
- Toutes les opérations Redis du `CacheService` et `ViewCounterService` sont encapsulées dans des blocs `try / catch (DataAccessException | RedisConnectionFailureException)` : si Redis est arrêté, l'application bascule silencieusement sur MongoDB et expose `redisStatus = DOWN` dans `/api/admin/metrics`.

---

## 5. Stack technique retenue

| Couche | Technologie | Version cible | Justification |
| :--- | :--- | :--- | :--- |
| **Backend** | Java + Spring Boot | Java 21 LTS / Spring Boot 3.4.x | Stabilité LTS, support natif Spring Data MongoDB & Redis, Maven Wrapper. |
| **Sécurité** | Spring Security + JJWT | 0.12.x | Authentification stateless JWT pour `/api/admin/**`, BCrypt. |
| **Documentation API** | springdoc-openapi | 2.8.x | Génération automatique Swagger UI (`/swagger-ui.html`). |
| **Base NoSQL** | MongoDB | 7.0 (Docker) | Index `$text`, pipelines d'agrégation, modélisation flexible. |
| **Cache / Temps réel** | Redis | 7.4 (Docker) | Latence sub-milliseconde, `INCR`, `ZSET`, TTL natifs. |
| **Frontend** | React + TypeScript + Vite | React 19 / Vite 6 | Typage strict, build rapide, écosystème riche. |
| **UI & Icônes** | Tailwind CSS + Lucide React | Tailwind 3.4 / Lucide | Design éditorial sur mesure, léger et responsive. |
| **Seed Data** | Python + PyMongo + Faker | Python 3.14 | Génération par lots (`insert_many`) de 50k articles / 100k commentaires. |
| **Tests de charge** | k6 | `grafana/k6` (Docker) | Scripting JS réaliste (distribution Pareto 80/20, P95/P99). |
