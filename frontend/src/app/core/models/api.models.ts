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
  quantiteTotale: number;
  chefEquipeId: string;
  demandeIds: string[];
}

export interface PlanifierTourneeRequest {
  chefEquipeId: string;
  datePrevue: string;
  demandeIds: string[];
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
  dateAffectation: string;
  quantite: number;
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
}

export interface PeseeReponse {
  id: string;
  poidsBrut: number;
  poidsNet: number;
  datePesee: string;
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
}

export interface ConfirmerReceptionRequest {
  pressoirId: string;
  tourneeId: string;
  poidsBrut: number;
  poidsNet: number;
  qualiteGlobale: QualiteOlives;
  tauxOlivesAbimees?: number | null;
  tauxImpuretes?: number | null;
  indiceMaturite?: number | null;
  observation?: string;
}

export interface AjouterPeseeRequest {
  poidsBrut: number;
  poidsNet: number;
}

export interface EnregistrerQualiteRequest {
  qualiteGlobale: QualiteOlives;
  tauxOlivesAbimees?: number | null;
  tauxImpuretes?: number | null;
}

export interface PerformancePressoir {
  pressoirId: string;
  nombreReceptions: number;
  quantiteTotale: number;
  qualiteMoyenne: number;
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
