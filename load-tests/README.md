# NewsFlow · protocole de phase 10

## Exécution locale sous Windows

Depuis la racine du dépôt, Docker Desktop actif, MongoDB NewsFlow sur le port 27018, Java 21, environnement Python du projet et images locales grafana/k6 et redis:7.4-alpine. La campagne utilise les classes du dernier test Maven et le classpath du rapport Surefire. Réserver les ports 18087 et 16387. Ne pas exécuter plusieurs campagnes en parallèle.

```powershell
docker ps
docker run --rm grafana/k6 version
Push-Location backend
.\mvnw.cmd -B test
Pop-Location
$env:OUTPUT = 'replay-01'
$env:LEVELS = '10,50,100'
$env:REQUESTS = '200'
$env:REPEATS = '1'
$env:PAUSE = '2.5'
$env:RAMP = '12'
.\.venv\Scripts\python.exe -B -u load-tests/run.py
.\.venv\Scripts\python.exe -B load-tests/report.py
```

Choisir un nouveau nom OUTPUT à chaque campagne. Le dossier de rejeu reçoit ses propres fichiers et son rapport. Sans OUTPUT, report.py reconstruit le rapport des mesures livrées.

Le script démarre un serveur Spring isolé sur la boucle locale. Docker Desktop doit pouvoir le joindre depuis le conteneur k6 via host.docker.internal. Le script sélectionne exclusivement la base newsflow sur le port Docker 27018 comme source, copie les cinq collections éditoriales et leurs index dans une base temporaire à nom unique, crée un compte temporaire, un secret JWT indépendant et un conteneur Redis dédié. Il ne copie pas les administrateurs de la base principale. Les services principaux n’ont pas à être arrêtés. Les ressources CPU, mémoire et le moteur MongoDB restent partagés avec la machine hôte.

Un smoke test à 1 VU vérifie chaque route avant les paliers. Chaque palier enchaîne A (cache désactivé), B (suppression ciblée des valeurs de lecture du jeu de test sur le Redis jetable), C (préchauffage des mêmes URL). Les registres d’invalidation peuvent subsister entre les séries. B mesure un démarrage à froid, puis le remplissage naturel. Les requêtes non éligibles ne sont ni des hits ni des misses.

## Distribution et paramètres

- `LEVELS` choisit les paliers. `REQUESTS` doit être un multiple de 100 et de chaque palier. `REPEATS` relance les triplets, en incrémentant le dernier numéro des fichiers.
- `RAMP` indique les démarrages de VU par seconde et `PAUSE` le temps de réflexion en secondes. Chaque VU exécute REQUESTS/VU itérations. La dernière pause est comprise dans le débit. Le délai maximal d’une requête vaut 20 s et le budget d’une série 120 s.
- `RUN`, `BASE_URL`, `ROUTES`, `VUS` et `LOOPS` sont transmis par le pilote Python au conteneur. Le fichier routes.json conserve le cycle exact mélangé avec la graine 42. Aucun jeton n’est transmis à k6.
- 50 % de détails avec trackView=false, 15 % d’accueil, 10 % de listes, 10 % de rubriques, 5 % de recherche plein texte sur « cloud », 10 % de classement. Les quatre titres les plus sollicités concentrent 80 % des lectures de détail. Il s’agit de titres récents du corpus, avec popularité simulée. Le classement du Redis isolé est initialement vide.
- Pour reproduire le rythme du pilote, utiliser PAUSE=0.15 et RAMP=1000000 (arrivée quasi simultanée), exclusivement sur un niveau adapté. Le pilote original n’avait aucun délai de démarrage. Les résultats de ce pilote sont conservés séparément.
- Un VU représente une session virtuelle. Un débit comparable ou inférieur avec un cache plus rapide reste possible selon le temps de réflexion, la montée en charge et la durée du dernier appel. Les séries ne mesurent pas une capacité maximale.

## Mesures

Les fichiers ndjson.gz contiennent les points k6 compressés et les fichiers JSON les résumés. Chaque fichier server.json décrit les compteurs du backend et les ressources Windows associées. Le CPU est une moyenne système calculée sur les compteurs Windows de début et de fin, le pic RAM et la mémoire disponible sont échantillonnés chaque seconde autour du processus Docker. Les relevés incluent son lancement. Aucune attribution au seul processus Java. Le pilote arrête la série sous 900 Mio disponibles ou après 155 sondes, et suspend l’escalade sous 1 400 Mio ou au-delà de 97 % de CPU moyen.

k6 mesure les temps HTTP, sans le temps d’établissement de connexion. Le filtre Spring chronomètre l’API hors administration. Le compteur du pilote MongoDB inclut les commandes de lecture, dont une lecture du profil JWT au relevé des métriques. Les deux percentiles peuvent utiliser des méthodes de calcul différentes. La variation relative est calculée contre le mode A du même palier et de la même répétition. Les résultats ne doivent pas être comparés avec ceux d’une autre cadence.

## Concurrence et reprise

