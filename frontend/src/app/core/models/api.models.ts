// ═══════════════════════════════════════════════════════════════════
// ÉNUMÉRATIONS (exactement alignées avec com.oliveconnect.entity.enums)
// ═══════════════════════════════════════════════════════════════════

export type RoleName =
  | 'VISITEUR'
  | 'AGRICULTEUR'
  | 'RESPONSABLE_COLLECTE'
  | 'CHEF_EQUIPE'
  | 'RESPONSABLE_LOGISTIQUE'
  | 'RESPONSABLE_PRESSOIR'
  | 'ADMINISTRATEUR';

export type StatutVerger = 'DISPONIBLE' | 'EN_ATTENTE' | 'EN_COURS_RECOLTE' | 'RECOLTE_TERMINEE';
export type TypeRecolte = 'PLANIFIEE' | 'URGENTE';
export type StatutDemande = 'EN_ATTENTE' | 'VALIDEE' | 'REFUSEE' | 'ANNULEE';
export type TypeAlerte = 'MATURITE' | 'PLUIE' | 'RAVAGEUR' | 'INCIDENT';
export type StatutAlerte = 'NOUVELLE' | 'EN_COURS' | 'TRAITEE';
export type StatutDemandeInscription = 'EMAIL_NON_VERIFIE' | 'EN_ATTENTE' | 'ACCEPTEE' | 'REFUSEE';
export type StatutTournee = 'PLANIFIEE' | 'EN_COURS' | 'TERMINEE' | 'ANNULEE';
export type TypeRessource = 'OUVRIER' | 'MATERIEL';
export type StatutRessource = 'DISPONIBLE' | 'RESERVEE' | 'EN_MAINTENANCE';
export type TypeMateriel = 'TRACTEUR' | 'BENNE' | 'EQUIPEMENT';
export type StatutMateriel = 'DISPONIBLE' | 'AFFECTE' | 'EN_MAINTENANCE';
export type StatutAffectation = 'PLANIFIEE' | 'EN_COURS' | 'TERMINEE' | 'ANNULEE';
export type StatutIncident = 'OUVERT' | 'EN_COURS' | 'RESOLU';
export type StatutPressoir = 'DISPONIBLE' | 'OCCUPE' | 'INDISPONIBLE';
export type StatutReception = 'EN_ATTENTE' | 'CONFIRMEE' | 'REFUSEE' | 'TERMINEE';
export type QualiteOlives = 'BONNE' | 'MOYENNE' | 'INSUFFISANTE';
export type StatutService = 'ACTIF' | 'INACTIF' | 'ERREUR';

// ═══════════════════════════════════════════════════════════════════
// AUTHENTIFICATION & UTILISATEURS
// ═══════════════════════════════════════════════════════════════════

export interface ConnexionDemande {
  email: string;
  motDePasse: string;
}

export interface ConnexionReponse {
  token: string;
  utilisateurId: string;
  nom: string;
  prenom: string;
  role: RoleName;
}

export interface CompteReponse {
  id: string;
  nom: string;
  prenom: string;
  email: string;
  telephone: string;
  actif: boolean;
  role: string;
  dateCreation: string;
  numeroAdherent?: string | null;
  matricule?: string | null;
  /** true tant que le titulaire n'a pas ouvert son lien d'invitation pour choisir son mot de passe. */
  invitationEnAttente: boolean;
}

/** Une page de GET /api/utilisateurs (liste admin des comptes). */
export interface PageComptesReponse {
  contenu: CompteReponse[];
  page: number;
  taille: number;
  total: number;
  totalPages: number;
}

export interface ModifierProfilRequest {
  nom: string;
  prenom: string;
  telephone: string;
}

export interface InscriptionDemandeRequest {
  nom: string;
  prenom: string;
  email: string;
  telephone: string;
  motDePasse: string;
  adresse: string;
  commentaire?: string;
}

export interface InscriptionReponse {
  id: string;
  nom: string;
  prenom: string;
  email: string;
  telephone: string;
  adresse: string;
  commentaire?: string | null;
  statut: StatutDemandeInscription;
  dateDemande: string;
  administrateurId?: string | null;
}

/** Pas de mot de passe : le compte est créé inactif et le titulaire le choisit via le lien d'invitation reçu par email. */
export interface CreationCompteRequest {
  nom: string;
  prenom: string;
  email: string;
  telephone: string;
}

