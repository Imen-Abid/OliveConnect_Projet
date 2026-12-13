import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, Subject, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  PrioriteVergerReponse,
  AlerteReponse,
  DeclarerRecolteRequest,
  DeclarerVergerRequest,
  DemandeRecolteReponse,
  ModifierDemandeRequest,
  ModifierVergerRequest,
  NotificationReponse,
  SignalerMaturiteRequest,
  SignalerProblemeRequest,
  StatutVerger,
  VergerReponse,
} from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class VergersApiService {
  private readonly base = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  // Vergers
  rechercherParProximite(longitude: number, latitude: number, rayonKm: number): Observable<VergerReponse[]> {
    const params = new HttpParams()
      .set('longitude', longitude)
      .set('latitude', latitude)
      .set('rayonKm', rayonKm);
    return this.http.get<VergerReponse[]>(`${this.base}/api/vergers/recherche`, { params });
  }

  mesVergers(): Observable<VergerReponse[]> {
    return this.http.get<VergerReponse[]>(`${this.base}/api/vergers/moi`);
  }

  declarerVerger(req: DeclarerVergerRequest): Observable<VergerReponse> {
    return this.http.post<VergerReponse>(`${this.base}/api/vergers`, req);
  }

  modifierVerger(id: string, req: ModifierVergerRequest): Observable<VergerReponse> {
    return this.http.put<VergerReponse>(`${this.base}/api/vergers/${id}`, req);
  }

  listerVergersParStatut(statut: StatutVerger): Observable<VergerReponse[]> {
    return this.http.get<VergerReponse[]>(`${this.base}/api/vergers`, {
      params: new HttpParams().set('statut', statut),
    });
  }

  // Demandes de récolte
  mesDemandes(): Observable<DemandeRecolteReponse[]> {
    return this.http.get<DemandeRecolteReponse[]>(`${this.base}/api/demandes-recolte/moi`);
  }

  declarerRecolte(req: DeclarerRecolteRequest): Observable<DemandeRecolteReponse> {
    return this.http.post<DemandeRecolteReponse>(`${this.base}/api/demandes-recolte`, req);
  }

  modifierDemande(id: string, req: ModifierDemandeRequest): Observable<DemandeRecolteReponse> {
    return this.http.put<DemandeRecolteReponse>(`${this.base}/api/demandes-recolte/${id}`, req);
  }

  annulerDemande(id: string): Observable<DemandeRecolteReponse> {
    return this.http.post<DemandeRecolteReponse>(`${this.base}/api/demandes-recolte/${id}/annuler`, {});
  }

  listerDemandesEnAttente(): Observable<DemandeRecolteReponse[]> {
    return this.http.get<DemandeRecolteReponse[]>(`${this.base}/api/demandes-recolte/en-attente`);
  }

  /** RC10: validated demandes not yet in a tournée, in priority order. */
  listerDemandesAPlanifier(): Observable<DemandeRecolteReponse[]> {
    return this.http.get<DemandeRecolteReponse[]>(`${this.base}/api/demandes-recolte/a-planifier`);
  }

  /** RC08: vergers ranked by urgency, maturity and wished dates, with the reasons. */
  prioritesVergers(): Observable<PrioriteVergerReponse[]> {
    return this.http.get<PrioriteVergerReponse[]>(`${this.base}/api/vergers/priorites`);
  }

  validerDemande(id: string): Observable<DemandeRecolteReponse> {
    return this.http.post<DemandeRecolteReponse>(`${this.base}/api/demandes-recolte/${id}/valider`, {});
  }

  refuserDemande(id: string): Observable<DemandeRecolteReponse> {
    return this.http.post<DemandeRecolteReponse>(`${this.base}/api/demandes-recolte/${id}/refuser`, {});
  }

  // Alertes
  signalerMaturite(req: SignalerMaturiteRequest): Observable<AlerteReponse> {
    return this.http.post<AlerteReponse>(`${this.base}/api/alertes/maturite`, req);
  }

  signalerProbleme(req: SignalerProblemeRequest): Observable<AlerteReponse> {
    return this.http.post<AlerteReponse>(`${this.base}/api/alertes/probleme`, req);
  }

  listerAlertesNouvelles(): Observable<AlerteReponse[]> {
    return this.http.get<AlerteReponse[]>(`${this.base}/api/alertes/nouvelles`);
  }

  listerAlertesPourVerger(vergerId: string): Observable<AlerteReponse[]> {
    return this.http.get<AlerteReponse[]>(`${this.base}/api/alertes/verger/${vergerId}`);
  }

  prendreEnChargeAlerte(id: string): Observable<AlerteReponse> {
    return this.http.post<AlerteReponse>(`${this.base}/api/alertes/${id}/prendre-en-charge`, {});
  }

  cloturerAlerte(id: string): Observable<AlerteReponse> {
    return this.http.post<AlerteReponse>(`${this.base}/api/alertes/${id}/cloturer`, {});
  }

  // Notifications
  mesNotifications(): Observable<NotificationReponse[]> {
    return this.http.get<NotificationReponse[]>(`${this.base}/api/notifications/moi`);
  }

  mesNotificationsNonLues(): Observable<NotificationReponse[]> {
    return this.http.get<NotificationReponse[]>(`${this.base}/api/notifications/moi/non-lues`);
  }

  compterNonLues(): Observable<{ nonLues: number }> {
    return this.http.get<{ nonLues: number }>(`${this.base}/api/notifications/moi/non-lues/compte`);
  }

  /** Emits when the user reads a notification, so the menu badge refreshes at once. */
  readonly notificationsLues$ = new Subject<void>();

  marquerNotificationLue(id: string): Observable<NotificationReponse> {
    return this.http
      .put<NotificationReponse>(`${this.base}/api/notifications/${id}/lue`, {})
      .pipe(tap(() => this.notificationsLues$.next()));
  }
}
