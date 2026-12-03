import { Component, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { GuidedTourService } from '../../../core/services/guided-tour.service';
import { RoleName } from '../../../core/models/api.models';

interface HelpSection {
  title: string;
  summary: string;
  steps: string[];
  route: string;
  actionLabel: string;
}

interface ParcoursOption {
  role: RoleName;
  label: string;
  subtitle: string;
  icon: 'eye' | 'tractor' | 'truck' | 'users' | 'box' | 'factory' | 'shield';
}

interface FaqItem {
  question: string;
  answer: string;
}

const PARCOURS_LIST: ParcoursOption[] = [
  { role: 'VISITEUR', label: 'Visiteur', subtitle: 'Consulter la carte publique et découvrir les vergers', icon: 'eye' },
  { role: 'AGRICULTEUR', label: 'Agriculteur', subtitle: 'Gérer son verger et ses demandes', icon: 'tractor' },
  { role: 'RESPONSABLE_COLLECTE', label: 'Responsable de collecte', subtitle: 'Organiser les tournées et suivre les récoltes', icon: 'truck' },
  { role: 'ADMINISTRATEUR', label: 'Administrateur', subtitle: 'Valider les adhésions et gérer les utilisateurs', icon: 'shield' },
];

const HELP_BY_ROLE: Record<RoleName, HelpSection[]> = {
  VISITEUR: [
    {
      title: 'Consulter la carte publique des vergers',
      summary: 'Explorez les vergers disponibles autour de Sfax ou autour de votre position GPS.',
      steps: [
        'Ouvrez la Carte Publique depuis le menu.',
        'Cliquez sur la carte ou utilisez « Ma position GPS » pour recentrer le rayon.',
        'Filtrez par statut ou recherchez un verger par son nom.',
      ],
      route: '/carte',
      actionLabel: 'Ouvrir la carte',
    },
    {
      title: 'Demander votre inscription en tant qu’agriculteur',
      summary: 'Déposez votre dossier d’adhésion auprès de la coopérative.',
      steps: [
        'Accédez au formulaire « Demander une inscription ».',
        'Renseignez vos coordonnées complètes et validez.',
        'Un administrateur activera votre compte et générera votre numéro d’adhérent.',
      ],
      route: '/inscription',
      actionLabel: 'Demander une inscription',
    },
  ],
  AGRICULTEUR: [
    {
      title: 'Enregistrer et localiser vos vergers',
      summary: 'Déclarez vos parcelles avec coordonnées GPS précises.',
      steps: [
        'Allez dans « Mes Vergers » et cliquez sur « Ajouter un Verger ».',
        'Cliquez sur la carte interactive ou sur « Ma position GPS » pour remplir longitude et latitude.',
        'Consultez vos vergers et leur statut à tout moment.',
      ],
      route: '/agri/vergers',
      actionLabel: 'Mes Vergers',
    },
    {
      title: 'Déclarer une récolte (planifiée ou urgente)',
      summary: 'Demandez une collecte et suivez sa validation.',
      steps: [
        'Dans « Mes Demandes Récolte », sélectionnez le verger, la date et le type (PLANIFIEE ou URGENTE).',
        'Modifiez ou annulez la demande tant que la tournée n’est pas démarrée.',
        'Recevez une notification dès que le Responsable Collecte valide ou planifie.',
      ],
      route: '/agri/collectes',
      actionLabel: 'Mes Demandes',
    },
    {
      title: 'Signaler la maturité ou un problème terrain',
      summary: 'Alertez rapidement la coopérative (pluie, ravageur, incident, maturité).',
      steps: [
        'Ouvrez « Signaler une Alerte ».',
        'Choisissez le type de signalement et utilisez votre position GPS si vous êtes au verger.',
        'Suivez le traitement de l’alerte dans vos notifications.',
      ],
      route: '/agri/alertes',
      actionLabel: 'Signaler une Alerte',
    },
  ],
  RESPONSABLE_COLLECTE: [
    {
      title: 'Instruire les demandes de récolte',
      summary: 'Validez ou refusez les demandes en attente en priorisant les urgences.',
      steps: [
        'Ouvrez « Demandes en Attente » et filtrez par type URGENTE.',
        'Validez ou refusez la demande : l’agriculteur est notifié automatiquement.',
      ],
      route: '/rc/demandes',
      actionLabel: 'Demandes en Attente',
    },
    {
      title: 'Traiter les alertes et planifier les tournées',
      summary: 'Prenez en charge les signalements terrain et constituez les tournées.',
      steps: [
        'Prenez en charge puis clôturez les alertes dans « Alertes Terrain ».',
        'Regroupez les demandes validées dans « Tournées de Collecte » et affectez un Chef d’Équipe.',
        'Exportez le Bilan de Campagne en PDF ou CSV depuis le Tableau de Bord.',
      ],
      route: '/rc/tournees',
      actionLabel: 'Tournées de Collecte',
    },
  ],
  CHEF_EQUIPE: [
    {
      title: 'Piloter vos tournées sur le terrain',
      summary: 'Démarrez, saisissez les quantités récoltées et clôturez depuis votre téléphone.',
      steps: [
        'Ouvrez « Mes Tournées & Terrain » et sélectionnez la tournée du jour.',
        'Cliquez sur « Démarrer » à l’arrivée au verger.',
        'Enregistrez la quantité réelle récoltée, exportez la Feuille de Route (PDF/CSV), puis clôturez.',
      ],
      route: '/ce/tournees',
      actionLabel: 'Mes Tournées',
    },
  ],
  RESPONSABLE_LOGISTIQUE: [
    {
      title: 'Gérer les ressources et affectations',
      summary: 'Tenez à jour les ouvriers, tracteurs, bennes et équipements.',
      steps: [
        'Ajoutez et mettez à jour la disponibilité des ressources dans « Ouvriers & Matériel ».',
        'Affectez les ressources aux tournées dans « Affectations Tournées ».',
        'Résolvez les incidents matériels signalés dans « Incidents Ouverts ».',
      ],
      route: '/rl/ressources',
      actionLabel: 'Ouvriers & Matériel',
    },
  ],
  RESPONSABLE_PRESSOIR: [
    {
      title: 'Gérer la capacité et les réceptions',
      summary: 'Communiquez votre capacité disponible et contrôlez la qualité des bennes.',
      steps: [
        'Mettez à jour la capacité et le statut dans « Mon Pressoir & Capacité ».',
        'Confirmez les réceptions, enregistrez les pesées et exportez le Bon de Réception (PDF/CSV).',
      ],
      route: '/rp/receptions',
      actionLabel: 'Réceptions & Pesées',
    },
  ],
  ADMINISTRATEUR: [
    {
      title: 'Valider les inscriptions et gérer les comptes',
      summary: 'Créez les comptes avec numéro d’adhérent automatique et gérez les accès.',
      steps: [
        'Acceptez ou refusez les demandes dans « Demandes Inscription ».',
        'Créez des comptes ou activez/désactivez des utilisateurs dans « Comptes Utilisateurs ».',
      ],
      route: '/admin/comptes',
      actionLabel: 'Comptes Utilisateurs',
    },
    {
      title: 'Superviser les sources externes',
      summary: 'Contrôlez les imports météo, capteurs de maturité et systèmes pressoirs.',
      steps: [
        'Ouvrez « Sources & Mesures » pour consulter chaque type de source et son historique.',
      ],
      route: '/admin/externe',
      actionLabel: 'Sources & Mesures',
    },
  ],
};

const FAQ_LIST: FaqItem[] = [
  {
    question: 'Comment consulter les vergers sur la carte ?',
    answer: 'Ouvrez « Carte Publique Vergers » depuis le menu. Vous pouvez cliquer n’importe où sur la carte interactive, utiliser le bouton « Ma position GPS », ajuster le rayon (en km) et filtrer par statut ou par nom.',
  },
  {
    question: 'Comment envoyer une demande d’adhésion ?',
    answer: 'Cliquez sur « Demander Inscription » dans le menu ou sur la page de connexion, remplissez vos informations (nom, prénom, email, téléphone, adresse) et validez. Un administrateur instruira votre demande.',
  },
  {
    question: 'Comment accéder à mon espace professionnel ?',
    answer: 'Cliquez sur « Se Connecter », saisissez votre email professionnel et votre mot de passe. Vous êtes automatiquement redirigé vers votre espace métier selon votre rôle.',
  },
];

@Component({
  selector: 'app-aide',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './aide.component.html',
  styleUrl: './aide.component.css',
})
export class AideComponent {
  readonly currentRole = computed(() => this.authService.userRole());
  readonly selectedParcours = signal<RoleName>('VISITEUR');
  readonly openFaqIndex = signal<number | null>(null);
  readonly showSupportBox = signal(false);

  readonly parcoursList = PARCOURS_LIST;
  readonly faqList = FAQ_LIST;
  readonly sections = computed(() => HELP_BY_ROLE[this.selectedParcours()] ?? HELP_BY_ROLE.VISITEUR);

  constructor(
    readonly authService: AuthService,
    readonly tour: GuidedTourService
  ) {}

  selectParcours(role: RoleName): void {
    this.selectedParcours.set(role);
    this.tour.start(role);
  }

  toggleFaq(index: number): void {
    this.openFaqIndex.set(this.openFaqIndex() === index ? null : index);
  }

  scrollToSection(id: string): void {
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }
}
