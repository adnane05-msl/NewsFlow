# Cahier des charges et Spécifications — NewsFlow

## 1. Présentation du projet

**NewsFlow** est une plateforme d'actualités web haute performance conçue dans un cadre universitaire (module NoSQL). Elle combine **MongoDB** comme base de données documentaire principale (stockage persistant, recherche plein texte, agrégations) et **Redis** comme couche de performance temps réel (cache *cache-aside*, compteurs de vues atomiques, classements horaires par *Sorted Sets*).

### Objectifs principaux
1. **Démontrer la modélisation NoSQL** orientée document (arbitrage *embedding* vs *referencing*, indexation composée et textuelle, analyse via `explain("executionStats")`).
2. **Absorber les pics de trafic** sans saturer MongoDB grâce à une stratégie de cache Redis maîtrisée, invalidable et résiliente.
3. **Mesurer objectivement les gains de performance** via des campagnes de tests de charge **k6** comparant l'application **sans cache (Scénario A)** et **avec cache Redis (Scénario B)**.

---

## 2. Périmètre fonctionnel

### 2.1 Espace Visiteur (Public)
| Page / Module | Fonctionnalités détaillées |
| :--- | :--- |
| **Page d'accueil (`/`)** | - Bandeau « Dernières infos / Breaking News » alimenté par les articles urgents/récents.<br>- Section À la une (*Featured*) : 1 article principal + articles secondaires.<br>- Sidebar « Les plus lus de l'heure » (Top 10 issu du Sorted Set Redis UTC).<br>- Grille des dernières actualités avec pagination.<br>- Sections par rubrique.<br>- Navigation rapide entre rubriques et recherche globale. |
| **Détail d'un article (`/article/:slug`)** | - Titre éditorial, résumé, image de couverture (avec fallback local), contenu complet, auteur (nom, avatar, bio), date de publication, rubrique, tags cliquables.<br>- Compteur de vues temps réel (incrémenté via `INCR` et `ZINCRBY` à chaque consultation valide).<br>- Boutons de partage (copie de lien, partage natif/réseaux).<br>- Bloc « Articles liés » (calculés sur les tags communs, mis en cache).<br>- Liste paginée des commentaires approuvés + formulaire d'ajout de commentaire sécurisé (validation, anti-XSS, rate limiting).<br>- Sidebar des articles populaires sur desktop. |
| **Page Rubrique (`/category/:slug`)** | - En-tête de la rubrique (nom, description).<br>- Liste des articles publiés triés par `publishedAt` décroissant.<br>- Pagination complète. |
| **Page Tag (`/tag/:slug`)** | - Liste des articles associés au tag, triés par date décroissante, avec pagination. |
| **Page Recherche (`/search`)** | - Barre de recherche plein texte (index `$text` MongoDB sur `title`, `summary`, `content`).<br>- Filtres combinables par rubrique et par tag.<br>- Tri par pertinence (`textScore`) ou par date.<br>- Gestion propre des requêtes vides ou sans résultat. |
| **Page Populaires (`/trending`)** | - Classement Top 10 des articles les plus lus de l'heure civile UTC en cours.<br>- Affichage du nombre de vues horaires et cumulées.<br>- Horodatage de la fenêtre UTC (converti en heure locale côté navigateur) + actualisation périodique automatique. |

### 2.2 Espace Administrateur (`/admin`)
Protégé par **Spring Security + JWT** (hachage BCrypt des mots de passe).

