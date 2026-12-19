# NewsFlow · Mesures et interprétation

**Question étudiée** — À charge comparable, dans quelle mesure le cache de lecture réduit-il les commandes MongoDB et le délai perçu par le client ?

Le poste de validation Windows dispose d'un Intel Core i5-6300U à 2,40 GHz, de quatre processeurs logiques et d'environ 19,9 Gio de RAM visibles. Docker Desktop héberge MongoDB 7.0, Redis 7.4 et k6 2.4.0. Le backend utilise Java 21 et Spring Boot 3.4.5. Le navigateur, la JVM, le générateur et les bases partagent les ressources du poste. Cette configuration décrit l'environnement local, sans relevé détaillé des quotas Docker à chaque série.

## Phase 6 · Validation du cache

Sur une copie de 500 articles publiés, le client authentifié a exécuté 20 tours séquentiels après préchauffage. Les médianes HTTP relevées sont de 570,00 → 66,24 ms pour l'accueil, 88,30 → 50,27 ms pour le détail et 135,39 → 49,95 ms pour une rubrique. Les lectures MongoDB passent de 501 à 61, soit −87,82 %, avec 60 hits sur 60. Le comptage inclut le profil et les métriques. [Protocole et mesures initiales](../database/redis/README.md).

## Phase 9 · Comparateur du monitoring

Le bouton Comparer mesure une série interne sur les mêmes articles en contournant le cache, en partant à froid puis à chaud. Ce contrôle porte sur le service. Il exclut le trajet HTTP complet du navigateur. Aucun relevé historique chiffré distinct de la phase 9 n'est identifié dans les fichiers de résultats. Le tableau rapporte deux relectures du contrôle Playwright de phase 9 sur une copie de 100 articles, à raison de cinq appels par mode.

| Exécution | Désactivé, ms | Froid, ms | Chaud, ms | Lectures A / B / C |
|---|---:|---:|---:|---|
| Audit de phase 10 | 41,93 | 139,78 | 44,87 | 15 / 15 / 0 |
| Audit final | 136,82 | 318,49 | 23,83 | 15 / 15 / 0 |

Les deux contrôles ont enregistré cinq misses en B et cinq hits en C. Le chaud a parfois été plus lent que le contournement malgré zéro lecture MongoDB. Cinq observations ne permettent pas d'isoler le coût réseau, la sérialisation ou la contention. Ces mesures ne fournissent pas de P99 comparable à k6.

## Phase 10 · Charge HTTP

[Protocole reproductible](../load-tests/README.md) · [Rapport interactif hors ligne](../load-tests/results/rapport.html) · [CSV avec P50, P95, P99 Spring et HTTP](../load-tests/results/mesures.csv) · [Points bruts](../load-tests/results/raw/) · [Pilote](../load-tests/results/pilot/)

Le smoke test précède les paliers. Copie de 50 000 articles et 100 000 commentaires, 200 requêtes par ligne, mêmes routes et distribution. Le détail représente 50 %, l'accueil 15 %, les listes, rubriques et tendances 10 % chacune et la recherche 5 %. Le détail désactive le suivi des vues. La montée progressive est réglée à 12 VU/s et la pause à 2,5 secondes. A désactive la lecture en cache, B démarre à froid et se remplit, C est préchauffé. La campagne pilote plus rapide reste séparée.

| VU | Cache | Moy. HTTP | P50 | P95 | P99 | Req/s | Hits / Misses | Taux | Lectures MongoDB | Moy. Spring | CPU hôte moyen |
|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
|10|A désactivé|148,96|81,94|523,29|1198,66|3,68|0 / 0|—|941|119,45|84,38 %|
|10|B départ froid|103,91|39,07|492,99|901,04|3,74|130 / 20|86,67 %|211|76,00|71,62 %|
|10|C préchauffé|46,85|28,71|144,67|239,56|3,87|149 / 1|99,33 %|135|29,73|69,48 %|
|50|A désactivé|108,89|60,00|376,17|558,96|13,61|0 / 0|—|941|90,82|87,99 %|
|50|B départ froid|111,61|55,60|307,65|961,43|13,74|129 / 21|86,00 %|216|87,82|82,73 %|
|50|C préchauffé|283,49|242,43|668,24|877,05|12,92|150 / 0|100 %|121|177,40|99,32 %|

Taux d’erreur HTTP de 0 % pour les six séries, soit 1 200 requêtes.

![Latences, débit et accès MongoDB](../load-tests/results/graphiques.png)

Toutes les latences sont en millisecondes. Le taux de hits porte sur les 150 lectures éligibles. Les commandes MongoDB incluent la lecture du profil au relevé. Le gain relatif en temps ou en lectures vaut (A − mode) / A. Pour le débit, le signe est inversé.

- À 10 VU, C réduit la moyenne HTTP de 68,55 %, le P95 de 72,35 % et les lectures de 85,65 %. Le débit gagne 5,13 %. Le cache évite des lectures sur des URL répétées. Un miss subsiste.
- À 50 VU, B améliore le P95 mais dégrade le P99. C économise 87,14 % des lectures et augmente la moyenne de 160,33 %. Le débit recule de 5,11 %. Le CPU moyen atteint 99,32 %. Le pilote avait atteint environ 98 % en B. Le seuil de sécurité de 97 % a interrompu les deux montées. **100 et 200 VU non exécutés.**
- Les temps Spring et HTTP augmentent ensemble à 50 VU en C. La saturation est observée. Sa répartition entre services reste inconnue. Une série par mode à cette cadence, un ordre fixe, un classement initialement vide et peu de valeurs extrêmes limitent la généralisation. Le débit dépend des pauses. Il ne mesure pas la capacité maximale.

## Concurrence et panne

Sur [la copie isolée](../load-tests/results/raw/recovery.json), 40 consultations avec dix travailleurs ont produit 40 totaux distincts et un score horaire de 40. Le total durable est passé de 2 058 à 2 098 puis est resté à 2 098 au second contrôle, avec une synchronisation ramenée à trois secondes. Pendant la modification du titre, 17 lectures sur 60 ont vu la nouvelle valeur. Après modification, les dix contrôles ont vu le nouveau titre.

Les lots Python authentifiés de dix lectures ont pris en moyenne 96,23 ms avant la panne, 1 672,22 ms pendant et 454,21 ms au retour immédiat. Zéro erreur HTTP sur ces lots. Les dix vues de la panne ont été perdues. Après dix vues supplémentaires le total final est de 2 108 au lieu de 2 118. L'accès aux articles et la durabilité du comptage sont deux propriétés différentes.

## Prochaine expérience

Séparer le générateur du serveur, instrumenter CPU par processus, pauses JVM et temps Redis par route, alterner l'ordre des modes et répéter des paliers plus longs sous le seuil CPU. Évaluer ensuite un mécanisme de secours idempotent si chaque vue doit être conservée. Ne pas extrapoler les séries locales à une production.
