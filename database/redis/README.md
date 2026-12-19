# Redis — cache de lecture

MongoDB reste la source de vérité. Un succès Redis retourne le DTO JSON directement. Après un échec de lecture, le service interroge MongoDB. Seuls les résultats valides sont mis en cache. Les délais configurés sont de 800 ms par commande et 1 000 ms pour la connexion. Ils ne bornent pas le temps total d’une requête.

| Clé | TTL en secondes |
| --- | ---: |
| `newsflow:homepage` | 60 |
| `newsflow:article:slug:{slug}` et `newsflow:article:id:{id}` | 600 |
| `newsflow:category:{slug}:page:{page}:size:{size}` | 120 |
| `newsflow:related:{id}` | 300 |

Les ensembles `newsflow:cache-keys:category:{slug}` expirent après 300 s. Les registres inverses article, section, author et tag par identifiant expirent après 900 s. Les inscriptions renouvellent leur TTL. Les registres peuvent conserver des références expirées. Après une mutation MongoDB, le service lit les ensembles concernés et utilise UNLINK pour retirer les données et les registres. Un changement de rubrique cible les deux rubriques. L’identifiant de l’article permet de retrouver son ancien slug. Les listes liées nouvellement pertinentes peuvent attendre leur expiration. Une lecture concurrente peut republier une ancienne valeur jusqu’au TTL.

Si une invalidation échoue, le processus contourne Redis pendant 600 s (TTL maximal par défaut). Cette protection locale disparaît au redémarrage. La bascule manuelle et les statistiques sont également locales.

## Vérification locale de phase 6

Copie isolée de 500 articles publiés et des référentiels, 20 tours séquentiels par mode après une lecture de chauffe par URL. Mêmes trois URL, JWT joint aux requêtes, cache désactivé puis chaud. Médianes HTTP côté client en ms.

| Route | Désactivé | Chaud |
| --- | ---: | ---: |
| Accueil | 570,00 | 66,24 |
| Article par slug | 88,30 | 50,27 |
| Rubrique | 135,39 | 49,95 |

60 hits sur 60 à chaud. Le pilote a relevé 501 commandes de lecture sans cache et 61 à chaud, authentification et consultation des métriques comprises. Le premier relevé Redis à froid a pris 2 804 ms, le suivant 17 ms. Avec une adresse locale sans serveur Redis, les deux requêtes ont abouti depuis MongoDB, avec un maximum serveur de 3 376 ms. Ces mesures séquentielles dépendent de la charge du poste. Les essais k6 sont réservés à la phase 10.