| Module Admin | Fonctionnalités détaillées |
| :--- | :--- |
| **Authentification (`/admin/login`)** | Connexion par email et mot de passe, émission d'un token JWT signé, garde de route frontend. |
| **Tableau de bord (`/admin`)** | KPIs réels issus de MongoDB et Redis (nombre total d'articles publiés/brouillons, commentaires, rubriques, tags, top articles de l'heure, statistiques par rubrique via pipeline d'agrégation). |
| **Gestion des articles (`/admin/articles`)** | Liste filtrable (statut, rubrique, recherche), création, édition, publication/dépublication (`DRAFT` / `PUBLISHED`), bascule `featured` / `breaking`, suppression avec invalidation ciblée du cache Redis. |
| **Gestion des auteurs (`/admin/authors`)** | CRUD complet des auteurs (nom, email, biographie, avatar). |
| **Gestion des rubriques (`/admin/categories`)** | CRUD des rubriques (nom, slug, description) avec invalidation du cache associé. |
| **Gestion des tags (`/admin/tags`)** | CRUD des tags et synchronisation des références dans les articles si renommage. |
| **Modération des commentaires (`/admin/comments`)** | Filtrage par statut (`PENDING`, `APPROVED`, `REJECTED`), approbation, rejet ou suppression. |
| **Monitoring Redis & MongoDB (`/admin/monitoring`)** | Mesures **100 % réelles** en direct :<br>- État de santé et latence de connexion MongoDB & Redis.<br>- Compteurs d'exécution : Cache Hits, Cache Misses, Cache Hit Ratio (%), nombre de requêtes exécutées vers MongoDB.<br>- Latences mesurées (moyenne, P50, P95, P99 sur fenêtre glissante).<br>- Informations mémoire/clés Redis (`INFO`) et état du switch `app.cache.read-enabled` (Scénario A vs B). |

---

## 3. Exigences non fonctionnelles et contraintes

### 3.1 Contraintes d'environnement (vérifiées sur le poste)
1. **Conflit JDK détecté** : le `PATH` actif de la session pointe vers Java 24 (`C:\Program Files\Java\jdk-24`), tandis que **Temurin Java 21 LTS** est installé dans `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot\`. Les scripts et le lancement backend devront forcer `JAVA_HOME` vers Temurin 21 pour utiliser **Java 21 LTS** avec le **Maven Wrapper (`mvnw.cmd`)**.
2. **Conflit de port 27017 détecté** : un service `mongod` local (PID 4916) écoute déjà sur `127.0.0.1:27017`. Pour éviter tout conflit avec Docker Compose, le port hôte MongoDB sera paramétrable dans `.env` (par défaut `27018:27017` si le service local reste actif, ou `27017:27017` après arrêt du service local).
3. **k6 via Docker** : l'image `grafana/k6:latest` est disponible localement. Les scripts utiliseront `BASE_URL` configurable (par défaut `http://host.docker.internal:8080` depuis Docker).
4. **Python 3.14.0** : compatibilité de `pymongo`, `faker` et `python-dotenv` à valider dans un environnement virtuel dédié (`.venv`).

### 3.2 Sécurité et fiabilité
- **Aucune statistique fictive** : toutes les métriques de monitoring proviennent d'instrumentations réelles (Micrometer / compteurs atomiques / MongoDB & Redis live checks).
- **Résilience Redis (Fail-open)** : une coupure de Redis ne doit jamais bloquer la lecture des articles ni les endpoints critiques ; le backend bascule automatiquement sur MongoDB avec des timeouts courts (`<= 1000 ms`) et journalise l'incident.
- **Validation & XSS** : validation stricte des DTO (`jakarta.validation`), échappement/nettoyage des entrées commentaires côté serveur et rendu sécurisé React côté client.
- **Limitation de débit (Rate Limiting)** : protection des endpoints sensibles (`POST /api/auth/login` et `POST /api/articles/{id}/comments`).
- **Règles de modération** : par défaut, les nouveaux commentaires sont créés avec le statut `APPROVED` (configurable via `APP_COMMENTS_REQUIRE_APPROVAL=true` pour passage en `PENDING`) afin de permettre une démonstration fluide tout en offrant une modération complète (rejet/masquage/suppression) dans l'espace admin.

---

## 4. Incohérences techniques identifiées et arbitrages

| Point identifié dans le cahier des charges | Arbitrage retenu |
| :--- | :--- |
| **Clés Redis par `{id}` vs endpoint public par `{slug}`** (`GET /api/articles/{slug}` vs `newsflow:article:{id}`) | Utilisation de `newsflow:article:slug:{slug}` pour la consultation publique (évite un aller-retour MongoDB pour résoudre le slug) et `newsflow:article:id:{id}` si accès par ID. L'invalidation supprime les deux clés (y compris l'ancien slug si le slug est modifié). |
| **Collection `tags` séparée vs champ `tags` dans `articles` vs recherche par `/tag/{slug}`** | Modèle hybride (*Extended Reference*) : la collection `tags` est la source de vérité (CRUD admin), et chaque article embarque `{ tagId, name, slug }` dans `articles.tags`. Un index composé multikey `(status, tags.slug, publishedAt)` permet un filtrage instantané sans `$lookup`. |
| **Invalidation sans `KEYS` ni `FLUSHALL`** pour `newsflow:category:{id}:page:{page}` | Maintien d'un registre Redis léger par rubrique/liste (Set Redis `newsflow:cache-keys:category:{slug}` ou `newsflow:cache-keys:tag:{slug}` avec `SADD` lors de la mise en cache et `SMEMBERS` + `UNLINK` lors de l'invalidation). Aucune commande `KEYS` ou `FLUSHALL` n'est jamais exécutée. |
| **Persistance des compteurs Redis vers MongoDB** alors que `viewCount` n'était pas listé dans le schéma initial `articles` | Ajout du champ `viewCount` (Long, défaut `0`) sur `articles`. Un job planifié (`@Scheduled`, toutes les 5 min) synchronise les compteurs modifiés (`newsflow:views:dirty`) vers MongoDB en *bulk write*. En cas de redémarrage Redis, l'initialisation réhydrate le compteur Redis depuis `article.viewCount` avant `INCR`. |
| **Bandeau « informations importantes »** | Ajout d'un booléen `breaking` (défaut `false`) sur `articles` afin de piloter réellement le bandeau éditorial depuis la base de données. |
