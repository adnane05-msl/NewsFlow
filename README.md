# NewsFlow

Plateforme d'actualité en français avec un site de lecture, une rédaction administrée et un tableau de bord technique. Le corpus universitaire comprend 50 000 articles et 100 000 commentaires générés.

[Démo en 13 minutes](DEMO.md) · [Architecture](docs/ARCHITECTURE.md) · [Performances](docs/PERFORMANCES.md) · [Audit final](docs/AUDIT.md) · [Mise à niveau de sécurité](docs/SECURITE.md)

## Problématique et objectifs

Comment servir des fiches souvent consultées, calculer les tendances et préserver la lecture lorsque le cache tombe en panne ? NewsFlow permet de mesurer le travail évité côté MongoDB, la latence réellement perçue et les compromis de durabilité des compteurs.

- Les lecteurs parcourent l'accueil, les rubriques, auteurs et tags, recherchent et filtrent les articles, lisent les suggestions, consultent les tendances et déposent des commentaires.
- La rédaction gère les articles et référentiels, publie, modère et compare les performances du cache après authentification JWT.
- Les tests isolés mesurent les effets du cache et vérifient la concurrence, l'invalidation et le retour après panne.

## Architecture et structure

```mermaid
flowchart LR
  UI["React 19 · TypeScript · Vite 6 · Tailwind CSS"] -->|HTTP /api| API["Spring Boot 4.1.4 · Java 21"]
  API -->|Documents et index| DB["MongoDB 7 · 27018"]
  API -->|Cache, vues et tendances| R["Redis 7.4 · 6379"]
  API -->|Synchronisation périodique| DB
```

| Répertoire | Rôle |
|---|---|
| frontend/ | React Router, Axios, écrans et tests Playwright |
| backend/ | API REST, Spring Security, Spring Data MongoDB et Redis, Maven Wrapper |
| database/ | [Index et requêtes MongoDB](database/mongodb/README.md), [conventions Redis](database/redis/README.md) |
| scripts/ | Génération initiale avec Python, Faker et PyMongo |
| load-tests/ | Scénarios Docker k6, mesures et graphiques |
| docs/ | Conception, API, audit et bilan des expériences |

## Installation locale sous Windows

Décompresser une copie du dépôt ou le cloner depuis sa source autorisée. Ouvrir PowerShell à la racine contenant docker-compose.yml. Chaque bloc démarre à la racine sauf indication contraire.

Installer Git, Docker Desktop avec Compose et conteneurs Linux, Temurin JDK 21, Node.js 22 avec npm 10, Python 3.14 et mongosh. Les premiers téléchargements exigent un accès réseau. Maven est fourni par le wrapper. Pour les tests navigateur, installer aussi Chrome et Edge.

```powershell
git --version
docker compose version
java -version
.\backend\mvnw.cmd -v
node --version
npm.cmd --version
python --version
mongosh --version
if (!(Test-Path .env)) { Copy-Item .env.example .env }
```

### 1. Configurer le fichier local

Éditer .env avant le premier démarrage. Utiliser des valeurs privées distinctes et aléatoires, par exemple 32 octets encodés en hexadécimal pour chaque secret. Conserver des lignes NOM=valeur simples, sans guillemets. Ne jamais versionner .env. Vérifier JAVA_HOME et le PATH si le wrapper indique un autre JDK.

| Variables | Valeur ou usage |
|---|---|
| MONGO_HOST, MONGO_PORT, MONGO_DATABASE | 127.0.0.1, 27018, newsflow. Le port interne du conteneur reste 27017. |
| MONGO_ROOT_USER, MONGO_ROOT_PASSWORD, MONGO_URI | Renseigner aussi l'URI complète `mongodb://<utilisateur>:<mot-de-passe>@127.0.0.1:27018/newsflow?authSource=admin` avec les mêmes identifiants. Encoder les caractères réservés de l'URI. |
| REDIS_HOST, REDIS_PORT, REDIS_PASSWORD | 127.0.0.1, 6379 et mot de passe privé |
| SERVER_PORT, CORS_ALLOWED_ORIGINS | 8080 et http://localhost:5173 |
| JWT_SECRET, JWT_EXPIRATION_MS | Secret de signature de 32 octets minimum et validité de 86 400 000 ms par défaut |
| ADMIN_DEFAULT_NAME, ADMIN_DEFAULT_EMAIL, ADMIN_DEFAULT_PASSWORD | Compte de première initialisation. Changer .env ne modifie pas le compte existant. |
| APP_COMMENTS_REQUIRE_APPROVAL | true pour modérer avant affichage |
| APP_CACHE_READ_ENABLED, APP_CACHE_TTL_ARTICLE, APP_CACHE_TTL_HOMEPAGE, APP_CACHE_TTL_CATEGORY, APP_CACHE_TTL_RELATED | true puis 600, 60, 120 et 300 secondes |
| APP_VIEWS_SYNC_MS | Optionnel, 300000 par défaut |
| VITE_API_BASE_URL | Facultatif dans l'environnement Vite. Utiliser /api via le proxy local ou une URL publique terminée par /api. Toute valeur VITE_ est publique. |

