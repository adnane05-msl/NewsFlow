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

    subgraph Backend["Backend Spring Boot 4 (Java 21 LTS)"]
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

    U -->|HTTP local / REST JSON| SEC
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
│   │   ├── admin/             # Espace de gestion et authentification
│   │   ├── hooks/             # Hooks custom (debounce, pagination, polling trending)
│   │   ├── main.tsx           # Point d’entrée et routage
│   │   ├── pages/             # Pages visiteur
│   │   ├── types.ts           # Interfaces TypeScript alignées sur les DTOs
│   │   └── style.css          # Styles partagés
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
│       ├── config/            # AppProperties, OpenApiConfig
│       ├── security/          # JwtService, JwtAuthenticationFilter, SecurityConfig, RateLimitFilter
│       └── exception/         # GlobalExceptionHandler & exceptions métier
├── scripts/
│   ├── generate_data.py       # Générateur Faker + PyMongo (50k articles, ~100k commentaires)
│   └── requirements.txt
├── database/
│   ├── mongodb/               # Scripts d'indexation, requêtes de référence, explain()
│   └── redis/                 # Documentation des clés, TTL et commandes Redis
├── load-tests/                # Scripts et résultats k6 A, B et C
├── docs/                      # Documentation d'architecture, BDD, API, design, tâches
├── docker-compose.yml         # MongoDB 7 + Redis 7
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
    opt trackView actif
        S->>R: Lua INCR, SADD et ZINCRBY
    end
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

### 4.4 Résilience en lecture
- Connexion Lettuce configurée avec `commandTimeout = 800 ms` et `connectTimeout = 1000 ms`.
- Les erreurs Redis interceptées permettent la lecture depuis MongoDB. Les sondes de /api/admin/metrics signalent alors Redis indisponible. Le délai total peut dépasser une seconde.

---

## 5. Stack technique retenue

| Couche | Technologie | Version cible | Justification |
| :--- | :--- | :--- | :--- |
| **Backend** | Java + Spring Boot | Java 21 LTS / Spring Boot 4.1.4 | Stabilité LTS, support natif Spring Data MongoDB & Redis, Maven Wrapper. |
| **Sécurité** | Spring Security + JJWT | 0.13.0 | Authentification stateless JWT pour `/api/admin/**`, BCrypt. |
| **Documentation API** | springdoc-openapi | 3.1.1 | Génération automatique Swagger UI (`/swagger-ui.html`). |
| **Base NoSQL** | MongoDB | 7.0 (Docker) | Index `$text`, pipelines d'agrégation, modélisation flexible. |
| **Cache / Temps réel** | Redis | 7.4 (Docker) | Cache de lecture, `INCR`, `ZSET`, TTL natifs. |
| **Frontend** | React + TypeScript + Vite | React 19 / Vite 6 | Typage strict, build rapide, écosystème riche. |
| **UI & Icônes** | Tailwind CSS + Lucide React | Tailwind 3.4 / Lucide | Design éditorial sur mesure, léger et responsive. |
| **Seed Data** | Python + PyMongo + Faker | Python 3.14 | Génération par lots (`insert_many`) de 50k articles / 100k commentaires. |
| **Tests de charge** | k6 | `grafana/k6` (Docker) | Scripting JS réaliste (distribution Pareto 80/20, P95/P99). |

## 6. Parcours exécutés et frontières de confiance

Le navigateur appelle /api via le proxy Vite en développement. En déploiement statique, le serveur HTTP doit aussi renvoyer index.html pour une route React ouverte directement. Seul Spring possède les accès aux bases. Les ports hôte de Compose sont 27018 et 6379 sur la boucle locale.

| Couche | Responsabilité |
|---|---|
| frontend/src/pages, components, hooks | Écrans, rendu, état de chargement, navigation et cycle de la consultation |
| frontend/src/api, types.ts, admin | Contrats TypeScript, appels HTTP et espace de gestion |
| controller, dto, mapper, exception | Validation, projection des réponses et erreurs HTTP |
| security, config | Authentification, autorisation, CORS et limitation locale |
| service, cache, repository, model | Métier, coordination des vues, cache et accès BSON |

### Consultation et mise à jour différée

```mermaid
sequenceDiagram
    participant V as React
    participant S as Spring Boot
    participant R as Redis
    participant M as MongoDB
    V->>S: GET article par slug
    opt Cache de lecture actif
        S->>R: GET du DTO
    end
    alt DTO absent ou cache contourné
        S->>M: Charger article publié et références
        M-->>S: Document
        opt Cache actif et disponible
            S->>R: DTO JSON avec TTL et registres inverses
        end
    else DTO en cache
        R-->>S: Instantané JSON
    end
    opt trackView actif et article trouvé
        opt Total absent
            S->>M: Relire le total durable
        end
        S->>R: Lua initialise si nécessaire, INCR, SADD, ZINCRBY
    end
    S-->>V: Fiche et total disponible
    loop Toutes les cinq minutes par défaut
        S->>R: Identifiants modifiés et totaux
        S->>M: Maximum du total durable et du total lu
        opt Écriture confirmée
            S->>R: Lua retire uniquement les entrées inchangées
        end
    end
```

Le diagramme décrit une consultation valide. En mode aperçu, trackView=false évite le comptage. Un rendu React ne constitue pas une seconde ouverture. La lecture du total courant évite de resservir systématiquement le nombre de vues figé dans le DTO. Si Redis tombe, la fiche reste disponible depuis MongoDB. Les vues manquées ne sont pas rejouées. Le classement est spécifique à une heure civile UTC et peut être vide.

### Authentification et mutation

```mermaid
sequenceDiagram
    participant A as Administration React
    participant S as Spring Security et services
    participant M as MongoDB
    participant R as Redis
    A->>S: POST /api/auth/login
    S->>M: Chercher le compte par email
    S->>S: Vérifier le mot de passe avec BCrypt
    S-->>A: JWT signé si succès
    A->>S: Requête admin avec Bearer
    S->>S: Vérifier signature, échéance et droits
    S->>M: Enregistrer la modification autorisée
    S->>R: Résoudre les registres et invalider les clés touchées
    S-->>A: Résultat HTTP
```

Le client conserve le jeton pour l'onglet et vérifie le profil avec GET /api/auth/me au rechargement. La déconnexion locale ne révoque pas un jeton déjà signé. Ne jamais inclure le secret de signature dans Vite. Le filtre de limitation emploie une ConcurrentHashMap locale, avec 10 tentatives par fenêtre de 60 secondes pour la connexion et 10 pour les commentaires par défaut. Les compteurs ne sont pas partagés entre JVM.

L'invalidation suit l'écriture durable. Il n'existe pas de transaction atomique entre les deux bases. Une réponse concurrente peut réintroduire un ancien instantané. Les [registres et expirations](../database/redis/README.md) bornent le risque avec les TTL par défaut. Voir aussi les [résultats de panne](PERFORMANCES.md).
