# NewsFlow — Plateforme d'actualités haute performance (MongoDB & Redis)

Projet universitaire NoSQL démontrant l'apport conjoint de **MongoDB** (modélisation documentaire, indexation composée/textuelle, pipelines d'agrégation) et **Redis** (cache *cache-aside*, compteurs de vues `INCR`, classements horaires UTC via *Sorted Sets*), avec des tests de charge **k6** prévus en phase 10.

---

## Prérequis vérifiés

- **Java 21 LTS** (Temurin 21, utilisé via Maven Wrapper)
- **Node.js 22+** & **npm 10+**
- **Python 3.14** (pour le script de génération de données)
- **Docker** & **Docker Compose**
- **MongoDB Shell (`mongosh`)**

> **Note de configuration locale** : Si un service MongoDB local occupe déjà le port `27017`, le fichier `.env` mappe le conteneur MongoDB Docker sur `127.0.0.1:27018:27017` sans toucher aux bases locales existantes.

---

## Démarrage de l'infrastructure Docker (MongoDB & Redis)

1. Copier `.env.example` vers `.env` (si absent) :
   ```powershell
   Copy-Item .env.example .env
   ```

2. Démarrer les conteneurs en arrière-plan :
   ```powershell
   docker compose up -d
   ```

3. Vérifier l'état et la santé des conteneurs :
   ```powershell
   docker compose ps
   ```

4. Tester les connexions réelles :
   ```powershell
   # MongoDB (sur le port configuré, ex. 27018)
   mongosh "mongodb://newsflow_admin:<MONGO_ROOT_PASSWORD>@127.0.0.1:27018/newsflow?authSource=admin" --eval "db.adminCommand('ping')"

   # Redis (sur 6379)
   docker exec newsflow-redis sh -c 'REDISCLI_AUTH="$REDIS_PASSWORD" redis-cli ping'
   ```

5. Arrêter les conteneurs (en conservant les volumes persistants) :
   ```powershell
   docker compose stop
   # ou pour supprimer les conteneurs tout en conservant les volumes :
   docker compose down
   ```

   > Ne pas utiliser `docker compose down -v` sauf si vous souhaitez volontairement effacer les volumes de données Docker du projet.

---

## Initialisation MongoDB et génération des données (50 000 articles)

1. Créer l'environnement virtuel Python et installer les dépendances :
   ```powershell
   python -m venv .venv
   .\.venv\Scripts\python.exe -m pip install -r scripts/requirements.txt
   ```

2. Initialiser les collections et index dans MongoDB Docker (`27018`) :
   ```powershell
   Get-Content .env | Where-Object { $_ -match '^[^#].*=' } | ForEach-Object {
     $k, $v = $_ -split '=', 2
     [Environment]::SetEnvironmentVariable($k, $v, 'Process')
   }
   mongosh $env:MONGO_URI --quiet --file database/mongodb/init-indexes.js
   ```

3. Générer les données fictives (seed reproductible, sans doublon en cas de réexécution) :
   ```powershell
   .\.venv\Scripts\python.exe scripts/generate_data.py
   ```
   > Option `--reset` disponible pour réinitialiser explicitement les collections de la base `newsflow` après confirmation interactive.

4. Exécuter les requêtes, `explain("executionStats")` et la vérification d'intégrité :
   ```powershell
   mongosh $env:MONGO_URI --quiet --file database/mongodb/queries.js
   mongosh $env:MONGO_URI --quiet --file database/mongodb/explain-analysis.js
   mongosh $env:MONGO_URI --quiet --file database/mongodb/verify-integrity.js
   ```

   Détails et résultats mesurés dans [database/mongodb/README.md](database/mongodb/README.md).

---

## Backend Spring Boot (Java 21 + Maven Wrapper)

Le backend charge automatiquement la configuration depuis `.env` (via `spring.config.import`) et se connecte à MongoDB Docker sur le port `27018`.

Le générateur lit le mot de passe initial dans `ADMIN_DEFAULT_PASSWORD`. Définir cette variable dans `.env` avant toute première génération. Pour une installation déjà alimentée, conserver les données existantes.

1. **Démarrer le backend** :
   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run
   ```

   Exemples de lecture après démarrage ou redémarrage du serveur
   - [Articles du plus ancien au plus récent](http://localhost:8080/api/articles?sort=publishedAt,asc)
   - [Recherche par pertinence](http://localhost:8080/api/articles/search?q=France)
   - [Recherche par date](http://localhost:8080/api/articles/search?q=France&sort=publishedAt,desc)

   La pagination commence à 0 et renvoie 12 éléments par défaut, avec un maximum de 50.

2. **Exécuter les tests unitaires et d'intégration** (sur la base isolée `newsflow_test`, sans modifier `newsflow`) :
   Les scénarios d’intégration suppriment et recréent la base de test. Réserver `newsflow_test` aux tests sur MongoDB Docker (port hôte 27018).
   ```powershell
   cd backend
   .\mvnw.cmd test
   ```

3. **URLs locales de test** :
   - **Swagger UI** : `http://localhost:8080/swagger-ui.html`
   - **Spécification OpenAPI JSON** : `http://localhost:8080/v3/api-docs`
   - **API Publique** : `http://localhost:8080/api/homepage`, `http://localhost:8080/api/articles`
   - **Authentification Admin** : `POST http://localhost:8080/api/auth/login`

---

## Documentation disponible

- [Spécifications](docs/SPECIFICATIONS.md)
- [Architecture Technique](docs/ARCHITECTURE.md)
- [Modélisation MongoDB & Redis](docs/DATABASE.md)
- [Design System & UI/UX](docs/DESIGN.md)
- [Spécification API REST](docs/API.md)
- [Suivi des tâches](docs/TASKS.md)

## Cache Redis et résilience (phase 6)

Spring Data Redis utilise Lettuce et les variables `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` du fichier local. Les valeurs sont des DTO JSON Jackson. `APP_CACHE_READ_ENABLED` règle le mode initial. Les écritures administratives invalident les clés concernées même lorsque les lectures sont désactivées.

Les tests Maven nécessitent MongoDB Docker sur 27018 et Redis sur 6379. Ils utilisent `newsflow_test` et la base logique Redis 15 avec un préfixe aléatoire et des expirations. Les tests d’intégration réinitialisent exclusivement la base MongoDB de test.

Voir [les routes de monitoring](docs/API.md) et [les clés, mesures et limites](database/redis/README.md). Les vues par slug sont comptées par défaut. Pour consulter sans incrément, ajouter `?trackView=false`. Le [classement horaire](http://localhost:8080/api/trending/hourly) utilise l’heure UTC. La synchronisation planifiée vers MongoDB s’exécute toutes les cinq minutes (`APP_VIEWS_SYNC_MS=300000`).