export interface VerificationEmailRequest {
  email: string;
  code: string;
}

export interface ActivationCompteRequest {
  token: string;
  motDePasse: string;
}

export interface CreationAgriculteurRequest extends CreationCompteRequest {
  numeroAdherent?: string;
  adresse?: string;
}

export interface CreationChefEquipeRequest extends CreationCompteRequest {
  matricule: string;
}

// ═══════════════════════════════════════════════════════════════════
// VERGERS, DEMANDES DE RÉCOLTE, ALERTES, NOTIFICATIONS
// ═══════════════════════════════════════════════════════════════════

export interface VergerReponse {
  id: string;
  nom: string;
  longitude: number | null;
  latitude: number | null;
  superficie: number;
  rendementEstime: number;
  statutVerger: StatutVerger;
  agriculteurId: string;
}

export interface DeclarerVergerRequest {
  nom: string;
  longitude: number;
  latitude: number;
  superficie: number;
  rendementEstime: number;
}

export interface ModifierVergerRequest {
  nom: string;
  superficie: number;
  rendementEstime: number;
}

export interface DemandeRecolteReponse {
  id: string;
  dateDemande: string;
  dateSouhaitee: string;
  quantiteEstimee: number;
  typeRecolte: TypeRecolte;
  statutRecolte: StatutDemande;
  commentaire?: string | null;
  vergerId: string;
  agriculteurId: string;
  responsableCollecteId?: string | null;
  tourneeId?: string | null;
  /** Only filled by the "en attente" list (ResponsableCollecte view). */
  vergerNom?: string | null;
  /** "Prénom Nom" of the verger's agriculteur; same as vergerNom. */
  agriculteurNom?: string | null;
  /** Latest maturity of the verger (0-100), on the RC's lists; null when no sensor reading. */
  indiceMaturite?: number | null;
}

export interface DeclarerRecolteRequest {
  vergerId: string;
  dateSouhaitee: string;
  quantiteEstimee: number;
  typeRecolte: TypeRecolte;
  commentaire?: string;
}

export interface ModifierDemandeRequest {
  dateSouhaitee: string;
  quantiteEstimee: number;
  commentaire?: string;
}

export interface AlerteReponse {
  id: string;
  typeAlerte: TypeAlerte;
  description?: string | null;
  dateSignalement: string;
  statutAlerte: StatutAlerte;
  vergerId: string;
  longitude?: number | null;
  latitude?: number | null;
  responsableCollecteId?: string | null;
}

export interface SignalerMaturiteRequest {
  vergerId: string;
  description?: string;
  longitude?: number | null;
  latitude?: number | null;
}

export interface SignalerProblemeRequest {
  vergerId: string;
  type: TypeAlerte;
  description?: string;
  longitude?: number | null;
  latitude?: number | null;
}

export interface NotificationReponse {
  id: string;
  titre: string;
  message: string;
  dateEnvoi: string;
  lu: boolean;
  alerteId?: string | null;
}

// ═══════════════════════════════════════════════════════════════════
// PLANIFICATION : TOURNÉES, RESSOURCES, AFFECTATIONS, INCIDENTS
// ═══════════════════════════════════════════════════════════════════

export interface TourneeReponse {
  id: string;
  datePrevue: string;
  statutTournee: StatutTournee;
  /** Planned quantity until the chef d'équipe records the collected one. */
  quantiteTotale: number;
  chefEquipeId: string;
  demandeIds: string[];
  /** Planned quantity, kept after quantiteTotale becomes the collected one (null on old tournées). */
  quantiteEstimee?: number | null;
  dateDemarrage?: string | null;
  dateCloture?: string | null;
  /** Only on the ResponsableCollecte's lists. */
  chefEquipeNom?: string | null;
  /** RP02: destination pressoir (null on tournées planned before it existed). */
  pressoirId?: string | null;
}

/** CE06/CE08: where the chef d'équipe is on one verger of a tournée. */
export type StatutCollecte = 'A_FAIRE' | 'EN_COURS' | 'TERMINEE' | 'NON_REALISEE';

