import { Component, DestroyRef, EventEmitter, OnInit, Output, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { VergersApiService } from '../../core/services/vergers-api.service';
import { RoleName } from '../../core/models/api.models';

export interface NavItem {
  id: string;
  label: string;
  route: string;
  roles: RoleName[];
}

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './sidebar.component.html',
  styleUrl: './sidebar.component.css',
})
export class SidebarComponent implements OnInit {
  @Output() closeRequested = new EventEmitter<void>();
  private readonly destroyRef = inject(DestroyRef);
  readonly unreadNotifications = signal(0);

  readonly allNavItems: NavItem[] = [
    // VISITEUR (non authentifié)
    { id: 'accueil', label: 'Accueil', route: '/', roles: ['VISITEUR'] },
    { id: 'carte', label: 'Carte Publique Vergers', route: '/carte', roles: ['VISITEUR'] },
    { id: 'inscription', label: 'Demander Inscription', route: '/inscription', roles: ['VISITEUR'] },
    { id: 'login', label: 'Se Connecter', route: '/login', roles: ['VISITEUR'] },

    // AGRICULTEUR
    { id: 'dashboard', label: 'Tableau de Bord', route: '/agri/dashboard', roles: ['AGRICULTEUR'] },
    { id: 'vergers', label: 'Mes Vergers', route: '/agri/vergers', roles: ['AGRICULTEUR'] },
    { id: 'collectes', label: 'Mes Demandes Récolte', route: '/agri/collectes', roles: ['AGRICULTEUR'] },
    { id: 'alertes', label: 'Signaler une Alerte', route: '/agri/alertes', roles: ['AGRICULTEUR'] },
    { id: 'carte', label: 'Carte Proximité', route: '/carte', roles: ['AGRICULTEUR'] },

    // RESPONSABLE_COLLECTE
    { id: 'dashboard', label: 'Tableau de Bord', route: '/rc/dashboard', roles: ['RESPONSABLE_COLLECTE'] },
    { id: 'demandes', label: 'Demandes en Attente', route: '/rc/demandes', roles: ['RESPONSABLE_COLLECTE'] },
    { id: 'alertes', label: 'Alertes Terrain', route: '/rc/alertes', roles: ['RESPONSABLE_COLLECTE'] },
    { id: 'vergers', label: 'Vergers & Maturité', route: '/rc/vergers', roles: ['RESPONSABLE_COLLECTE'] },
    { id: 'tournees', label: 'Tournées de Collecte', route: '/rc/tournees', roles: ['RESPONSABLE_COLLECTE'] },
    { id: 'pressoirs', label: 'Pressoirs & Bennes', route: '/rc/pressoirs', roles: ['RESPONSABLE_COLLECTE'] },
    { id: 'performances', label: 'Performances', route: '/rc/performances', roles: ['RESPONSABLE_COLLECTE'] },

    // CHEF_EQUIPE
    { id: 'tournees', label: 'Mes Tournées & Terrain', route: '/ce/tournees', roles: ['CHEF_EQUIPE'] },

    // RESPONSABLE_LOGISTIQUE
    { id: 'dashboard', label: 'Tableau de Bord', route: '/rl/dashboard', roles: ['RESPONSABLE_LOGISTIQUE'] },
    { id: 'ressources', label: 'Ouvriers & Matériel', route: '/rl/ressources', roles: ['RESPONSABLE_LOGISTIQUE'] },
    { id: 'affectations', label: 'Calendrier & Affectations', route: '/rl/affectations', roles: ['RESPONSABLE_LOGISTIQUE'] },
    { id: 'incidents', label: 'Incidents Ouverts', route: '/rl/incidents', roles: ['RESPONSABLE_LOGISTIQUE'] },

    // RESPONSABLE_PRESSOIR
    { id: 'dashboard', label: 'Mon Pressoir & Capacité', route: '/rp/dashboard', roles: ['RESPONSABLE_PRESSOIR'] },
    { id: 'receptions', label: 'Livraisons & Réceptions', route: '/rp/receptions', roles: ['RESPONSABLE_PRESSOIR'] },

    // ADMINISTRATEUR
    { id: 'dashboard', label: 'Supervision Admin', route: '/admin/dashboard', roles: ['ADMINISTRATEUR'] },
    { id: 'inscriptions', label: 'Demandes Inscription', route: '/admin/inscriptions', roles: ['ADMINISTRATEUR'] },
    { id: 'comptes', label: 'Comptes Utilisateurs', route: '/admin/comptes', roles: ['ADMINISTRATEUR'] },
    { id: 'pressoirs', label: 'Pressoirs & Réceptions', route: '/admin/pressoirs', roles: ['ADMINISTRATEUR'] },
    { id: 'externe', label: 'Sources & Mesures', route: '/admin/externe', roles: ['ADMINISTRATEUR'] },

    // COMMUNS TOUS UTILISATEURS AUTHENTIFIÉS
    {
      id: 'notifications',
      label: 'Mes Notifications',
      route: '/notifications',
      roles: ['AGRICULTEUR', 'RESPONSABLE_COLLECTE', 'CHEF_EQUIPE', 'RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'],
    },
    {
      id: 'profil',
      label: 'Mon Profil',
      route: '/profil',
      roles: ['AGRICULTEUR', 'RESPONSABLE_COLLECTE', 'CHEF_EQUIPE', 'RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR'],
    },
    {
      id: 'aide',
      label: 'Aide & Visite Guidée',
      route: '/aide',
      roles: ['VISITEUR'],
    },
  ];

  readonly currentRole = computed(() => this.authService.userRole());

  readonly filteredNavItems = computed(() => {
    const role = this.currentRole();
    return this.allNavItems.filter((item) => item.roles.includes(role));
  });

  constructor(
    readonly authService: AuthService,
    private readonly vergersApi: VergersApiService,
    private readonly router: Router
  ) {}

  ngOnInit(): void {
    this.refreshUnreadCount();
    interval(15000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refreshUnreadCount());
    this.vergersApi.notificationsLues$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.refreshUnreadCount());
  }

  private refreshUnreadCount(): void {
    if (!this.authService.isAuthenticated()) {
      this.unreadNotifications.set(0);
      return;
    }
    this.vergersApi.compterNonLues().subscribe({
      next: (res) => this.unreadNotifications.set(res.nonLues),
      error: () => {},
    });
  }

  logout(): void {
    this.authService.logout();
    this.router.navigate(['/login']);
    this.closeRequested.emit();
  }

  onNavigate(): void {
    this.closeRequested.emit();
  }
}
