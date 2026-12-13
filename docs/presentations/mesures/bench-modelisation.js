// Benchmark des choix de modélisation OliveConnect sur un MongoDB 7 jetable.
// Données synthétiques à l'échelle d'une saison ; chaque mesure = médiane de N exécutions.
const { MongoClient, ObjectId, DBRef } = require("mongodb");
const { BSON } = require("mongodb");
const fs = require("fs");

const URI = "mongodb://127.0.0.1:27099";
const N_AGRI = 2000, N_AUTRES = 300, N_VERGERS = 10000, N_DEMANDES = 50000, N_TOURNEES = 2000, PAR_TOURNEE = 25;
const N_PRESSOIRS = 20, N_RECEPTIONS = 60000, N_NOTIFS = 200000, RUNS = 200;

const rnd = (a, b) => a + Math.random() * (b - a);
const pick = (arr) => arr[Math.floor(Math.random() * arr.length)];
const bytes = (o) => BSON.calculateObjectSize(o);
const jsonBytes = (o) => Buffer.byteLength(JSON.stringify(o));
async function median(fn, runs = RUNS) {
  for (let i = 0; i < 10; i++) await fn(); // échauffement
  const t = [];
  for (let i = 0; i < runs; i++) { const s = process.hrtime.bigint(); await fn(); t.push(Number(process.hrtime.bigint() - s) / 1e6); }
  t.sort((a, b) => a - b);
  return +t[Math.floor(t.length / 2)].toFixed(3);
}
async function insertBatches(col, docs) { for (let i = 0; i < docs.length; i += 5000) await col.insertMany(docs.slice(i, i + 5000), { ordered: false }); }

