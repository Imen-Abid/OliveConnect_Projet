import { Injectable, computed, signal } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { RoleName } from '../models/api.models';

export interface TourStep {
  title: string;
  description: string;
  route: string;
  tip: string;
}

const TOUR_STEPS_BY_ROLE: Record<RoleName, TourStep[]> = {
  VISITEUR: [
    {
      title: 'Bienvenue sur OliveConnect',
      description: 'Consultez la présentation de la coopérative oléicole de Sfax et accédez aux informations publiques.',
      route: '/',
      tip: 'Utilisez le menu latéral (ou le bouton menu sur mobile) pour naviguer.',
    },
    {
      title: 'Carte publique des vergers',
      description: 'Visualisez les vergers disponibles autour de Sfax ou autour de votre position GPS.',
      route: '/carte',
      tip: 'Cliquez directement sur la carte pour recentrer la recherche.',
    },
    {
      title: 'Demande d’inscription',
      description: 'Vous êtes agriculteur ? Déposez votre demande d’adhésion en ligne pour obtenir votre compte.',
      route: '/inscription',
      tip: 'Votre demande sera instruite par un administrateur.',
    },
  ],
  AGRICULTEUR: [
    {
      title: 'Tableau de bord Agriculteur',
      description: 'Suivez l’état de vos vergers, vos demandes de récolte et vos dernières alertes en un coup d’œil.',
      route: '/agri/dashboard',
      tip: 'Les données se mettent à jour automatiquement toutes les 30 secondes.',
    },
    {
      title: 'Gérer mes vergers',
      description: 'Ajoutez vos parcelles avec géolocalisation GPS ou en cliquant sur la carte interactive.',
      route: '/agri/vergers',
      tip: 'Cliquez sur n’importe quel identifiant ou nom pour le copier.',
    },
    {
      title: 'Déclarer une récolte',
      description: 'Créez une demande planifiée ou urgente et suivez son avancement jusqu’à la tournée.',
      route: '/agri/collectes',
      tip: 'Vous pouvez modifier ou annuler une demande tant qu’elle n’est pas démarrée.',
    },
    {
      title: 'Signaler un problème ou la maturité',
      description: 'Signalez rapidement une pluie, un ravageur, un incident ou la maturité optimale avec votre position.',
      route: '/agri/alertes',
      tip: 'Utilisez le bouton « Ma position GPS » directement depuis le verger.',
    },
  ],
  RESPONSABLE_COLLECTE: [
    {
      title: 'Supervision Collecte',
      description: 'Visualisez les demandes en attente, les alertes ouvertes et les tournées actives.',
      route: '/rc/dashboard',
      tip: 'Les compteurs se rafraîchissent automatiquement.',
    },
    {
      title: 'Valider les demandes',
      description: 'Examinez les demandes planifiées ou urgentes des agriculteurs et validez ou refusez-les.',
      route: '/rc/demandes',
      tip: 'Filtrez par type (URGENTE / PLANIFIEE) pour prioriser les urgences.',
    },
    {
      title: 'Traiter les alertes terrain',
      description: 'Prenez en charge et clôturez les signalements de maturité, pluie, ravageurs ou incidents.',
      route: '/rc/alertes',
      tip: 'La clôture notifie automatiquement l’agriculteur concerné.',
    },
    {
      title: 'Planifier les tournées',
      description: 'Regroupez les demandes validées et affectez chaque tournée à un Chef d’Équipe.',
      route: '/rc/tournees',
      tip: 'Consultez aussi la carte des vergers et la capacité des pressoirs.',
    },
  ],
  CHEF_EQUIPE: [
    {
      title: 'Mes tournées terrain',
      description: 'Consultez les tournées qui vous sont affectées, les ressources attribuées et la feuille de route.',
      route: '/ce/tournees',
      tip: 'Démarrez la tournée dès votre arrivée sur le verger.',
    },
    {
      title: 'Quantités & incidents',
      description: 'Saisissez la quantité réelle récoltée, signalez tout incident matériel et clôturez la tournée.',
      route: '/ce/tournees',
      tip: 'Utilisez les filtres par statut pour retrouver rapidement vos tournées du jour.',
    },
  ],
  RESPONSABLE_LOGISTIQUE: [
    {
      title: 'Tableau de bord Logistique',
      description: 'Surveillez les ouvriers disponibles, le matériel et les incidents terrain ouverts.',
      route: '/rl/dashboard',
      tip: 'Les indicateurs se mettent à jour automatiquement toutes les 30 secondes.',
    },
    {
      title: 'Ouvriers & matériel',
      description: 'Ajoutez des ouvriers saisonniers, tracteurs, bennes et équipements et gérez leur disponibilité.',
      route: '/rl/ressources',
      tip: 'Filtrez par statut (DISPONIBLE, AFFECTEE, EN_PANNE).',
    },
    {
      title: 'Affectations & incidents',
      description: 'Affectez les ressources aux tournées planifiées et clôturez les incidents signalés.',
      route: '/rl/affectations',
      tip: 'Cliquez sur un ID de ressource ou de tournée pour le copier instantanément.',
    },
  ],
  RESPONSABLE_PRESSOIR: [
    {
      title: 'Mon pressoir & capacité',
      description: 'Suivez les performances de votre pressoir et mettez à jour sa capacité disponible.',
      route: '/rp/dashboard',
      tip: 'Le statut du pressoir aide le Responsable Collecte à orienter les bennes.',
    },
    {
      title: 'Réceptions, pesées & qualité',
      description: 'Confirmez la réception des tournées, enregistrez les pesées et évaluez la qualité des olives.',
      route: '/rp/receptions',
      tip: 'Filtrez l’historique par statut ou par qualité.',
    },
  ],
  ADMINISTRATEUR: [
    {
      title: 'Supervision Administrateur',
      description: 'Vue globale sur les inscriptions en attente, sources externes et réceptions confirmées.',
      route: '/admin/dashboard',
      tip: 'Consultez aussi la page Aide à tout moment depuis le menu.',
    },
    {
      title: 'Inscriptions & comptes',
      description: 'Validez les demandes d’adhésion et créez des comptes avec génération automatique du N° Adhérent.',
      route: '/admin/comptes',
      tip: 'Le préfixe du numéro adhérent s’adapte automatiquement au rôle choisi.',
    },
    {
      title: 'Sources externes & mesures',
      description: 'Supervisez les services météo, capteurs de maturité et systèmes pressoirs importés.',
      route: '/admin/externe',
      tip: 'Cliquez sur une source pour consulter son historique de mesures.',
    },
  ],
};

