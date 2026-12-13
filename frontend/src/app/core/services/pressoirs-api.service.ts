import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  ActualiserCapaciteRequest,
  AjouterPeseeRequest,
  ConfirmerReceptionRequest,
  CreerPressoirRequest,
  EnregistrerQualiteRequest,
  BilanPressoir,
  CapaciteJourReponse,
  CapacitePressoirReponse,
  LivraisonReponse,
  PressoirReponse,
  ReceptionReponse,
  StatutPressoir,
  StatutReception,
} from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class PressoirsApiService {
  private readonly base = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  // Pressoirs
  creerPressoir(req: CreerPressoirRequest): Observable<PressoirReponse> {
    return this.http.post<PressoirReponse>(`${this.base}/api/pressoirs`, req);
  }

  monPressoir(): Observable<PressoirReponse> {
    return this.http.get<PressoirReponse>(`${this.base}/api/pressoirs/moi`);
  }

  listerPressoirsParStatut(statut: StatutPressoir): Observable<PressoirReponse[]> {
    return this.http.get<PressoirReponse[]>(`${this.base}/api/pressoirs`, {
      params: new HttpParams().set('statut', statut),
    });
  }

  actualiserCapacite(id: string, req: ActualiserCapaciteRequest): Observable<PressoirReponse> {
    return this.http.put<PressoirReponse>(`${this.base}/api/pressoirs/${id}/capacite`, req);
  }

  // Réceptions
  confirmerReception(req: ConfirmerReceptionRequest): Observable<ReceptionReponse> {
    return this.http.post<ReceptionReponse>(`${this.base}/api/receptions`, req);
  }

  ajouterPesee(id: string, req: AjouterPeseeRequest): Observable<ReceptionReponse> {
    return this.http.post<ReceptionReponse>(`${this.base}/api/receptions/${id}/pesees`, req);
  }

  enregistrerQualite(id: string, req: EnregistrerQualiteRequest): Observable<ReceptionReponse> {
    return this.http.put<ReceptionReponse>(`${this.base}/api/receptions/${id}/qualite`, req);
  }

  refuserReception(id: string, motif?: string): Observable<ReceptionReponse> {
    return this.http.post<ReceptionReponse>(`${this.base}/api/receptions/${id}/refuser`, { motif: motif || null });
  }

  /** RP07: dates are optional (yyyy-MM-dd, both included). */
  monHistoriqueReceptions(debut?: string, fin?: string): Observable<ReceptionReponse[]> {
    let params = new HttpParams();
    if (debut) params = params.set('debut', debut);
    if (fin) params = params.set('fin', fin);
    return this.http.get<ReceptionReponse[]>(`${this.base}/api/receptions/moi/historique`, { params });
  }

  /** RP10: default period is the last 30 days. */
  mesPerformances(debut?: string, fin?: string): Observable<BilanPressoir> {
    let params = new HttpParams();
    if (debut) params = params.set('debut', debut);
    if (fin) params = params.set('fin', fin);
    return this.http.get<BilanPressoir>(`${this.base}/api/receptions/moi/performances`, { params });
  }

  /** RP02: tournées heading to my pressoir, not received yet. */
  mesLivraisons(): Observable<LivraisonReponse[]> {
    return this.http.get<LivraisonReponse[]>(`${this.base}/api/receptions/moi/livraisons`);
  }

  /** RP08: every pressoir and what it can still take on that day. */
  capacites(date?: string): Observable<CapacitePressoirReponse[]> {
    const params = date ? new HttpParams().set('date', date) : undefined;
    return this.http.get<CapacitePressoirReponse[]>(`${this.base}/api/pressoirs/capacites`, { params });
  }

  /** RP08: my pressoir's load day by day. */
  mesPrevisions(jours = 7): Observable<CapaciteJourReponse[]> {
    return this.http.get<CapaciteJourReponse[]>(`${this.base}/api/pressoirs/moi/previsions`, {
      params: new HttpParams().set('jours', jours),
    });
  }

  listerReceptionsParStatut(statut: StatutReception): Observable<ReceptionReponse[]> {
    return this.http.get<ReceptionReponse[]>(`${this.base}/api/receptions`, {
      params: new HttpParams().set('statut', statut),
    });
  }
}
