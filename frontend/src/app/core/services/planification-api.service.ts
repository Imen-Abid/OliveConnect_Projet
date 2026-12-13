import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AffectationReponse,
  AffecterRequest,
  CalendrierTourneeReponse,
  ChangementDisponibiliteReponse,
  DisponibiliteRessourceReponse,
  ModifierRessourceRequest,
  UtilisationRessourceReponse,
  ChefEquipeReponse,
  DemandeRecolteReponse,
  ModifierTourneeRequest,
  PerformancesReponse,
  SuiviTourneeReponse,
  CreerBenneRequest,
  CreerEquipementRequest,
  CreerOuvrierRequest,
  CreerTracteurRequest,
  IncidentReponse,
  PlanifierTourneeRequest,
  RessourceReponse,
  SignalerIncidentRequest,
  StatutTournee,
  TourneeReponse,
  TypeRessource,
} from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class PlanificationApiService {
  private readonly base = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  // Tournées
  planifierTournee(req: PlanifierTourneeRequest): Observable<TourneeReponse> {
    return this.http.post<TourneeReponse>(`${this.base}/api/tournees`, req);
  }

  mesTournees(): Observable<TourneeReponse[]> {
    return this.http.get<TourneeReponse[]>(`${this.base}/api/tournees/moi`);
  }

  listerTourneesParStatut(statut: StatutTournee): Observable<TourneeReponse[]> {
    return this.http.get<TourneeReponse[]>(`${this.base}/api/tournees`, {
      params: new HttpParams().set('statut', statut),
    });
  }

  /** RC09/RC15: re-plan a PLANIFIEE tournée. */
  modifierTournee(id: string, req: ModifierTourneeRequest): Observable<TourneeReponse> {
    return this.http.put<TourneeReponse>(`${this.base}/api/tournees/${id}`, req);
  }

  /** RC15: cancel a PLANIFIEE tournée (its demandes go back to "à planifier"). */
  annulerTournee(id: string, motif: string): Observable<TourneeReponse> {
    return this.http.post<TourneeReponse>(`${this.base}/api/tournees/${id}/annuler`, { motif });
  }

  /** RC12: ask the responsables logistique for resources. */
  demanderRessources(id: string, message: string): Observable<{ responsablesNotifies: number }> {
    return this.http.post<{ responsablesNotifies: number }>(`${this.base}/api/tournees/${id}/demander-ressources`, { message });
  }

  /** RC13: the demandes of a tournée, with names. */
  demandesDeLaTournee(id: string): Observable<DemandeRecolteReponse[]> {
    return this.http.get<DemandeRecolteReponse[]>(`${this.base}/api/tournees/${id}/demandes`);
  }

  /** RC10: chefs d'équipe a tournée can be given to. */
  listerChefsEquipe(): Observable<ChefEquipeReponse[]> {
    return this.http.get<ChefEquipeReponse[]>(`${this.base}/api/tournees/chefs-equipe`);
  }

  /** CE03/CE04/CE06 + RC13: vergers with their characteristics and progress, resources, journal. */
  suiviTournee(id: string): Observable<SuiviTourneeReponse> {
    return this.http.get<SuiviTourneeReponse>(`${this.base}/api/tournees/${id}/suivi`);
  }

  /** CE08: the team starts on this verger. */
  commencerCollecte(id: string, demandeId: string): Observable<SuiviTourneeReponse> {
    return this.http.post<SuiviTourneeReponse>(`${this.base}/api/tournees/${id}/collectes/${demandeId}/commencer`, {});
  }

  /** CE07/CE08: this verger is done (call again to correct the quantity). */
  terminerCollecte(id: string, demandeId: string, quantiteRecoltee: number, commentaire?: string): Observable<SuiviTourneeReponse> {
    return this.http.post<SuiviTourneeReponse>(`${this.base}/api/tournees/${id}/collectes/${demandeId}/terminer`, {
      quantiteRecoltee,
      commentaire: commentaire || null,
    });
  }

  /** CE06: this verger cannot be collected; its demande goes back to the responsable collecte. */
  collecteNonRealisee(id: string, demandeId: string, motif: string): Observable<SuiviTourneeReponse> {
    return this.http.post<SuiviTourneeReponse>(`${this.base}/api/tournees/${id}/collectes/${demandeId}/non-realisee`, { message: motif });
  }

  /** CE06: a progress message for the responsables collecte. */
  envoyerPointAvancement(id: string, message: string): Observable<{ responsablesNotifies: number }> {
    return this.http.post<{ responsablesNotifies: number }>(`${this.base}/api/tournees/${id}/avancement`, { message });
  }

  /** RC14. */
  performances(): Observable<PerformancesReponse> {
    return this.http.get<PerformancesReponse>(`${this.base}/api/tournees/performances`);
  }

  consulterTournee(id: string): Observable<TourneeReponse> {
    return this.http.get<TourneeReponse>(`${this.base}/api/tournees/${id}`);
  }

  demarrerTournee(id: string): Observable<TourneeReponse> {
    return this.http.post<TourneeReponse>(`${this.base}/api/tournees/${id}/demarrer`, {});
  }

  enregistrerQuantite(id: string, quantiteReelle: number): Observable<TourneeReponse> {
    return this.http.put<TourneeReponse>(`${this.base}/api/tournees/${id}/quantite`, { quantiteReelle });
  }

  cloturerTournee(id: string): Observable<TourneeReponse> {
    return this.http.post<TourneeReponse>(`${this.base}/api/tournees/${id}/cloturer`, {});
  }

  // Ressources
  creerOuvrier(req: CreerOuvrierRequest): Observable<RessourceReponse> {
    return this.http.post<RessourceReponse>(`${this.base}/api/ressources/ouvriers`, req);
  }

  creerTracteur(req: CreerTracteurRequest): Observable<RessourceReponse> {
    return this.http.post<RessourceReponse>(`${this.base}/api/ressources/tracteurs`, req);
  }

  creerBenne(req: CreerBenneRequest): Observable<RessourceReponse> {
    return this.http.post<RessourceReponse>(`${this.base}/api/ressources/bennes`, req);
  }

  creerEquipement(req: CreerEquipementRequest): Observable<RessourceReponse> {
    return this.http.post<RessourceReponse>(`${this.base}/api/ressources/equipements`, req);
  }

  listerRessourcesDisponibles(): Observable<RessourceReponse[]> {
    return this.http.get<RessourceReponse[]>(`${this.base}/api/ressources/disponibles`);
  }

  listerRessourcesParType(type: TypeRessource): Observable<RessourceReponse[]> {
    return this.http.get<RessourceReponse[]>(`${this.base}/api/ressources`, {
      params: new HttpParams().set('type', type),
    });
  }

  trouverBennesSuffisantes(quantiteMinimale: number): Observable<RessourceReponse[]> {
    return this.http.get<RessourceReponse[]>(`${this.base}/api/ressources/bennes/suffisantes`, {
      params: new HttpParams().set('quantiteMinimale', quantiteMinimale),
    });
  }

  listerOuvriersDisponibles(): Observable<RessourceReponse[]> {
    return this.http.get<RessourceReponse[]>(`${this.base}/api/ressources/ouvriers/disponibles`);
  }

  mettreAJourDisponibiliteOuvrier(id: string, disponible: boolean): Observable<RessourceReponse> {
    return this.http.put<RessourceReponse>(`${this.base}/api/ressources/ouvriers/${id}/disponibilite`, {
      disponible,
    });
  }

  /** RL07: every resource on a given day (yyyy-MM-dd), free or why not. */
  disponibiliteAu(date: string): Observable<DisponibiliteRessourceReponse[]> {
    return this.http.get<DisponibiliteRessourceReponse[]>(`${this.base}/api/ressources/disponibilite`, { params: { date } });
  }

  /** RL02-RL05. */
  modifierRessource(id: string, req: ModifierRessourceRequest): Observable<RessourceReponse> {
    return this.http.put<RessourceReponse>(`${this.base}/api/ressources/${id}`, req);
  }

  /** RL11: out of service (with a reason) or back, for any resource. */
  changerDisponibilite(id: string, disponible: boolean, motif?: string): Observable<ChangementDisponibiliteReponse> {
    return this.http.put<ChangementDisponibiliteReponse>(`${this.base}/api/ressources/${id}/disponibilite`, {
      disponible,
      motif: motif || null,
    });
  }

  /** RL03 "suivre": the resource's affectations, most recent first. */
  historiqueRessource(id: string): Observable<UtilisationRessourceReponse[]> {
    return this.http.get<UtilisationRessourceReponse[]>(`${this.base}/api/ressources/${id}/historique`);
  }

  /** RL06: tournées from debut to fin (yyyy-MM-dd, both included, 62 days at most). */
  calendrier(debut: string, fin: string): Observable<CalendrierTourneeReponse[]> {
    return this.http.get<CalendrierTourneeReponse[]>(`${this.base}/api/tournees/calendrier`, { params: { debut, fin } });
  }

  /** RL08-RL10: several resources for one tournée, all or nothing. */
  affecterPlusieurs(tourneeId: string, ressourceIds: string[]): Observable<AffectationReponse[]> {
    return this.http.post<AffectationReponse[]>(`${this.base}/api/affectations/lot`, { tourneeId, ressourceIds });
  }

  // Affectations
  affecter(req: AffecterRequest): Observable<AffectationReponse> {
    return this.http.post<AffectationReponse>(`${this.base}/api/affectations`, req);
  }

  libererAffectation(id: string): Observable<AffectationReponse> {
    return this.http.post<AffectationReponse>(`${this.base}/api/affectations/${id}/liberer`, {});
  }

  listerAffectationsPourTournee(tourneeId: string): Observable<AffectationReponse[]> {
    return this.http.get<AffectationReponse[]>(`${this.base}/api/affectations/tournee/${tourneeId}`);
  }

  listerAffectationsPourRessource(ressourceId: string): Observable<AffectationReponse[]> {
    return this.http.get<AffectationReponse[]>(`${this.base}/api/affectations/ressource/${ressourceId}`);
  }

  // Incidents
  signalerIncident(req: SignalerIncidentRequest): Observable<IncidentReponse> {
    return this.http.post<IncidentReponse>(`${this.base}/api/incidents`, req);
  }

  resoudreIncident(id: string): Observable<IncidentReponse> {
    return this.http.post<IncidentReponse>(`${this.base}/api/incidents/${id}/resoudre`, {});
  }

  listerIncidentsPourTournee(tourneeId: string): Observable<IncidentReponse[]> {
    return this.http.get<IncidentReponse[]>(`${this.base}/api/incidents/tournee/${tourneeId}`);
  }

  listerIncidentsOuverts(): Observable<IncidentReponse[]> {
    return this.http.get<IncidentReponse[]>(`${this.base}/api/incidents/ouverts`);
  }
}
