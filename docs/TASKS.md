# Plan d'Exécution et Suivi des Tâches — NewsFlow

Légende : `[ ]` À faire · `[/]` En cours · `[x]` Terminé

---

## Phase 1 : Analyse des exigences et vérification de l'environnement
- [x] Vérifier les outils installés (Java, Node, npm, Python, Git, Docker, Docker Compose, mongosh, image `grafana/k6`).
- [x] Détecter les conflits locaux (JDK 24 prioritaire dans le PATH vs Temurin 21 ; port `27017` occupé par un `mongod` local).
- [x] Analyser les incohérences du cahier des charges et définir les arbitrages techniques.

## Phase 2 : Conception fonctionnelle et documentation initiale
- [x] Rédiger `docs/SPECIFICATIONS.md`.
- [x] Rédiger `docs/ARCHITECTURE.md` (avec diagrammes Mermaid).
- [x] Rédiger `docs/DATABASE.md` (modèle MongoDB, index, clés Redis).
- [x] Rédiger `docs/DESIGN.md` (palette, typographie, composants, wireframes).
- [x] Rédiger `docs/API.md` (contrats REST publics et admin).
- [x] Rédiger `docs/TASKS.md` et attendre validation utilisateur avant le code.

## Phase 3 : Infrastructure Docker, MongoDB et Redis
- [x] Créer `.gitignore`, `.env.example`, `.env` et `README.md` (base + commandes Docker).
- [x] Créer `docker-compose.yml` (MongoDB `7.0` sur `127.0.0.1:27018:27017`, Redis `7.4-alpine` sur `127.0.0.1:6379:6379`, volumes persistants et healthchecks).
- [x] Démarrer les conteneurs, vérifier l'absence de conflits de ports (27017 local conservé intact) et valider les connexions réelles (`mongosh`, `redis-cli PING`).

## Phase 4 : Modélisation MongoDB et génération de données (50k articles)
- [x] Créer les scripts `database/mongodb/init-indexes.js`, `queries.js`, `explain-analysis.js`, `verify-integrity.js` et `database/mongodb/README.md`.
- [x] Configurer l'index textuel français (`idx_articles_text_fr`, `default_language: "french"`) et les index ESR sur `articles` et `comments`.
- [x] Créer l'environnement virtuel `.venv` (Python 3.14.0) et valider la compatibilité de `pymongo 4.20.3`, `faker 40.83.0`, `python-dotenv 1.2.4` et `bcrypt 5.1.0`.
- [x] Développer et exécuter `scripts/generate_data.py` : 50 000 articles, 100 auteurs, 10 rubriques, 200 tags, 100 000 commentaires, 1 admin (seed reproductible `42`, idempotence vérifiée sans doublon).
- [x] Tester toutes les requêtes, vérifier `explain("executionStats")` et contrôler l'intégrité référentielle et `BSON` (`0` orphelin, `0` brouillon exposé côté public).

## Phase 5 : Développement du Backend Spring Boot & API REST
- [x] Initialiser le projet Spring Boot (Java 21, Maven Wrapper, dépendances MongoDB, Security, JWT, OpenAPI, Validation ; dépendance Redis prévue en Phase 6).
- [x] Implémenter les modèles `@Document`, repositories (et requêtes custom/agrégation), DTOs, mappers et gestion globale des exceptions.
- [x] Implémenter la sécurité JWT (`/api/auth/login`), le rate limiting et la protection XSS des commentaires.
- [x] Implémenter tous les contrôleurs et services publics + administrateurs.
- [x] Écrire les tests unitaires et d'intégration initiaux (sur base isolée `newsflow_test`) et vérifier Swagger UI.
- [x] Contrôler les tris par date et pertinence, la pagination et les routes publiques et administratives. Validation de phase 5 sur `newsflow_test` avec 25 tests réussis dont 7 scénarios d’intégration. Démarrage, Swagger UI et OpenAPI vérifiés.

