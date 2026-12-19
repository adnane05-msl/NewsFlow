# Audit de clôture · NewsFlow

Périmètre de référence du code et des mesures historiques au commit ff563f2. La phase 11 change la documentation uniquement. Les contrôles ci-dessous distinguent les essais rejoués et les résultats antérieurs conservés.

| Phase | Élément contrôlé | Preuve et portée |
|---|---|---|
| 1 | Environnement | Temurin 21.0.13.1, Maven Wrapper 3.10.2, Node 22.14.0 et mongosh accessibles. |
| 2 | Spécifications | [API](API.md), [architecture](ARCHITECTURE.md), [design](DESIGN.md) et [schéma](DATABASE.md) rapprochés des fichiers sources. |
| 3 | Infrastructure | Compose valide, démarrage sans recréation, conteneurs healthy, ports de bases limités à la boucle locale. |
| 4 | Corpus | Six collections, 50 000 articles et 100 000 commentaires. Index inventoriés. Aucun nouvel ensemencement. |
| 5 | REST | Swagger et OpenAPI accessibles. Les 35 chemins OpenAPI sont présents dans le contrat après normalisation des noms de paramètres. Ce contrôle ne prouve pas chaque combinaison de paramètres. |
| 6 | Cache | Tests Spring, comparaison A/B/C et invalidation après édition en environnement isolé. |
| 7 | Vues | Tests Spring et [expérience conservée](PERFORMANCES.md) de concurrence, classement, persistance et reprise. |
| 8 | Lecteurs | Playwright réussi sur Chrome 158 à 1440 px, Edge 159 à 1280 px, Firefox 162 à 820 px et WebKit 27.2 à 390 px. |
| 9 | Rédaction | Authentification, gestion des auteurs, rubriques et tags, publication, édition, invalidation, modération, expiration et monitoring. Deux sorties Playwright à zéro avec Redis disponible puis indisponible sur le serveur isolé. |
| 10 | Charge | [Résultats k6](PERFORMANCES.md) conservés sans relancer la charge sur le poste. Les paliers 100 et 200 VU restent non mesurés. |
| 11 | Réception | Documentation, démonstration, liens, tests et vérification des services. Les réserves ci-dessous restent applicables. |

## Contrôles techniques

- Maven Wrapper, option -B test, sur newsflow_test et Redis logique 15. **34 réussites, zéro échec, erreur ou test ignoré**, dont 13 tests d'intégration. Durée 3 min 22 s.
- npm ls --depth=0, TypeScript, ESLint et build Vite réussis. pip check ne signale aucune incompatibilité installée. Ces validations ne constituent pas un inventaire de vulnérabilités.
- Contrôle de démarrage sur les volumes existants. Deux processus Spring de test ont été démarrés et arrêtés avec les classes Maven sur 18089. Vite a été relancé sur 15173 avec réponses HTTP 200 pour la racine et /api/categories via le proxy. Les services habituels sont restés disponibles. Les commandes d'observation de [la démo](../DEMO.md) ont été exécutées.
- La comparaison des valeurs privées locales avec les 419 objets Git accessibles avant clôture n'a retrouvé ni mots de passe, ni URI MongoDB complète, ni secret JWT. L'adresse administrateur par défaut est également une adresse d'exemple dans les tests et le générateur. Elle ne doit pas tenir lieu de secret.
- .env, .venv, backend/target, frontend/node_modules et frontend/dist sont exclus de Git. backend/HELP.md est une aide locale ignorée. Le CSV des benchmarks est suivi intentionnellement malgré la règle générale d'exclusion. Aucun fichier de travail supprimé.

## Points à vérifier avant diffusion

Aucun parcours principal manquant identifié dans le périmètre exercé. Le débit maximal, la durabilité des vues hors Redis et une absence totale de données obsolètes lors d'une course restent sans garantie. Les délais Redis sont définis par opération. Ils ne bornent pas le temps HTTP total. La limitation des requêtes et certaines métriques sont locales à la JVM. Le comparateur et les tests de charge servent des objectifs différents.

Une installation complète sur poste vierge avec génération, Safari natif et une campagne longue sur matériel distinct restent à vérifier. Avant toute publication, revoir les droits de diffusion et la licence, analyser les dépendances et l'historique avec un outil spécialisé, employer des comptes MongoDB à privilèges réduits pour le déploiement et prévoir TLS. Le contrôle ciblé des secrets locaux ne détecte pas nécessairement d'anciens secrets inconnus. Aucun envoi distant effectué.