(async () => {
  const client = await MongoClient.connect(URI);
  const db = client.db("bench");
  await db.dropDatabase();
  const R = {};

  // ---------- données ----------
  const roles = ["AGRICULTEUR", "CHEF_EQUIPE", "RESPONSABLE_COLLECTE", "RESPONSABLE_LOGISTIQUE", "RESPONSABLE_PRESSOIR", "ADMINISTRATEUR"]
    .map((n) => ({ _id: new ObjectId(), nom: n, description: "Rôle " + n.toLowerCase().replace(/_/g, " ") + " de la plateforme OliveConnect", permissions: ["LIRE", "ECRIRE", "VALIDER"] }));
  await db.collection("roles").insertMany(roles);
  const sous = ["ChefEquipe", "ResponsableCollecte", "ResponsableLogistique", "ResponsablePressoir", "Administrateur"];
  const users = [];
  for (let i = 0; i < N_AGRI; i++) users.push({ _id: new ObjectId(), _class: "com.oliveconnect.entity.utilisateurs.Agriculteur", nom: "Nom" + i, prenom: "Prenom" + i, email: `agri${i}@exemple.tn`, telephone: "+216 20 000 " + String(i).padStart(3, "0"), motDePasse: "$2a$10$" + "x".repeat(53), roleId: roles[0]._id.toHexString(), adresse: "Route de Sfax km " + i, numeroAdherent: "AD-" + i, actif: true });
  for (let i = 0; i < N_AUTRES; i++) { const k = i % 5; users.push({ _id: new ObjectId(), _class: "com.oliveconnect.entity.utilisateurs." + sous[k], nom: "Staff" + i, prenom: "P" + i, email: `staff${i}@exemple.tn`, telephone: "+216 50 000 " + i, motDePasse: "$2a$10$" + "y".repeat(53), roleId: roles[k + 1]._id.toHexString(), matricule: "M-" + i, actif: true }); }
  await insertBatches(db.collection("utilisateurs"), users);
  await db.collection("utilisateurs").createIndex({ email: 1 }, { unique: true });
  const agris = users.slice(0, N_AGRI);

  // vergers : 3 variantes de lien vers l'agriculteur
  const vergersRef = [], vergersDbref = [], vergersEmbed = [];
  for (let i = 0; i < N_VERGERS; i++) {
    const a = agris[i % N_AGRI], _id = new ObjectId();
    const base = { _id, nom: "Verger " + i, localisation: { type: "Point", coordinates: [rnd(8.5, 11.0), rnd(33.5, 37.0)] }, superficie: +rnd(1, 40).toFixed(1), rendementEstime: +rnd(500, 4000).toFixed(0), statutVerger: "ACTIF", variete: pick(["Chemlali", "Chetoui", "Oueslati"]) };
    vergersRef.push({ ...base, agriculteurId: a._id.toHexString() });
    vergersDbref.push({ ...base, agriculteur: new DBRef("utilisateurs", a._id) });
    const { motDePasse, ...aPublic } = a;
    vergersEmbed.push({ ...base, agriculteur: { ...a, role: roles[0] } });
  }
  await insertBatches(db.collection("vergers_ref"), vergersRef);
  await insertBatches(db.collection("vergers_dbref"), vergersDbref);
  await insertBatches(db.collection("vergers_embed"), vergersEmbed);
  await insertBatches(db.collection("vergers_noidx"), vergersRef.map((v) => ({ ...v })));
  await db.collection("vergers_ref").createIndex({ agriculteurId: 1 });
  await db.collection("vergers_ref").createIndex({ localisation: "2dsphere" });
  await db.collection("vergers_dbref").createIndex({ "agriculteur.$id": 1 });
  await db.collection("vergers_embed").createIndex({ "agriculteur._id": 1 });

  // demandes + tournées (manuel et DBRef)
  const tournees = [], demRef = [], demDbref = [], tourDbref = [];
  for (let t = 0; t < N_TOURNEES; t++) tournees.push({ _id: new ObjectId(), datePrevue: new Date(2026, 10, 1 + (t % 28)), statutTournee: "PLANIFIEE", chefEquipeId: users[N_AGRI]._id.toHexString(), quantiteTotale: 0, demandeIds: [], version: 0 });
  for (let d = 0; d < N_DEMANDES; d++) {
    const v = vergersRef[d % N_VERGERS], t = tournees[Math.floor(d / PAR_TOURNEE) % N_TOURNEES], _id = new ObjectId();
    const base = { _id, dateSouhaitee: new Date(2026, 10, 1 + (d % 28)), quantiteEstimee: +rnd(200, 3000).toFixed(0), typeRecolte: pick(["MANUELLE", "MECANIQUE"]), statutRecolte: "VALIDEE", commentaire: "Demande de récolte saison 2026", version: 0 };
    demRef.push({ ...base, vergerId: v._id.toHexString(), agriculteurId: v.agriculteurId, tourneeId: t._id.toHexString() });
    demDbref.push({ ...base, verger: new DBRef("vergers_dbref", v._id), tournee: new DBRef("tournees_dbref", t._id) });
    if (t.demandeIds.length < PAR_TOURNEE) t.demandeIds.push(_id.toHexString());
  }
  tournees.forEach((t) => tourDbref.push({ ...t, demandeIds: undefined, demandes: t.demandeIds.map((id) => new DBRef("demandes_dbref", new ObjectId(id))) }));
  await insertBatches(db.collection("demandes_ref"), demRef);
  await insertBatches(db.collection("demandes_dbref"), demDbref);
  await insertBatches(db.collection("tournees_ref"), tournees);
  await insertBatches(db.collection("tournees_dbref"), tourDbref);
  await db.collection("demandes_ref").createIndex({ tourneeId: 1 });
  await db.collection("demandes_ref").createIndex({ vergerId: 1 });

  // réceptions avec pesées imbriquées vs collection séparée
  const pressoirs = Array.from({ length: N_PRESSOIRS }, () => new ObjectId().toHexString());
  const recEmb = [], recSep = [], pesSep = [];
  for (let r = 0; r < N_RECEPTIONS; r++) {
    const _id = new ObjectId(), np = 5;
    const pes = Array.from({ length: np }, (_, k) => { const b = +rnd(200, 1500).toFixed(1); return { id: new ObjectId().toHexString(), poidsBrut: b, poidsNet: +(b * 0.94).toFixed(1), datePesee: new Date(2026, 10, 1 + (r % 28), 8 + k) }; });
    const base = { _id, pressoirId: pressoirs[r % N_PRESSOIRS], tourneeId: new ObjectId().toHexString(), statutReception: Math.random() < 0.1 ? "EN_ATTENTE" : "CONFIRMEE", indiceMaturite: +rnd(1, 7).toFixed(1), qualite: pick(["EXTRA", "BONNE", "MOYENNE"]), dateReception: new Date(2026, 10, 1 + (r % 28)), version: 0 };
    const poidsNet = +pes.reduce((s, p) => s + p.poidsNet, 0).toFixed(1);
    recEmb.push({ ...base, poidsNet, pesees: pes });
    recSep.push({ ...base, poidsNet });
    pes.forEach((p) => pesSep.push({ ...p, _id: new ObjectId(), receptionId: _id.toHexString() }));
  }
  await insertBatches(db.collection("receptions"), recEmb);
  await insertBatches(db.collection("receptions_sep"), recSep);
  await insertBatches(db.collection("pesees_sep"), pesSep);
  await db.collection("receptions").createIndex({ pressoirId: 1 });
  await db.collection("pesees_sep").createIndex({ receptionId: 1 });

  // notifications : index composé vs aucun
  const notifs = [];
  for (let i = 0; i < N_NOTIFS; i++) notifs.push({ utilisateurId: agris[i % N_AGRI]._id.toHexString(), titre: "Tournée planifiée", message: "Votre demande a été ajoutée à une tournée.", lu: Math.random() < 0.8, dateEnvoi: new Date(2026, 10, 1 + (i % 28), i % 24) });
  await insertBatches(db.collection("notifications"), notifs);
  await insertBatches(db.collection("notifications_noidx"), notifs.map(({ _id, ...n }) => n));
  await db.collection("notifications").createIndex({ utilisateurId: 1, lu: 1 });

  // héritage : 6 collections séparées pour comparaison
  const parType = {};
  users.forEach((u) => { const k = u._class.split(".").pop(); (parType[k] ||= []).push(u); });
  for (const [k, list] of Object.entries(parType)) { await insertBatches(db.collection("u_" + k), list); await db.collection("u_" + k).createIndex({ email: 1 }, { unique: true }); }
  const typeCols = Object.keys(parType).map((k) => db.collection("u_" + k));

  console.log("données chargées");

  // ================= 1. Taille des documents (lien) =================
  const avg = async (name) => (await db.command({ collStats: name })).avgObjSize;
  R.tailleVerger = { reference: await avg("vergers_ref"), dbref: await avg("vergers_dbref"), imbrication: await avg("vergers_embed") };
  const idxSize = async (name, idx) => (await db.command({ collStats: name })).indexSizes[idx];
  R.tailleIndexLien = { reference: await idxSize("vergers_ref", "agriculteurId_1"), dbref: await idxSize("vergers_dbref", "agriculteur.$id_1") };

  // ================= 2. Charger une tournée =================
  const tRef = db.collection("tournees_ref"), dRef = db.collection("demandes_ref");
  const tDb = db.collection("tournees_dbref"), dDb = db.collection("demandes_dbref"), vDb = db.collection("vergers_dbref"), uCol = db.collection("utilisateurs");
  const tIds = tournees.map((t) => t._id);
  let rtRef = 0, rtDb = 0, bRef = 0, bDb = 0;
  // référence manuelle : la tournée puis ses demandes (ce dont l'écran a besoin)
  const loadRef = async () => {
    const t = await tRef.findOne({ _id: pick(tIds) });
    const ds = await dRef.find({ _id: { $in: t.demandeIds.map((x) => new ObjectId(x)) } }).toArray();
    rtRef = 2; bRef = jsonBytes({ ...t, demandes: ds });
  };
  // @DBRef eager, résolu référence par référence (comportement par défaut de Spring)
  const loadDbref = async () => {
    let rt = 1;
    const t = await tDb.findOne({ _id: pick(tIds) });
    const ds = [];
    for (const r of t.demandes) {
      const d = await dDb.findOne({ _id: r.oid }); rt++;
      const v = await vDb.findOne({ _id: d.verger.oid }); rt++;
      v.agriculteur = await uCol.findOne({ _id: v.agriculteur.oid }); rt++;
      d.verger = v; ds.push(d);
    }
    rtDb = rt; bDb = jsonBytes({ ...t, demandes: ds });
  };
  R.chargerTournee = { tempsMs: { reference: await median(loadRef), dbref: await median(loadDbref) } };
  R.chargerTournee.allersRetours = { reference: rtRef, dbref: rtDb };
  R.chargerTournee.jsonOctets = { reference: bRef, dbref: bDb };

  // ================= 3. JSON d'un verger renvoyé à Angular =================
  const vr = vergersRef[0];
  const vd = { ...vergersDbref[0], agriculteur: users[0] };
  R.jsonVerger = { reference: jsonBytes(vr), dbref: jsonBytes(vd), imbrication: jsonBytes(vergersEmbed[0]) };

  // ================= 4. Requête vergers d'un agriculteur : index vs scan =================
  const aIds = agris.map((a) => a._id.toHexString());
  const ex = async (col, filter) => (await db.collection(col).find(filter).explain("executionStats")).executionStats;
  const a0 = aIds[7];
  const eIdx = await ex("vergers_ref", { agriculteurId: a0 }), eScan = await ex("vergers_noidx", { agriculteurId: a0 });
  R.indexVergers = {
    docsExamines: { index: eIdx.totalDocsExamined, scan: eScan.totalDocsExamined },
    tempsMs: { index: await median(() => db.collection("vergers_ref").find({ agriculteurId: pick(aIds) }).toArray()), scan: await median(() => db.collection("vergers_noidx").find({ agriculteurId: pick(aIds) }).toArray(), 50) },
  };

  // ================= 5. Notifications non lues : index composé vs scan =================
  const nIdx = await ex("notifications", { utilisateurId: a0, lu: false }), nScan = await ex("notifications_noidx", { utilisateurId: a0, lu: false });
  R.indexNotifications = {
    docsExamines: { index: nIdx.totalDocsExamined, scan: nScan.totalDocsExamined },
    tempsMs: { index: await median(() => db.collection("notifications").find({ utilisateurId: pick(aIds), lu: false }).toArray()), scan: await median(() => db.collection("notifications_noidx").find({ utilisateurId: pick(aIds), lu: false }).toArray(), 30) },
  };

  // ================= 6. Géospatial : 2dsphere vs scan =================
  const geo = () => ({ localisation: { $geoWithin: { $centerSphere: [[rnd(9, 10.5), rnd(34, 36.5)], 10 / 6378.1] } } });
  const gIdx = await ex("vergers_ref", geo()), gScan = await ex("vergers_noidx", geo());
  R.geo = {
    docsExamines: { index: gIdx.totalDocsExamined, scan: gScan.totalDocsExamined },
    tempsMs: { index: await median(() => db.collection("vergers_ref").find(geo()).toArray()), scan: await median(() => db.collection("vergers_noidx").find(geo()).toArray(), 50) },
  };

  // ================= 7. $in groupé vs boucle de findById (N+1) =================
  const ids25 = () => { const t = pick(tournees); return t.demandeIds.map((x) => new ObjectId(x)); };
  R.inVsBoucle = {
    tempsMs: {
      in: await median(() => dRef.find({ _id: { $in: ids25() } }).toArray()),
      boucle: await median(async () => { for (const id of ids25()) await dRef.findOne({ _id: id }); }),
    },
    allersRetours: { in: 1, boucle: PAR_TOURNEE },
  };

  // ================= 8. Agrégation serveur vs calcul côté Java =================
  const recs = db.collection("receptions");
  let bAgg = 0, bCli = 0;
  const agg = async () => {
    const r = await recs.aggregate([{ $match: { pressoirId: pick(pressoirs), statutReception: "CONFIRMEE" } }, { $group: { _id: null, nombreReceptions: { $sum: 1 }, quantiteTotale: { $sum: "$poidsNet" }, qualiteMoyenne: { $avg: "$indiceMaturite" } } }]).toArray();
    bAgg = bytes(r[0]);
  };
  const cli = async () => {
    const rs = await recs.find({ pressoirId: pick(pressoirs), statutReception: "CONFIRMEE" }).toArray();
    let q = 0, m = 0; rs.forEach((x) => { q += x.poidsNet; m += x.indiceMaturite; });
    bCli = rs.reduce((s, x) => s + bytes(x), 0);
  };
  R.aggregation = { tempsMs: { serveur: await median(agg, 100), client: await median(cli, 50) } };
  R.aggregation.octetsTransferes = { serveur: bAgg, client: bCli };

  // ================= 9. Pesées imbriquées vs collection séparée =================
  const rIds = recEmb.map((r) => r._id);
  R.pesees = {
    tempsMs: {
      imbrique: await median(() => recs.findOne({ _id: pick(rIds) })),
      separe2requetes: await median(async () => { const id = pick(rIds); await db.collection("receptions_sep").findOne({ _id: id }); await db.collection("pesees_sep").find({ receptionId: id.toHexString() }).toArray(); }),
    },
    allersRetours: { imbrique: 1, separe2requetes: 2, separeLookup: 1 },
  };
  R.pesees.tempsMs.separeLookup = await median(() => db.collection("receptions_sep").aggregate([
    { $match: { _id: pick(rIds) } },
    { $lookup: { from: "pesees_sep", let: { rid: { $toString: "$_id" } }, pipeline: [{ $match: { $expr: { $eq: ["$receptionId", "$$rid"] } } }], as: "pesees" } },
  ]).toArray(), 50);

  // ================= 10. Héritage : unicité de l'email =================
  const emails = users.map((u) => u.email);
  R.heritage = {
    tempsMs: {
      uneCollection: await median(() => uCol.findOne({ email: pick(emails) })),
      sixCollections: await median(async () => { const e = pick(emails); for (const c of typeCols) await c.findOne({ email: e }); }),
    },
    allersRetours: { uneCollection: 1, sixCollections: typeCols.length },
    indexUniques: { uneCollection: 1, sixCollections: typeCols.length },
  };

  // ================= 11. Mise à jour : référence vs copie imbriquée =================
  const ve = db.collection("vergers_embed");
  const ue = await ve.updateMany({ "agriculteur._id": agris[3]._id }, { $set: { "agriculteur.telephone": "+216 99 999 999" } });
  const ur = await ve.updateMany({ "agriculteur.role._id": roles[0]._id }, { $set: { "agriculteur.role.description": "Producteur d'olives" } });
  R.miseAJour = {
    telephoneAgriculteur: { reference: 1, imbrication: ue.modifiedCount },
    renommerRole: { reference: 1, imbrication: ur.modifiedCount },
  };

  R.contexte = { mongo: (await db.command({ buildInfo: 1 })).version, runs: RUNS, volumes: { utilisateurs: users.length, vergers: N_VERGERS, demandes: N_DEMANDES, tournees: N_TOURNEES, receptions: N_RECEPTIONS, pesees: pesSep.length, notifications: N_NOTIFS } };
  fs.writeFileSync("results.json", JSON.stringify(R, null, 2));
  console.log(JSON.stringify(R, null, 2));
  await client.close();
})().catch((e) => { console.error(e); process.exit(1); });