### 2. Démarrer les bases

```powershell
docker compose config --quiet
docker compose up -d
docker compose ps
```

Attendre les deux états healthy. Les volumes persistent entre les démarrages. Sur une installation existante, conserver les identifiants des volumes et passer directement à l'étape 4 si les dépendances sont installées.

### 3. Première initialisation uniquement

Créer l'environnement Python aussi sur une installation existante si les benchmarks sont nécessaires. Le second bloc est réservé à une **base neuve et vide**. Le backend ne construit pas automatiquement les index.

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r scripts/requirements.txt
```

```powershell
$env:MONGO_URI = ((Get-Content .env | Where-Object { $_ -match '^MONGO_URI=' }) -split '=',2)[1]
if ($env:MONGO_URI -notmatch '@(localhost|127\.0\.0\.1):27018/newsflow\?') { throw 'Vérifier la cible Docker' }
mongosh --nodb --quiet --eval 'const n=connect(process.env.MONGO_URI); if(n.getCollectionNames().length) quit(2)'
if ($LASTEXITCODE -ne 0) { throw 'Connexion impossible ou base déjà initialisée' }
mongosh $env:MONGO_URI --quiet --file database/mongodb/init-indexes.js
if ($LASTEXITCODE -ne 0) { throw 'Vérifier les index' }
.\.venv\Scripts\python.exe scripts/generate_data.py
if ($LASTEXITCODE -ne 0) { throw 'Vérifier la génération' }
mongosh $env:MONGO_URI --quiet --file database/mongodb/verify-integrity.js
Remove-Item Env:MONGO_URI
```

Utiliser un terminal privé pour l'initialisation. L'URI passée à mongosh peut être visible dans les arguments du processus. Ne pas réinitialiser une base partiellement alimentée sans diagnostic.

### 4. Démarrer les applications

Terminal 1, avec Docker actif.

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run
```

Terminal 2. Exécuter npm ci lors de la première installation ou après changement du verrou de dépendances.

```powershell
Set-Location frontend
npm.cmd ci
npm.cmd run dev
```

