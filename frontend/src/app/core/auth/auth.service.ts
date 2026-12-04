import { HttpClient } from '@angular/common/http';
import { Injectable, computed, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ConnexionReponse, RoleName } from '../models/api.models';

export interface UserSession {
  id: string;
  nom: string;
  prenom: string;
  email: string;
  role: RoleName;
  token: string;
}

@Injectable({
  providedIn: 'root',
})
export class AuthService {
  private readonly STORAGE_KEY = 'oliveconnect_session';
  readonly currentUser = signal<UserSession | null>(this.loadInitialSession());

  readonly isAuthenticated = computed(() => !!this.currentUser()?.token);
  readonly userRole = computed<RoleName>(() => this.currentUser()?.role ?? 'VISITEUR');
  readonly userName = computed(() => {
    const user = this.currentUser();
    return user ? `${user.prenom} ${user.nom}` : 'Visiteur (Public)';
  });

  constructor(private readonly http: HttpClient) {}

  login(email: string, motDePasse: string): Observable<ConnexionReponse> {
    return this.http
      .post<ConnexionReponse>(`${environment.apiBaseUrl}/api/auth/login`, {
        email,
        motDePasse,
      })
      .pipe(tap((res) => this.ouvrirSession(res, email)));
  }

  /**
   * Lien d'invitation (compte créé par un administrateur) : le titulaire choisit
   * son mot de passe, le compte est activé et la session ouverte directement.
   */
  activerCompteParInvitation(token: string, motDePasse: string, email = ''): Observable<ConnexionReponse> {
    return this.http
      .post<ConnexionReponse>(`${environment.apiBaseUrl}/api/auth/activer-compte`, { token, motDePasse })
      .pipe(tap((res) => this.ouvrirSession(res, email)));
  }

  private ouvrirSession(res: ConnexionReponse, email: string): void {
    this.setSession({
      id: res.utilisateurId,
      nom: res.nom,
      prenom: res.prenom,
      email,
      role: res.role,
      token: res.token,
    });
  }

  updateCurrentUserNames(nom: string, prenom: string): void {
    const cur = this.currentUser();
    if (!cur) return;
    this.setSession({ ...cur, nom, prenom });
  }

  logout(): void {
    localStorage.removeItem(this.STORAGE_KEY);
    this.currentUser.set(null);
  }

  getToken(): string | null {
    return this.currentUser()?.token || null;
  }

  getDefaultRouteForRole(role: RoleName = this.userRole()): string {
    switch (role) {
      case 'AGRICULTEUR':
        return '/agri/dashboard';
      case 'RESPONSABLE_COLLECTE':
        return '/rc/dashboard';
      case 'CHEF_EQUIPE':
        return '/ce/tournees';
      case 'RESPONSABLE_LOGISTIQUE':
        return '/rl/dashboard';
      case 'RESPONSABLE_PRESSOIR':
        return '/rp/dashboard';
      case 'ADMINISTRATEUR':
        return '/admin/dashboard';
      default:
        return '/';
    }
  }

  private setSession(session: UserSession): void {
    localStorage.setItem(this.STORAGE_KEY, JSON.stringify(session));
    this.currentUser.set(session);
  }

  private loadInitialSession(): UserSession | null {
    try {
      const stored = localStorage.getItem(this.STORAGE_KEY);
      if (stored) {
        const parsed = JSON.parse(stored) as UserSession;
        // Reject stale mock tokens from before backend wiring
        if (parsed?.token && !parsed.token.startsWith('demo-') && parsed.id) {
          return parsed;
        }
        localStorage.removeItem(this.STORAGE_KEY);
      }
    } catch {
      localStorage.removeItem(this.STORAGE_KEY);
    }
    return null;
  }
}