export interface CollecteSuivi {
  demandeId: string;
  statut: StatutCollecte;
  quantiteRecoltee?: number | null;
  dateDebut?: string | null;
  dateFin?: string | null;
  /** Remark when finished, or why it was not done. */
  commentaire?: string | null;
  typeRecolte?: TypeRecolte | null;
  dateSouhaitee?: string | null;
  quantiteEstimee?: number | null;
  commentaireDemande?: string | null;
  vergerId?: string | null;
  vergerNom?: string | null;
  statutVerger?: StatutVerger | null;
  superficie?: number | null;
  rendementEstime?: number | null;
  longitude?: number | null;
  latitude?: number | null;
  agriculteurNom?: string | null;
  agriculteurTelephone?: string | null;
  agriculteurAdresse?: string | null;
  indiceMaturite?: number | null;
  dateMesureMaturite?: string | null;
}

export interface RessourceAffecteeSuivi {
  affectationId: string;
  ressourceId: string;
  /** e.g. "Benne BN-001 (3000 kg)". */
  libelle: string;
  type?: 'OUVRIER' | 'BENNE' | 'TRACTEUR' | 'EQUIPEMENT' | null;
  dateAffectation: string;
  quantite: number;
  statutAffectation: StatutAffectation;
}

export interface PointAvancementSuivi {
  date: string;
  message: string;
  /** false: written by the chef d'équipe (and sent to the responsables collecte). */
  automatique: boolean;
}

/** CE03/CE04/CE06 for the chef d'équipe, RC13 for the responsable collecte. */
export interface SuiviTourneeReponse {
  tourneeId: string;
  datePrevue: string;
  statutTournee: StatutTournee;
  quantiteEstimee?: number | null;
  /** Collected so far once a verger is finished; the planned quantity before. */
  quantiteTotale?: number | null;
  dateDemarrage?: string | null;
  dateCloture?: string | null;
  collectesTerminees: number;
  collectesNonRealisees: number;
  collectesTotal: number;
  collectes: CollecteSuivi[];
  ressources: RessourceAffecteeSuivi[];
  journal: PointAvancementSuivi[];
}

export interface ModifierTourneeRequest {
  chefEquipeId: string;
  datePrevue: string;
  demandeIds: string[];
  pressoirId?: string | null;
}

export interface ChefEquipeReponse {
  id: string;
  nom: string;
  prenom: string;
  matricule?: string | null;
}

export interface PerformanceTourneeLigne {
  tourneeId: string;
  datePrevue: string;
  chefEquipeId: string;
  chefEquipeNom?: string | null;
  demandes: number;
  quantiteEstimee?: number | null;
  quantiteCollectee?: number | null;
  /** Percentages are 0-100; null when the data behind them doesn't exist. */
  rendement?: number | null;
  dateDemarrage?: string | null;
  dateCloture?: string | null;
  retardDemarrageJours?: number | null;
  dureeHeures?: number | null;
  delaiAttenteJours?: number | null;
  capaciteBennes?: number | null;
  tauxRemplissage?: number | null;
  incidents: number;
}

export interface PerformancesReponse {
  tourneesTerminees: number;
  tourneesEnCours: number;
  tourneesPlanifiees: number;
  tourneesAnnulees: number;
  quantiteCollectee: number;
  rendementMoyen?: number | null;
  retardDemarrageMoyenJours?: number | null;
  dureeMoyenneHeures?: number | null;
  delaiAttenteMoyenJours?: number | null;
  tauxRemplissageMoyen?: number | null;
  incidents: number;
  tournees: PerformanceTourneeLigne[];
}

export interface PrioriteVergerReponse {
  vergerId: string;
  vergerNom: string;
  statutVerger: StatutVerger;
  agriculteurId: string;
  agriculteurNom?: string | null;
  rendementEstime?: number | null;
  indiceMaturite?: number | null;
  dateMesure?: string | null;
  demandesEnAttente: number;
  demandesAPlanifier: number;
  demandesUrgentes: number;
  quantiteOuverte: number;
  prochaineDateSouhaitee?: string | null;
  score: number;
  motifs: string[];
}

export interface MeteoSourceReponse {
  sourceId: string;
  sourceNom: string;
  statut?: StatutService | null;
  derniere?: MesureMeteoReponse | null;
}

export interface PlanifierTourneeRequest {
  chefEquipeId: string;
  datePrevue: string;
  demandeIds: string[];
  pressoirId?: string | null;
}

export interface EnregistrerQuantiteRequest {
  quantiteReelle: number;
}