Après les lectures, la copie reçoit 40 ouvertures du même article avec 10 travailleurs, puis deux contrôles de persistance (synchronisation ramenée à 3 s). Une modification du titre est lancée pendant 60 lectures sans comptage, suivies de 10 nouvelles lectures. Le test coupe ensuite uniquement le conteneur Redis dédié, mesure les lectures en panne puis le redémarre sans persistance. Les pertes sont évaluées par comparaison des totaux avant et après reprise. Les temps Python mesurent le trajet complet, avec authentification de test, et sont distincts des séries HTTP k6 anonymes.

## Bilan de la campagne locale

[Rapport HTML](results/rapport.html) · [CSV](results/mesures.csv) · [Points k6 et relevés Spring](results/raw/) · [Pilote](results/pilot/) · [Concurrence et panne](results/raw/recovery.json)

Après le test de fumée, chaque ligne de la campagne progressive représente 200 requêtes dont 150 éligibles au cache. Aucun échec HTTP sur ces 1 200 requêtes. Les latences sont en millisecondes.

| VU | Cache | Moy. HTTP | P50 | P95 | P99 | Req/s | Hits / Misses | Taux | Lectures MongoDB | Moy. Spring | CPU hôte moyen |
|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
|10|A désactivé|148,96|81,94|523,29|1198,66|3,68|0 / 0|—|941|119,45|84,38 %|
|10|B départ froid|103,91|39,07|492,99|901,04|3,74|130 / 20|86,67 %|211|76,00|71,62 %|
|10|C préchauffé|46,85|28,71|144,67|239,56|3,87|149 / 1|99,33 %|135|29,73|69,48 %|
|50|A désactivé|108,89|60,00|376,17|558,96|13,61|0 / 0|—|941|90,82|87,99 %|
|50|B départ froid|111,61|55,60|307,65|961,43|13,74|129 / 21|86,00 %|216|87,82|82,73 %|
|50|C préchauffé|283,49|242,43|668,24|877,05|12,92|150 / 0|100 %|121|177,40|99,32 %|

![Comparaison des trois modes](results/graphiques.png)

À 10 VU, le préchauffage réduit la moyenne de 68,55 %, le P95 de 72,35 % et les lectures de 85,65 %. Le débit augmente de 5,13 %. Un défaut de cache reste observé après préchauffage. Le mode B se réchauffe au fil des requêtes.

À 50 VU, B améliore le P95 de 18,22 % mais dégrade la moyenne de 2,50 % et le P99 passe de 559 à 961 ms. C économise 87,14 % des lectures mais augmente la moyenne de 160,33 % et réduit le débit de 5,11 %. Les listes passent de 175 à 632 ms en moyenne. Le CPU moyen atteint 99,32 % alors que la mémoire disponible reste supérieure à 4 Gio. L’écart HTTP / Spring augmente aussi. Impossible d’attribuer le ralentissement à Redis seul, car Docker, k6, Java et les bases partagent le même hôte.

Le pilote plus agressif (pause de 150 ms sans rampe) a déjà atteint environ 98 % de CPU à 50 VU en B, avec 988 ms contre 734 ms en A. Les deux exécutions ont déclenché la protection CPU et se sont terminées avec Resource guard. Aucune mesure à 100 ou 200 VU. Une seule série par mode à cadence identique, ordre A puis B puis C, JVM et caches système partagés, classement initialement vide et peu de points en queue de distribution. Ces résultats sont exploratoires.

Pour confirmer les tendances, séparer le générateur de charge, relever le CPU par processus, les pauses JVM et les temps Redis par route avant de modifier les TTL. Répéter les paliers stables en alternant les modes et allonger les séries pour fiabiliser le P99.

### Intégrité et disponibilité

- Les 40 ouvertures ont produit 40 totaux distincts, un score horaire de 40 et un passage de 2 058 à 2 098 vues. Le second contrôle reste à 2 098. Aucune perte ni duplication observée.
- Pendant la modification, 17 des 60 lectures ont vu le nouveau titre. Les 10 lectures suivantes ont toutes reçu la version mise à jour.
- Avant, pendant et après la panne, les trois lots de 10 lectures ont tous réussi. Les moyennes respectives sont de 96,23 ms, 1 672,22 ms et 454,21 ms. La reprise immédiate reste plus lente. Le total final de 2 108 correspond aux 10 vues après reprise. Les 10 vues pendant la panne sont perdues. Si leur conservation devient obligatoire, évaluer une écriture de secours idempotente avec déduplication à la reprise.

### Rejouer après un arrêt de sécurité

La version livrée interrompt la campagne au seuil CPU avant les tests de panne. Lors des mesures livrées, le contrôle de reprise a été exécuté après une pause avant de signaler cet arrêt. Pour reproduire séparément la concurrence et la panne une fois la machine disponible, conserver le test de fumée et ignorer les paliers avec les commandes suivantes.

```powershell
$env:OUTPUT = 'reprise-01'
$env:RECOVERY_ONLY = '1'
.\.venv\Scripts\python.exe -B -u load-tests/run.py
Remove-Item Env:RECOVERY_ONLY
```

Lire recovery.json dans le dossier de rejeu. Le générateur HTML requiert des séries k6 comparatives.
