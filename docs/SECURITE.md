# Mise à niveau avant publication

Le [bilan de phase 10](PERFORMANCES.md) concerne Spring Boot 3.4.5. Les essais de charge n'ont pas été répétés sur la nouvelle pile. Le passage à Spring Boot 4.1.4 conserve Java 21. Spring a [clos le support libre de 3.5](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/).

| Composant | Avant | Après |
|---|---|---|
| Spring Boot | 3.4.5 | 4.1.4 |
| Framework | 6.2.6 | 7.0.12 |
| Security | 6.4.5 | 7.1.4 |
| Tomcat embarqué | 10.1.40 | 11.0.30 |
| Netty | 4.1.119.Final | 4.2.22.Final |
| Jackson Databind | 2.18.3 | 3.1.9 et 2.21.9 |
| Logback | 1.5.18 | 1.5.38 |
| Commons Lang | 3.17.0 | 3.20.0 |
| JJWT | 0.12.6 | 0.13.0 |
| springdoc | 2.8.6 | 3.1.1 |

Le parent Maven gère les versions de la pile Spring et des bibliothèques associées. JJWT et springdoc restent explicitement versionnés. L'application utilise Jackson 3. Jackson 2 reste présent via les dépendances tierces. Les deux familles sont incluses dans l'audit. Les options booléennes absentes des formulaires gardent leur valeur par défaut. Les dates sont transmises au format ISO.

## Configuration

Spring Boot 4 lit spring.mongodb.uri. Le fichier .env conserve MONGO_URI et le port hôte 27018. Pour une surcharge externe, utiliser SPRING_MONGODB_URI. Les tests d'intégration utilisent newsflow_test et la base logique Redis 15. Le lanceur k6 a été adapté à la nouvelle propriété. Ne pas lancer un ancien script avec une surcharge SPRING_DATA_MONGODB_URI sur cette version.

## Audit des dépendances

| Contrôle | Avant | Après |
|---|---|---|
| Composants Maven examinés | 111 | 136 |
| Composants Maven signalés | 21 | 0 |
| Avis OSV distincts | 100 | 0 |
| Paquets Python inspectés | 7 | 7 |
| Paquets Python signalés | 0 | 0 |
| Vulnérabilités npm | 0 | 0 |

Le premier contrôle reposait sur le classpath Surefire. Le second couvre la liste Maven résolue, avec 100 composants de compilation, 4 d'exécution et 32 de test. Depuis backend, utiliser `./mvnw.cmd -B -ntp dependency:list -DoutputFile=target/security-deps.txt`. Comparer les coordonnées groupId:artifactId et versions ainsi que les paquets PyPI installés aux entrées de [OSV](https://osv.dev/) via querybatch. Depuis frontend, exécuter `npm.cmd audit`.

Aucun avis restant à classer dans ces relevés. Les avis initiaux ne constituaient pas des preuves d'exploitation. Le résultat dépend de la couverture des bases à la date du contrôle. Les plugins de construction, les images Docker et le système hôte ne sont pas couverts par ces totaux.

## Non-régression sur Java 21

Les 34 tests Maven passent, dont 13 tests d'intégration couvrant notamment JWT, invalidation, concurrence et rejeu après échec de synchronisation. Swagger et les 35 chemins OpenAPI ont été contrôlés sur un serveur isolé. Les tests d'administration passent avec Redis joignable puis hors ligne.

TypeScript, ESLint et la compilation Vite passent. Un premier montage Playwright avec interception réseau a expiré sur la page d'accueil. La suite visiteur d'origine a ensuite réussi sur le build de production servi par Vite avec un proxy local vers le backend mis à niveau, sur Chrome, Edge, Firefox et WebKit. La cause exacte de la première expiration n'a pas été établie.

Le serveur principal déjà lancé ne charge cette mise à niveau qu'à son prochain redémarrage. Les tests ont utilisé des copies temporaires et des clés Redis isolées.
