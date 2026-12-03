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
  PerformancePressoir,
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

  refuserReception(id: string): Observable<ReceptionReponse> {
    return this.http.post<ReceptionReponse>(`${this.base}/api/receptions/${id}/refuser`, {});
  }

  monHistoriqueReceptions(): Observable<ReceptionReponse[]> {
    return this.http.get<ReceptionReponse[]>(`${this.base}/api/receptions/moi/historique`);
  }

  mesPerformances(): Observable<PerformancePressoir> {
    return this.http.get<PerformancePressoir>(`${this.base}/api/receptions/moi/performances`);
  }

  listerReceptionsParStatut(statut: StatutReception): Observable<ReceptionReponse[]> {
    return this.http.get<ReceptionReponse[]>(`${this.base}/api/receptions`, {
      params: new HttpParams().set('statut', statut),
    });
  }
}
