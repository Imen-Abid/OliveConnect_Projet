// Removes the data left behind by old test runs (before tests used their own
// "oliveconnect_test" database) from a development database or from the
// db/seed dump, while keeping the real demo data and every link between them.
//
// Usage (mongosh), dry run by default -- prints what would be removed:
//   mongosh "<uri>/<db>" scripts/nettoyer-donnees-test.js
//   mongosh "<uri>/<db>" --eval "var appliquer = true" scripts/nettoyer-donnees-test.js
//
// What counts as test data: test accounts are created with a timestamped
// address (e.g. agriculteur-18229799132598@example.com). Everything owned by or
// hanging off them goes too (vergers, demandes, tournées, pressoirs...), plus
// test records with no owner field, recognised by the names the tests give them.

const APPLIQUER = typeof appliquer !== 'undefined' && appliquer === true;
const COMPTE_TEST = /-\d{10,}@example\.com$/;
const SOURCE_TEST = /-\d{10,}$/; // Meteo-Dup-…, Capteur-Bad-…
const RESSOURCE_TEST = /^(TR-FLOW-\d+|TR-Affect|TR-X|TR-Y|TR-IDX-\d+|OUV-IDX-\d+|OUV-X)$/;

const ids = (cursor) => cursor.toArray().map((d) => d._id.toString());
const oid = (list) => list.map((s) => ObjectId(s));

// What is kept, top-down along the references.
const users = ids(db.utilisateurs.find({ email: { $not: COMPTE_TEST } }, { _id: 1 }));
const vergers = ids(db.vergers.find({ agriculteurId: { $in: users } }, { _id: 1 }));
const tournees = ids(db.tournees.find({ chefEquipeId: { $in: users } }, { _id: 1 }));
const demandes = ids(db.demandes_recolte.find({ vergerId: { $in: vergers } }, { _id: 1 }));
const alertes = ids(db.alertes.find({ vergerId: { $in: vergers } }, { _id: 1 }));
const pressoirs = ids(db.pressoirs.find({ responsableId: { $in: users } }, { _id: 1 }));
const sources = ids(db.sources_externes.find({ nom: { $not: SOURCE_TEST } }, { _id: 1 }));
const affectations = ids(db.affectations.find({ tourneeId: { $in: tournees } }, { _id: 1 }));
const ressourcesAffectees = db.affectations.find({ _id: { $in: oid(affectations) } }).toArray().map((a) => a.ressourceId);
const ressources = ids(db.ressources.find({
  $or: [{ _id: { $in: oid(ressourcesAffectees) } }, { reference: { $not: RESSOURCE_TEST } }],
}, { _id: 1 }));

// Filter for what goes, per collection.
const aSupprimer = {
  utilisateurs: { _id: { $nin: oid(users) } },
  vergers: { _id: { $nin: oid(vergers) } },
  tournees: { _id: { $nin: oid(tournees) } },
  demandes_recolte: { _id: { $nin: oid(demandes) } },
  alertes: { _id: { $nin: oid(alertes) } },
  notifications: { $or: [{ utilisateurId: { $nin: users } }, { alerteId: { $exists: true, $ne: null, $nin: alertes } }] },
  pressoirs: { _id: { $nin: oid(pressoirs) } },
  receptions: { $or: [{ pressoirId: { $nin: pressoirs } }, { tourneeId: { $exists: true, $ne: null, $nin: tournees } }] },
  incidents: { tourneeId: { $nin: tournees } },
  affectations: { _id: { $nin: oid(affectations) } },
  ressources: { _id: { $nin: oid(ressources) } },
  demandes_inscription: { email: COMPTE_TEST },
  sources_externes: { _id: { $nin: oid(sources) } },
  mesures_meteo: { sourceId: { $nin: sources } },
  mesures_maturite: { $or: [{ capteurId: { $nin: sources } }, { vergerId: { $nin: vergers } }] },
};

