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

## Espace visiteur (phase 8)

Démarrer Spring Boot sur le port 8080 avec MongoDB Docker et Redis, puis ouvrir un autre terminal à la racine du projet.

```powershell
cd frontend
npm ci
npm run dev
```

Ouvrir [NewsFlow](http://localhost:5173). Si Vite écoute sur IPv6 et que le navigateur ne résout pas localhost, utiliser [la boucle locale IPv6](http://[::1]:5173). Le proxy Vite relaie les requêtes `/api` vers 127.0.0.1:8080. En production, servir `frontend/dist` avec reprise des routes sur index.html et un proxy /api ou fournir une URL publique `VITE_API_BASE_URL` avant compilation. Aucune variable privée du backend ne doit être copiée dans ce dossier.

Les pages visiteur sont `/`, `/articles`, `/article/:slug`, `/search`, `/category/:slug`, `/tag/:slug`, `/author/:id` et `/trending`. Le détail demande une vue à l’ouverture, indépendamment des rendus de thème et des commentaires. Pour prévisualiser, ajouter `?trackView=false`. Le classement se rafraîchit toutes les minutes lorsque la page est visible.

Les SVG de couverture référencés par le corpus ne sont pas fournis. Les [illustrations locales](frontend/IMAGES.md) sont associées aux rubriques. Les polices Inter et Merriweather sont servies localement.

### Validation dans frontend

```powershell
npm run typecheck
npm run lint
npm run build
npx playwright install firefox webkit
node tests/visitor.mjs
```

Le test de lecture nécessite Chrome et Edge installés, les deux serveurs actifs et le corpus NewsFlow. Pour tester la boucle IPv6 directement, définir `$env:NEWSFLOW_URL = 'http://[::1]:5173'` dans le terminal de test. WebKit sur Windows ne couvre pas toutes les spécificités de Safari.

## Administration et monitoring (phase 9)

Ouvrir [la connexion](http://localhost:5173/admin/login) avec les services et Vite démarrés comme en phase 8. Pour le compte déjà initialisé, utiliser l’adresse et le mot de passe configurés localement via `ADMIN_DEFAULT_EMAIL` et `ADMIN_DEFAULT_PASSWORD` si le compte n’a pas changé. Modifier le fichier de configuration ne change pas le mot de passe enregistré dans MongoDB. Ne jamais copier ces valeurs côté navigateur dans la configuration Vite.

Les routes `/admin`, `/admin/articles`, `/admin/authors`, `/admin/categories`, `/admin/tags`, `/admin/comments` et `/admin/monitoring` utilisent le JWT de l’onglet. Au rechargement, le client vérifie le profil via `/api/auth/me`. La déconnexion supprime la session locale. Un jeton déjà émis reste valide côté serveur jusqu’à expiration.

Le tableau de bord affiche les statistiques au chargement et actualise les sondes toutes les 30 secondes et le classement chaque minute. Le monitoring relève les métriques toutes les 15 secondes lorsque l’onglet est visible. La bascule et la remise à zéro concernent tout le processus backend. Pour une démonstration sans changer le mode des visiteurs, cliquer sur **Comparer**. Le tableau mesure les mêmes articles sans cache, à froid puis à chaud. Un gain négatif signifie que la série est plus lente. Les résultats dépendent des conditions du poste et ne mesurent pas la charge maximale.

Le scénario Playwright `frontend/tests/admin.mjs` effectue des écritures. Il nécessite Vite sur localhost:5173 et une instance Spring Boot de test sur 127.0.0.1:18089 utilisant une copie MongoDB jetable sur le port Docker 27018, un JWT de test indépendant, une base Redis de test et un préfixe unique. Lui fournir uniquement les variables temporaires `TEST_LOGIN` et `TEST_PASS` du compte isolé. Pour vérifier le mode hors ligne, utiliser une instance de test dont le port Redis est indisponible et définir `OFFLINE=1`. Ne jamais utiliser les identifiants ou la base du projet pour ce scénario.

## Phase 10 · Tests de charge

Consulter le [protocole et le bilan](load-tests/README.md), ouvrir le [rapport HTML hors ligne](load-tests/results/rapport.html) ou importer le [tableau CSV](load-tests/results/mesures.csv). La campagne locale a atteint le seuil CPU à 50 utilisateurs virtuels. Les résultats ne permettent pas de dimensionner une production.
