import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  MeteoSourceReponse,
  CapteurMaturiteReponse,
  MesureMaturiteReponse,
  MesureMeteoReponse,
  ServiceMeteoReponse,
  StatutService,
  SystemePressoirReponse,
} from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class ExterneApiService {
  private readonly base = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  // Sources externes (ADMINISTRATEUR) -- le backend partageant la collection sources_externes, on filtre par type
  listerServicesMeteo(statut?: StatutService): Observable<ServiceMeteoReponse[]> {
    const params = statut ? new HttpParams().set('statut', statut) : undefined;
    return this.http
      .get<ServiceMeteoReponse[]>(`${this.base}/api/sources-externes/meteo`, { params })
      .pipe(map((list) => list.filter((s) => s.type === 'METEO')));
  }

  listerCapteurs(): Observable<CapteurMaturiteReponse[]> {
    return this.http
      .get<CapteurMaturiteReponse[]>(`${this.base}/api/sources-externes/capteurs`)
      .pipe(map((list) => list.filter((c) => c.type === 'CAPTEUR_MATURITE')));
  }

  listerSystemesPressoir(): Observable<SystemePressoirReponse[]> {
    return this.http
      .get<SystemePressoirReponse[]>(`${this.base}/api/sources-externes/systemes-pressoir`)
      .pipe(map((list) => list.filter((sp) => sp.type === 'SYSTEME_PRESSOIR')));
  }

  // Mesures Météo (ADMINISTRATEUR)
  /** RC07: every weather source with its latest reading. */
  meteoActuelle(): Observable<MeteoSourceReponse[]> {
    return this.http.get<MeteoSourceReponse[]>(`${this.base}/api/mesures/meteo`);
  }

  historiqueMeteo(sourceId: string): Observable<MesureMeteoReponse[]> {
    return this.http.get<MesureMeteoReponse[]>(`${this.base}/api/mesures/meteo/source/${sourceId}`);
  }

  derniereMeteo(sourceId: string): Observable<MesureMeteoReponse> {
    return this.http.get<MesureMeteoReponse>(`${this.base}/api/mesures/meteo/source/${sourceId}/derniere`);
  }

  // Mesures Maturité (RESPONSABLE_COLLECTE)
  historiqueMaturiteVerger(vergerId: string): Observable<MesureMaturiteReponse[]> {
    return this.http.get<MesureMaturiteReponse[]>(`${this.base}/api/mesures/maturite/verger/${vergerId}`);
  }

  derniereMaturiteVerger(vergerId: string): Observable<MesureMaturiteReponse> {
    return this.http.get<MesureMaturiteReponse>(`${this.base}/api/mesures/maturite/verger/${vergerId}/derniere`);
  }

  // Mesures Maturité par Capteur (ADMINISTRATEUR)
  historiqueMaturiteCapteur(capteurId: string): Observable<MesureMaturiteReponse[]> {
    return this.http.get<MesureMaturiteReponse[]>(`${this.base}/api/mesures/maturite/capteur/${capteurId}`);
  }
}
