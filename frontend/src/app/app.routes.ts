import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { roleGuard } from './core/guards/role.guard';
import { LoginComponent } from './pages/login/login.component';

export const routes: Routes = [
  // PUBLIC (Visiteur)
  {
    path: '',
    loadComponent: () => import('./pages/public/accueil/accueil.component').then((m) => m.AccueilComponent),
  },
  {
    path: 'carte',
    loadComponent: () => import('./pages/public/carte-publique/carte-publique.component').then((m) => m.CartePubliqueComponent),
  },
  {
    path: 'inscription',
    loadComponent: () => import('./pages/public/inscription/inscription.component').then((m) => m.InscriptionComponent),
  },
  {
    // Lien d'invitation reçu par email (compte créé par un administrateur)
    path: 'activer-compte',
    loadComponent: () => import('./pages/public/activer-compte/activer-compte.component').then((m) => m.ActiverCompteComponent),
  },
  { path: 'login', component: LoginComponent },

  // TRANSVERSAL (Tout utilisateur authentifié)
  {
    path: 'profil',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/shared/profil/profil.component').then((m) => m.ProfilComponent),
  },
  {
    path: 'notifications',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/shared/notifications-page/notifications-page.component').then((m) => m.NotificationsPageComponent),
  },
  {
    path: 'aide',
    loadComponent: () => import('./pages/shared/aide/aide.component').then((m) => m.AideComponent),
  },
  {
    path: '403',
    loadComponent: () => import('./pages/shared/error-403/error-403.component').then((m) => m.Error403Component),
  },
  {
    path: '404',
    loadComponent: () => import('./pages/shared/error-404/error-404.component').then((m) => m.Error404Component),
  },

  // AGRICULTEUR
  {
    path: 'agri',
    canActivate: [roleGuard],
    data: { roles: ['AGRICULTEUR'] },
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/agri/dashboard/dashboard.component').then((m) => m.AgriDashboardComponent) },
      { path: 'vergers', loadComponent: () => import('./pages/agri/vergers/vergers.component').then((m) => m.AgriVergersComponent) },
      { path: 'collectes', loadComponent: () => import('./pages/agri/collectes/collectes.component').then((m) => m.AgriCollectesComponent) },
      { path: 'alertes', loadComponent: () => import('./pages/agri/alertes/alertes.component').then((m) => m.AgriAlertesComponent) },
    ],
  },

  // RESPONSABLE DE COLLECTE
  {
    path: 'rc',
    canActivate: [roleGuard],
    data: { roles: ['RESPONSABLE_COLLECTE'] },
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/rc/dashboard/dashboard.component').then((m) => m.RcDashboardComponent) },
      { path: 'demandes', loadComponent: () => import('./pages/rc/demandes/demandes.component').then((m) => m.RcDemandesComponent) },
      { path: 'alertes', loadComponent: () => import('./pages/rc/alertes/alertes.component').then((m) => m.RcAlertesComponent) },
      { path: 'vergers', loadComponent: () => import('./pages/rc/vergers/vergers.component').then((m) => m.RcVergersComponent) },
      { path: 'tournees', loadComponent: () => import('./pages/rc/tournees/tournees.component').then((m) => m.RcTourneesComponent) },
      { path: 'pressoirs', loadComponent: () => import('./pages/rc/pressoirs/pressoirs.component').then((m) => m.RcPressoirsComponent) },
      { path: 'performances', loadComponent: () => import('./pages/rc/performances/performances.component').then((m) => m.RcPerformancesComponent) },
    ],
  },

  // CHEF D'ÉQUIPE
  {
    path: 'ce',
    canActivate: [roleGuard],
    data: { roles: ['CHEF_EQUIPE'] },
    children: [
      { path: '', redirectTo: 'tournees', pathMatch: 'full' },
      { path: 'tournees', loadComponent: () => import('./pages/ce/tournees/tournees.component').then((m) => m.CeTourneesComponent) },
    ],
  },

  // RESPONSABLE LOGISTIQUE
  {
    path: 'rl',
    canActivate: [roleGuard],
    data: { roles: ['RESPONSABLE_LOGISTIQUE'] },
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/rl/dashboard/dashboard.component').then((m) => m.RlDashboardComponent) },
      { path: 'ressources', loadComponent: () => import('./pages/rl/ressources/ressources.component').then((m) => m.RlRessourcesComponent) },
      { path: 'affectations', loadComponent: () => import('./pages/rl/affectations/affectations.component').then((m) => m.RlAffectationsComponent) },
      { path: 'incidents', loadComponent: () => import('./pages/rl/incidents/incidents.component').then((m) => m.RlIncidentsComponent) },
    ],
  },

  // RESPONSABLE PRESSOIR
  {
    path: 'rp',
    canActivate: [roleGuard],
    data: { roles: ['RESPONSABLE_PRESSOIR'] },
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/rp/dashboard/dashboard.component').then((m) => m.RpDashboardComponent) },
      { path: 'receptions', loadComponent: () => import('./pages/rp/receptions/receptions.component').then((m) => m.RpReceptionsComponent) },
    ],
  },

  // ADMINISTRATEUR
  {
    path: 'admin',
    canActivate: [roleGuard],
    data: { roles: ['ADMINISTRATEUR'] },
    children: [
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
      { path: 'dashboard', loadComponent: () => import('./pages/admin/dashboard/dashboard.component').then((m) => m.AdminDashboardComponent) },
      { path: 'inscriptions', loadComponent: () => import('./pages/admin/inscriptions/inscriptions.component').then((m) => m.AdminInscriptionsComponent) },
      { path: 'comptes', loadComponent: () => import('./pages/admin/comptes/comptes.component').then((m) => m.AdminComptesComponent) },
      { path: 'pressoirs', loadComponent: () => import('./pages/admin/pressoirs/pressoirs.component').then((m) => m.AdminPressoirsComponent) },
      { path: 'externe', loadComponent: () => import('./pages/admin/externe/externe.component').then((m) => m.AdminExterneComponent) },
    ],
  },

  { path: '**', redirectTo: '404' },
];
