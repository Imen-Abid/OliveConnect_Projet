import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  CompteReponse,
  CreationAgriculteurRequest,
  CreationChefEquipeRequest,
  CreationCompteRequest,
  InscriptionDemandeRequest,
  InscriptionReponse,
  ModifierProfilRequest,
} from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class UtilisateursApiService {
  private readonly base = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  // Inscriptions (Public + Admin)
  soumettreInscription(req: InscriptionDemandeRequest): Observable<InscriptionReponse> {
    return this.http.post<InscriptionReponse>(`${this.base}/api/inscriptions`, req);
  }

  listerInscriptionsEnAttente(): Observable<InscriptionReponse[]> {
    return this.http.get<InscriptionReponse[]>(`${this.base}/api/inscriptions/en-attente`);
  }

  accepterInscription(id: string): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/inscriptions/${id}/accepter`, {});
  }

  refuserInscription(id: string): Observable<InscriptionReponse> {
    return this.http.post<InscriptionReponse>(`${this.base}/api/inscriptions/${id}/refuser`, {});
  }

  // Profil connecté & activation Admin
  monProfil(): Observable<CompteReponse> {
    return this.http.get<CompteReponse>(`${this.base}/api/utilisateurs/moi`);
  }

  modifierMonProfil(req: ModifierProfilRequest): Observable<CompteReponse> {
    return this.http.put<CompteReponse>(`${this.base}/api/utilisateurs/moi`, req);
  }

  activerCompte(id: string): Observable<CompteReponse> {
    return this.http.put<CompteReponse>(`${this.base}/api/utilisateurs/${id}/activer`, {});
  }

  desactiverCompte(id: string): Observable<CompteReponse> {
    return this.http.put<CompteReponse>(`${this.base}/api/utilisateurs/${id}/desactiver`, {});
  }

  // Création de comptes (Admin)
  creerAgriculteur(req: CreationAgriculteurRequest): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/comptes/agriculteurs`, req);
  }

  creerChefEquipe(req: CreationChefEquipeRequest): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/comptes/chefs-equipe`, req);
  }

  creerResponsableCollecte(req: CreationCompteRequest): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/comptes/responsables-collecte`, req);
  }

  creerResponsableLogistique(req: CreationCompteRequest): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/comptes/responsables-logistique`, req);
  }

  creerResponsablePressoir(req: CreationCompteRequest): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/comptes/responsables-pressoir`, req);
  }

  creerAdministrateur(req: CreationCompteRequest): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/comptes/administrateurs`, req);
  }
}