export interface RessourceReponse {
  id: string;
  reference: string;
  typeRessource: TypeRessource;
  statutRessource: StatutRessource;
  nom?: string | null;
  prenom?: string | null;
  role?: string | null;
  disponibilite?: boolean | null;
  typeMateriel?: TypeMateriel | null;
  statutMateriel?: StatutMateriel | null;
  immatriculation?: string | null;
  capacite?: number | null;
  type?: string | null;
  description?: string | null;
  /** RL11: why it is out of service (EN_MAINTENANCE matériel, or ouvrier with disponibilite = false). */
  motifIndisponibilite?: string | null;
}

/** RL02-RL05: only the fields to change; those not matching the resource's type are ignored. */
export interface ModifierRessourceRequest {
  reference?: string;
  description?: string;
  nom?: string;
  prenom?: string;
  role?: string;
  immatriculation?: string;
  capacite?: number;
  type?: string;
}

/** RL07: a resource on a given day. */
export interface DisponibiliteRessourceReponse {
  ressource: RessourceReponse;
  date: string;
  libre: boolean;
  /** Why it is not free: out of service, or the tournée it works on. */
  motif?: string | null;
  tourneeId?: string | null;
  statutTournee?: StatutTournee | null;
}

/** RL03 "suivre" and RL11. */
export interface UtilisationRessourceReponse {
  affectationId: string;
  date: string;
  statutAffectation: StatutAffectation;
  tourneeId: string;
  datePrevue?: string | null;
  statutTournee?: StatutTournee | null;
}

export interface ChangementDisponibiliteReponse {
  ressource: RessourceReponse;
  tourneesImpactees: UtilisationRessourceReponse[];
}

/** RL06: one tournée of the calendar with what equipping it needs. */
export interface CalendrierTourneeReponse {
  id: string;
  datePrevue: string;
  statutTournee: StatutTournee;
  chefEquipeId: string;
  chefEquipeNom?: string | null;
  quantitePrevue?: number | null;
  vergers: string[];
  ressources: RessourceAffecteeSuivi[];
  ouvriers: number;
  tracteurs: number;
  bennes: number;
  equipements: number;
  capaciteBennes: number;
}

export interface CreerOuvrierRequest {
  reference: string;
  nom: string;
  prenom: string;
  role: string;
}

export interface CreerTracteurRequest {
  reference: string;
  immatriculation: string;
}

export interface CreerBenneRequest {
  reference: string;
  capacite: number;
}

export interface CreerEquipementRequest {
  reference: string;
  type: string;
}

export interface AffectationReponse {
  idAffectation: string;
  dateAffectation: string;
  statutAffectation: StatutAffectation;
  quantite: number;
  tourneeId: string;
  ressourceId: string;
}

export interface AffecterRequest {
  tourneeId: string;
  ressourceId: string;
  /** Ignored by the server: an affectation takes its tournée's date. */
  dateAffectation?: string;
  quantite?: number;
}

export interface IncidentReponse {
  id: string;
  description: string;
  dateIncident: string;
  gravite: string;
  statutIncident: StatutIncident;
  tourneeId: string;
  chefEquipeId: string;
}

export interface SignalerIncidentRequest {
  tourneeId: string;
  description: string;
  gravite: string;
}

// ═══════════════════════════════════════════════════════════════════
// PRESSOIRS & RÉCEPTIONS
// ═══════════════════════════════════════════════════════════════════

export interface PressoirReponse {
  id: string;
  nom: string;
  location: string;
  adresse: string;
  capaciteTotale: number;
  statutPressoir: StatutPressoir;
  responsableId: string;
  commentaireCapacite?: string | null;
  dateMiseAJourCapacite?: string | null;
}

/** RP08: a pressoir's load on one day (kg). capacite is the daily capacity. */
export interface CapaciteJourReponse {
  date: string;
  capacite: number;
  chargeRecue: number;
  chargeAttendue: number;
  disponible: number;
  livraisonsAttendues: number;
  ferme: boolean;
  tauxOccupation: number;
}

export interface CapacitePressoirReponse {
  pressoir: PressoirReponse;
  jour: CapaciteJourReponse;
}

export interface CollecteLivraison {
  demandeId: string;
  vergerId?: string | null;
  vergerNom: string;
  agriculteurNom?: string | null;
  quantiteEstimee?: number | null;
  quantiteRecoltee?: number | null;
  statut: StatutCollecte;
  poidsNet?: number | null;
}

