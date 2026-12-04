import { HttpClient, HttpParams } from '@angular/common/http';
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
  PageComptesReponse,
  VerificationEmailRequest,
} from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class UtilisateursApiService {
  private readonly base = environment.apiBaseUrl;

  constructor(private readonly http: HttpClient) {}

  // Inscriptions (Public + Admin)
  soumettreInscription(req: InscriptionDemandeRequest): Observable<InscriptionReponse> {
    return this.http.post<InscriptionReponse>(`${this.base}/api/inscriptions`, req);
  }

  /** Le demandeur saisit le code à 6 chiffres reçu par email. */
  verifierEmailInscription(req: VerificationEmailRequest): Observable<InscriptionReponse> {
    return this.http.post<InscriptionReponse>(`${this.base}/api/inscriptions/verifier-email`, req);
  }

  renvoyerCodeInscription(email: string): Observable<InscriptionReponse> {
    return this.http.post<InscriptionReponse>(`${this.base}/api/inscriptions/renvoyer-code`, { email });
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

  /** Liste admin de tous les comptes, plus récents d'abord ; recherche sur email, nom ou prénom. */
  listerComptes(page = 0, taille = 20, recherche = ''): Observable<PageComptesReponse> {
    let params = new HttpParams().set('page', page).set('taille', taille);
    if (recherche.trim()) params = params.set('recherche', recherche.trim());
    return this.http.get<PageComptesReponse>(`${this.base}/api/utilisateurs`, { params });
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

  /** Renvoie un lien d'invitation à un compte qui n'a pas encore choisi son mot de passe. */
  renvoyerInvitation(id: string): Observable<CompteReponse> {
    return this.http.post<CompteReponse>(`${this.base}/api/comptes/${id}/renvoyer-invitation`, {});
  }
}
