import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AffectationReponse,
  AffecterRequest,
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