Ouvrir [le site](http://localhost:5173), [la rédaction](http://localhost:5173/admin/login), [le monitoring](http://localhost:5173/admin/monitoring), [Swagger](http://localhost:8080/swagger-ui/index.html) et [OpenAPI](http://localhost:8080/v3/api-docs). Vérifier [les rubriques](http://localhost:8080/api/categories) et [la recherche](http://localhost:8080/api/articles/search?q=France). Si Vite propose un autre port, vérifier le processus occupant 5173 et l'origine CORS.

### 5. Arrêter et relancer

Après une période de consultations, laisser passer un cycle de synchronisation et vérifier les vues en attente selon [DEMO.md](DEMO.md). Arrêter Vite puis Spring avec Ctrl+C dans leurs terminaux. Depuis la racine, utiliser `docker compose stop`. Pour reprendre, exécuter `docker compose up -d`, attendre healthy et reprendre l'étape 4 sans réinstaller les dépendances.

## Tests backend

Réserver newsflow_test exclusivement aux tests, qui en réinitialisent le contenu. Lancer dans un terminal sans surcharge de configuration Spring de production, avec les deux conteneurs actifs.

```powershell
Set-Location backend
.\mvnw.cmd -B test
```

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
Set-Location frontend
npm.cmd run dev
```

Ouvrir [NewsFlow](http://localhost:5173). Si Vite écoute sur IPv6 et que le navigateur ne résout pas localhost, utiliser [la boucle locale IPv6](http://[::1]:5173). Le proxy Vite relaie les requêtes `/api` vers 127.0.0.1:8080. En production, servir `frontend/dist` avec reprise des routes sur index.html et un proxy /api ou fournir une URL publique `VITE_API_BASE_URL` avant compilation. Aucune variable privée du backend ne doit être copiée dans ce dossier.

Les pages visiteur sont `/`, `/articles`, `/article/:slug`, `/search`, `/category/:slug`, `/tag/:slug`, `/author/:id` et `/trending`. Le détail demande une vue à l’ouverture, indépendamment des rendus de thème et des commentaires. Pour prévisualiser, ajouter `?trackView=false`. Le classement se rafraîchit toutes les minutes lorsque la page est visible.

Les SVG de couverture référencés par le corpus ne sont pas fournis. Les [illustrations locales](frontend/IMAGES.md) sont associées aux rubriques. Les polices Inter et Merriweather sont servies localement.

### Validation dans frontend

```powershell
npm.cmd run typecheck
npm.cmd run lint
npm.cmd run build
npx.cmd playwright install chromium firefox webkit
node tests/visitor.mjs
```

Le test de lecture nécessite Chrome et Edge installés, les deux serveurs actifs et le corpus NewsFlow. Pour tester la boucle IPv6 directement, définir `$env:NEWSFLOW_URL = 'http://[::1]:5173'` dans le terminal de test. WebKit sur Windows ne couvre pas toutes les spécificités de Safari.

## Administration et monitoring (phase 9)

Ouvrir [la connexion](http://localhost:5173/admin/login) avec les services et Vite démarrés comme en phase 8. Pour le compte déjà initialisé, utiliser l’adresse et le mot de passe configurés localement via `ADMIN_DEFAULT_EMAIL` et `ADMIN_DEFAULT_PASSWORD` si le compte n’a pas changé. Modifier le fichier de configuration ne change pas le mot de passe enregistré dans MongoDB. Ne jamais copier ces valeurs côté navigateur dans la configuration Vite.

Les routes `/admin`, `/admin/articles`, `/admin/authors`, `/admin/categories`, `/admin/tags`, `/admin/comments` et `/admin/monitoring` utilisent le JWT de l’onglet. Au rechargement, le client vérifie le profil via `/api/auth/me`. La déconnexion supprime la session locale. Un jeton déjà émis reste valide côté serveur jusqu’à expiration.

Le tableau de bord affiche les statistiques au chargement et actualise les sondes toutes les 30 secondes et le classement chaque minute. Le monitoring relève les métriques toutes les 15 secondes lorsque l’onglet est visible. La bascule et la remise à zéro concernent tout le processus backend. Pour une démonstration sans changer le mode des visiteurs, cliquer sur **Comparer**. Le tableau mesure les mêmes articles sans cache, à froid puis à chaud. Un gain négatif signifie que la série est plus lente. Les résultats dépendent des conditions du poste et ne mesurent pas la charge maximale.

Le scénario Playwright `frontend/tests/admin.mjs` effectue des écritures. Il nécessite Vite sur localhost:5173 et une instance Spring Boot de test sur 127.0.0.1:18089 utilisant une copie MongoDB jetable sur le port Docker 27018, un JWT de test indépendant, une base Redis de test et un préfixe unique. Lui fournir uniquement les variables temporaires `TEST_LOGIN` et `TEST_PASS` du compte isolé. Pour vérifier le mode hors ligne, utiliser une instance de test dont le port Redis est indisponible et définir `OFFLINE=1`. Une fois ces conditions réunies, lancer `node tests/admin.mjs` depuis frontend. Ne jamais utiliser les identifiants ou la base du projet pour ce scénario.

## Reproduire les benchmarks k6

Consulter le [protocole et le bilan](load-tests/README.md), ouvrir le [rapport HTML hors ligne](load-tests/results/rapport.html) ou importer le [tableau CSV](load-tests/results/mesures.csv). La campagne locale a atteint le seuil CPU à 50 utilisateurs virtuels. Les résultats ne permettent pas de dimensionner une production.

Après les tests Maven, réserver 18087 et 16387 et utiliser un nouveau nom OUTPUT pour chaque exécution. Le script travaille sur une copie du corpus. Une protection CPU peut arrêter la montée en charge. Générer alors le rapport des séries complètes disponibles.

```powershell
docker run --rm grafana/k6 version
$env:OUTPUT = 'replay-01'
$env:LEVELS = '10,50'
$env:REQUESTS = '200'
$env:REPEATS = '1'
$env:RAMP = '12'
$env:PAUSE = '2.5'
.\.venv\Scripts\python.exe -B -u load-tests/run.py
.\.venv\Scripts\python.exe -B load-tests/report.py
```

## Limites et perspectives

À 10 VU, le cache chaud réduit la moyenne HTTP de 68,55 %. À 50 VU, malgré 87,14 % de lectures MongoDB en moins, la latence augmente de 160,33 % sur un poste saturé. Les essais à 100 et 200 VU restent ouverts. Pendant la panne Redis, les dix lectures réussissent mais les dix vues sont perdues. Les prochaines expériences devraient séparer le générateur de charge et évaluer la reprise des vues. Voir [les mesures et leurs limites](docs/PERFORMANCES.md).
