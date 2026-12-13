# Mesures des choix de modélisation MongoDB

`bench-modelisation.js` compare chaque choix de modélisation d'OliveConnect à son alternative
(référence manuelle / @DBRef / imbrication, index / sans index, agrégation serveur / calcul Java, etc.)
sur une base MongoDB 7 jetable remplie de données synthétiques. `resultats.json` contient les résultats
utilisés dans la présentation.

```bash
docker run -d --rm --name oc-bench -p 127.0.0.1:27099:27017 mongo:7
npm install mongodb
node bench-modelisation.js      # écrit results.json
docker stop oc-bench
```

Les temps absolus dépendent de la machine ; ce sont les rapports entre les deux options qui comptent.