## Phase 6 : Intégration du cache Redis & Résilience
- [x] Configurer `RedisTemplate` / Lettuce (sérialisation JSON Jackson, timeouts courts).
- [x] Implémenter le pattern *Cache-Aside* (`article`, `homepage`, `category`, `related`) avec switch `app.cache.read-enabled`.
- [x] Implémenter l'invalidation ciblée sans `KEYS`/`FLUSHALL` lors des mutations admin.
- [x] Implémenter la collecte réelle des métriques (`MetricsService` + `/api/admin/metrics`).
- [x] Tester la résilience (port Redis volontairement indisponible -> bascule transparente vers MongoDB).

## Phase 7 : Compteurs de vues et classements horaires
- [x] Implémenter `INCR newsflow:views:total:{id}` + réhydratation depuis `article.viewCount` si absent.
- [x] Implémenter `ZINCRBY newsflow:trending:{yyyyMMddHH}` (UTC) avec TTL 48h et `GET /api/trending/hourly` (`ZRANGE ... REV WITHSCORES`).
- [x] Implémenter le job `@Scheduled` de synchronisation périodique vers MongoDB.
- [x] Ajouter les tests automatisés de validation du cache, TTL, invalidation et classement.
- [x] Vérifier 32 tests Maven et 40 consultations HTTP concurrentes sur données isolées, la reprise après échec et le mode sans Redis.

## Phase 8 : Développement du Frontend Visiteur & Design System
- [x] Initialiser React + Vite + TypeScript + Tailwind CSS + Lucide + React Router + Axios.
- [x] Construire le Design System (typographies `Inter`/`Merriweather`, palette, dark mode, skeletons, fallback images).
- [x] Implémenter les pages publiques : Accueil, Détail article, Rubrique, Tag, Recherche, Populaires.
- [x] Vérifier la responsivité mobile/tablette/desktop et le build TypeScript/Vite.
- [x] Ajouter les archives par auteur et la route paginée des publications.
- [x] Valider le parcours visiteur dans Chrome, Edge, Firefox et WebKit sur Windows. Safari natif reste à vérifier sur appareil Apple.

## Phase 9 : Développement de l'Espace Administrateur & Monitoring
- [x] Implémenter l'authentification admin (`/admin/login`) et le layout sidebar.
- [x] Implémenter les écrans CRUD (Articles, Auteurs, Rubriques, Tags) et Modération Commentaires.
- [x] Implémenter le Tableau de bord (statistiques MongoDB) et la page Monitoring Redis/MongoDB (métriques temps réel + toggle cache).
- [x] Comparer le même lot d’articles sans cache, à froid puis à chaud sur un préfixe temporaire.
- [x] Vérifier les droits, la session, les formulaires, la modération et le monitoring avec et sans Redis sur des instances isolées.

## Phase 10 : Tests fonctionnels complets et Tests de charge k6
- [x] Créer les scripts k6 dans `load-tests/` (distribution réaliste Pareto 80/20 sur les articles populaires).
- [x] Exécuter le **Scénario A** (cache lecture désactivé) puis le **B** (départ froid) et **C** (cache chaud) à paliers progressifs (10 et 50 VUs, arrêt de sécurité avant 100).
- [x] Exporter et analyser les résultats réels (Avg, Médiane, P95, P99, RPS, taux d'erreur, Cache Hit Ratio, requêtes MongoDB).
- [x] Intégrer les captures/tableaux de résultats réels dans le tableau comparatif.

[Mesures et limites](../load-tests/README.md) · [Graphiques](../load-tests/results/graphiques.png)

## Phase 11 : Documentation finale et validation
- [x] Finaliser `database/redis/README.md`, `database/mongodb/README.md` et `README.md` racine.
- [x] Ajouter le rapport de benchmarks k6 et les limites/perspectives dans `docs/`.
- [x] Vérifier Git, les suites de tests et le démarrage isolé sur le poste existant.
- [x] Préparer la [démonstration](../DEMO.md), le [bilan des performances](PERFORMANCES.md) et les [réserves de clôture](AUDIT.md).