print(APPLIQUER ? '== Suppression ==' : '== Simulation (rien n\'est supprimé ; --eval "var appliquer = true" pour appliquer) ==');
for (const [collection, filtre] of Object.entries(aSupprimer)) {
  const avant = db[collection].countDocuments();
  const n = APPLIQUER ? db[collection].deleteMany(filtre).deletedCount : db[collection].countDocuments(filtre);
  print(`${collection.padEnd(22)} ${String(n).padStart(4)} supprimé(s) sur ${avant}`);
}

if (APPLIQUER) {
  // Kept records may still point at removed ones: drop those links rather than leave them dangling.
  db.tournees.find().forEach((t) => {
    const gardees = (t.demandeIds || []).filter((id) => demandes.includes(id));
    if (gardees.length !== (t.demandeIds || []).length) db.tournees.updateOne({ _id: t._id }, { $set: { demandeIds: gardees } });
  });
  db.demandes_recolte.updateMany({ tourneeId: { $exists: true, $ne: null, $nin: tournees } }, { $unset: { tourneeId: '' } });
  db.demandes_recolte.updateMany({ responsableCollecteId: { $exists: true, $ne: null, $nin: users } }, { $unset: { responsableCollecteId: '' } });
  db.alertes.updateMany({ responsableCollecteId: { $exists: true, $ne: null, $nin: users } }, { $unset: { responsableCollecteId: '' } });
  db.demandes_inscription.updateMany({ administrateurId: { $exists: true, $ne: null, $nin: users } }, { $unset: { administrateurId: '' } });
}

// Integrity report: every reference that points at nothing.
const existe = (collection) => new Set(ids(db[collection].find({}, { _id: 1 })));
const cibles = {
  utilisateurs: existe('utilisateurs'), vergers: existe('vergers'), tournees: existe('tournees'),
  demandes_recolte: existe('demandes_recolte'), alertes: existe('alertes'), pressoirs: existe('pressoirs'),
  ressources: existe('ressources'), sources_externes: existe('sources_externes'),
};
const liens = [
  ['vergers', 'agriculteurId', 'utilisateurs'], ['tournees', 'chefEquipeId', 'utilisateurs'],
  ['tournees', 'demandeIds', 'demandes_recolte'], ['demandes_recolte', 'vergerId', 'vergers'],
  ['demandes_recolte', 'agriculteurId', 'utilisateurs'], ['demandes_recolte', 'tourneeId', 'tournees'],
  ['demandes_recolte', 'responsableCollecteId', 'utilisateurs'], ['alertes', 'vergerId', 'vergers'],
  ['alertes', 'responsableCollecteId', 'utilisateurs'], ['notifications', 'utilisateurId', 'utilisateurs'],
  ['notifications', 'alerteId', 'alertes'], ['pressoirs', 'responsableId', 'utilisateurs'],
  ['receptions', 'pressoirId', 'pressoirs'], ['receptions', 'tourneeId', 'tournees'],
  ['receptions', 'responsablePressoirId', 'utilisateurs'], ['incidents', 'tourneeId', 'tournees'],
  ['incidents', 'chefEquipeId', 'utilisateurs'], ['affectations', 'tourneeId', 'tournees'],
  ['affectations', 'ressourceId', 'ressources'], ['mesures_meteo', 'sourceId', 'sources_externes'],
  ['mesures_maturite', 'capteurId', 'sources_externes'], ['mesures_maturite', 'vergerId', 'vergers'],
];
let cassees = 0;
for (const [collection, champ, cible] of liens) {
  db[collection].find({ [champ]: { $exists: true, $ne: null } }, { [champ]: 1 }).forEach((d) => {
    for (const ref of [].concat(d[champ])) {
      if (!cibles[cible].has(String(ref))) {
        cassees++;
        if (APPLIQUER) print(`  lien cassé: ${collection}.${champ} = ${ref} (${d._id})`);
      }
    }
  });
}
print(`Liens vers des documents inexistants : ${cassees}`);
