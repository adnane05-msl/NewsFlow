# NewsFlow en 13 minutes

Avant la séance, suivre le [guide de lancement](README.md), vérifier les deux états healthy et ouvrir le [site](http://localhost:5173), [Swagger](http://localhost:8080/swagger-ui/index.html), le [monitoring](http://localhost:5173/admin/monitoring) et le [rapport hors ligne](load-tests/results/rapport.html). Garder le terminal de connexion et le gestionnaire de mots de passe hors projection. Préparer la page de résultats si Docker ralentit.

| Minutes | Manipulation | Point à expliquer ou à vérifier |
|---|---|---|
| 0–2 | Montrer le [diagramme](docs/ARCHITECTURE.md) et les volumes ci-dessous. | Comment servir les lectures répétées et compter les vues sans écrire chaque clic dans MongoDB ? Séparer catalogue durable et état à haute fréquence. |
| 2–4 | Accueil, rubrique, recherche « cloud », filtre, page suivante si disponible, puis fiche. | Comparer l'ordre de pertinence et le tri par date. Montrer auteur, tags, articles similaires et commentaires. |
| 4–6 | Ouvrir une fiche normalement puis via son URL avec `?trackView=false`. Ouvrir [Tendances](http://localhost:5173/trending). | La première ouverture ajoute une vue. La seconde sert à vérifier le compteur. Le classement porte sur l'heure UTC en cours. Un article peut rester hors du top. |
| 6–8 | Se connecter via [Administration](http://localhost:5173/admin/login) hors projection. Montrer la liste, ouvrir le formulaire d'un article et annuler. Afficher les commentaires en attente. | Expliquer brouillon, publication, invalidation et modération. Réserver les écritures à une copie jetable. |
| 8–10 | Afficher les états MongoDB et Redis, puis **Comparer**. | Lire temps et accès MongoDB pour les trois modes. Ne pas basculer le cache global ni remettre les métriques à zéro. |
| 10–12 | Ouvrir le graphique k6 et comparer 10 puis 50 VU. | À 10 VU, 149 → 47 ms. À 50 VU, 109 → 283 ms malgré 87 % de lectures en moins. Expliquer la saturation du poste et l'arrêt avant 100 VU. |
| 12–13 | Conclure sur la panne simulée, puis se déconnecter. | Dix lectures réussies mais dix vues perdues. Proposer de séparer la charge et d'étudier une reprise idempotente. Ne pas couper Redis pendant la soutenance. |

## Observations en lecture seule

Exécuter depuis la racine dans PowerShell. L'URI reste en variable de processus et la commande refuse tout autre port. Les deux premiers comptages peuvent prendre quelques secondes.

```powershell
$env:MONGO_URI = ((Get-Content .env | Where-Object { $_ -match '^MONGO_URI=' }) -split '=',2)[1]
if ($env:MONGO_URI -notmatch '@(localhost|127\.0\.0\.1):27018/newsflow\?') { throw 'Vérifier la cible Docker' }
mongosh --nodb --quiet --eval 'const n=connect(process.env.MONGO_URI); print(n.articles.countDocuments({}),n.comments.countDocuments({})); printjson(n.articles.getIndexes().map(i=>i.name))'
mongosh --nodb --quiet --eval 'const n=connect(process.env.MONGO_URI); printjson(n.articles.aggregate([{$group:{_id:`$status`,total:{$sum:1}}}]).toArray())'
Remove-Item Env:MONGO_URI
```

Dans le terminal suivant, lire les scores du plus élevé au plus faible et la durée restante en secondes. Une clé absente donne un TTL de −2. Dans ce cas, ouvrir une fiche normalement et vérifier l'heure UTC. Le nombre d'identifiants en attente peut être nul après synchronisation.

```powershell
docker exec newsflow-redis sh -c 'export REDISCLI_AUTH=$REDIS_PASSWORD; redis-cli PING; redis-cli TTL newsflow:homepage; redis-cli SCARD newsflow:views:dirty; redis-cli ZREVRANGE newsflow:trending:$(date -u +%Y%m%d%H) 0 4 WITHSCORES; redis-cli TTL newsflow:trending:$(date -u +%Y%m%d%H)'
```

Les identifiants du classement correspondent aux articles MongoDB. Le score horaire et le total historique ont des horizons différents. Pour montrer le plan d'une recherche, utiliser [les requêtes commentées](database/mongodb/README.md).