/** RP02: a tournée heading to the pressoir, not received yet. */
export interface LivraisonReponse {
  tourneeId: string;
  datePrevue: string;
  statutTournee: StatutTournee;
  chefEquipeNom?: string | null;
  quantiteEstimee?: number | null;
  quantiteAnnoncee: number;
  receptionnable: boolean;
  sansPressoir: boolean;
  collectes: CollecteLivraison[];
}

export interface JourActivite {
  date: string;
  quantiteNette: number;
  receptions: number;
}

/** RP10 over a period. Rates in %. */
export interface BilanPressoir {
  debut: string;
  fin: string;
  jours: number;
  nombreReceptions: number;
  nombreRefusees: number;
  tauxRefus: number;
  quantiteNette: number;
  poidsBrut: number;
  tauxTare: number;
  quantiteAnnoncee?: number | null;
  ecartAnnonce?: number | null;
  maturiteMoyenne?: number | null;
  tauxAbimeesMoyen?: number | null;
  tauxImpuretesMoyen?: number | null;
  kgParQualite: Record<QualiteOlives, number>;
  receptionsParQualite: Record<QualiteOlives, number>;
  capaciteSurPeriode: number;
  tauxOccupation: number;
  parJour: JourActivite[];
}

export interface CreerPressoirRequest {
  nom: string;
  location: string;
  adresse: string;
  capaciteTotale: number;
  responsableId: string;
}

export interface ActualiserCapaciteRequest {
  nouvelleCapaciteTotale: number;
  nouveauStatut: StatutPressoir;
  commentaire?: string | null;
}

export interface PeseeReponse {
  id: string;
  poidsBrut: number;
  poidsNet: number;
  datePesee: string;
  demandeId?: string | null;
}

export interface ReceptionReponse {
  id: string;
  dateReception: string;
  statutReception: StatutReception;
  quantiteRecue: number;
  poidsBrut: number;
  poidsNet: number;
  indiceMaturite?: number | null;
  tauxOlivesAbimees?: number | null;
  tauxImpuretes?: number | null;
  observation?: string | null;
  qualiteGlobale: QualiteOlives;
  pressoirId: string;
  tourneeId: string;
  responsablePressoirId: string;
  pesees: PeseeReponse[];
  motifRefus?: string | null;
  quantiteAnnoncee?: number | null;
  /** Only on the pressoir's history (RP07). */
  datePrevue?: string | null;
  chefEquipeNom?: string | null;
  collectes?: CollecteLivraison[] | null;
}

export interface PeseeVergerRequest {
  demandeId?: string | null;
  poidsBrut: number;
  poidsNet: number;
}

export interface ConfirmerReceptionRequest {
  pressoirId: string;
  tourneeId: string;
  poidsBrut?: number | null;
  poidsNet?: number | null;
  pesees?: PeseeVergerRequest[];
  qualiteGlobale: QualiteOlives;
  tauxOlivesAbimees?: number | null;
  tauxImpuretes?: number | null;
  indiceMaturite?: number | null;
  observation?: string;
}

export interface AjouterPeseeRequest {
  poidsBrut: number;
  poidsNet: number;
  demandeId?: string | null;
}

export interface EnregistrerQualiteRequest {
  qualiteGlobale: QualiteOlives;
  tauxOlivesAbimees?: number | null;
  tauxImpuretes?: number | null;
}

// ═══════════════════════════════════════════════════════════════════
// SOURCES EXTERNES & MESURES
// ═══════════════════════════════════════════════════════════════════

export interface ServiceMeteoReponse {
  id: string;
  nom: string;
  type: string;
  format: string;
  urlAPI: string;
  statut: StatutService;
}

export interface CapteurMaturiteReponse {
  id: string;
  nom: string;
  type: string;
  format: string;
  localisation: string;
}

export interface SystemePressoirReponse {
  id: string;
  nom: string;
  type: string;
  format: string;
  adresse: string;
}

export interface MesureMeteoReponse {
  id: string;
  temperature: number;
  humidite: number;
  precipitation: number;
  dateMesure: string;
  sourceId: string;
}

export interface MesureMaturiteReponse {
  id: string;
  indiceMaturite: number;
  dateMesure: string;
  capteurId: string;
  vergerId: string;
}
