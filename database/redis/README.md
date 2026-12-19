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

## Vues et classement horaire

Pour un identifiant fictif `0123456789abcdef01234567` et une vue à 14 h UTC le 19 décembre 2026 :

- `newsflow:views:total:0123456789abcdef01234567` conserve le total sans expiration.
- `newsflow:views:dirty` référence les identifiants à synchroniser.
- `newsflow:trending:2026121914` est un ensemble trié expirant 172 800 secondes après la première vue. Les lectures et les vues suivantes ne prolongent pas ce délai.

Le script Lua initialise le compteur absent depuis MongoDB, puis exécute INCR, SADD et ZINCRBY de façon atomique sur Redis autonome. Une lecture du DTO en cache ne suffit pas pour initialiser le compteur. Les réponses publiques superposent les valeurs Redis aux instantanés JSON, avec MGET pour les listes.

Toutes les cinq minutes, le job lit les identifiants modifiés et traite des lots de 500. MongoDB applique $max aux totaux absolus sans créer de document. Après confirmation, un deuxième script retire uniquement les identifiants dont la valeur est inchangée. Une panne après écriture et avant acquittement laisse le lot rejouable. Un incrément concurrent reste en attente pour le cycle suivant.

Les vues reçues sans Redis ne sont pas mises en file. Une perte du contenu Redis avant synchronisation peut perdre les vues non persistées. Une erreur réseau après envoi ne permet pas de savoir si le script a réussi, donc le serveur ne relance pas automatiquement le comptage. Les classements horaires ne sont pas archivés dans MongoDB.