@Injectable({
  providedIn: 'root',
})
export class GuidedTourService {
  readonly isOpen = signal(false);
  readonly currentIndex = signal(0);
  readonly overrideRole = signal<RoleName | null>(null);
  readonly steps = computed<TourStep[]>(() => {
    const role = this.overrideRole() ?? this.authService.userRole();
    return TOUR_STEPS_BY_ROLE[role] ?? TOUR_STEPS_BY_ROLE.VISITEUR;
  });

  readonly currentStep = computed<TourStep | null>(() => {
    const list = this.steps();
    const idx = this.currentIndex();
    return list[idx] ?? null;
  });

  constructor(
    private readonly authService: AuthService,
    private readonly router: Router
  ) {}

  maybeOfferOnFirstLogin(userId: string): void {
    const key = `oliveconnect_tour_seen_${userId}`;
    if (!localStorage.getItem(key)) {
      this.overrideRole.set(null);
      this.currentIndex.set(0);
      this.isOpen.set(true);
    }
  }

  start(role?: RoleName): void {
    this.overrideRole.set(role ?? null);
    this.currentIndex.set(0);
    this.isOpen.set(true);
  }

  next(): void {
    const nextIdx = this.currentIndex() + 1;
    if (nextIdx < this.steps().length) {
      this.currentIndex.set(nextIdx);
    } else {
      this.close();
    }
  }

  prev(): void {
    const prevIdx = this.currentIndex() - 1;
    if (prevIdx >= 0) {
      this.currentIndex.set(prevIdx);
    }
  }

  goToCurrentRoute(): void {
    const step = this.currentStep();
    if (step) {
      this.router.navigate([step.route]);
    }
  }

  close(): void {
    const userId = this.authService.currentUser()?.id;
    if (userId) {
      localStorage.setItem(`oliveconnect_tour_seen_${userId}`, '1');
    }
    this.overrideRole.set(null);
    this.isOpen.set(false);
  }
}
