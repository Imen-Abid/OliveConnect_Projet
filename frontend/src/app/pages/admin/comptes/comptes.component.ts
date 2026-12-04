import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { UtilisateursApiService } from '../../../core/services/utilisateurs-api.service';
import { CompteReponse, RoleName } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-admin-comptes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './comptes.component.html',
  styleUrl: './comptes.component.css',
})
export class AdminComptesComponent implements OnInit {
  roleSelectionne: Exclude<RoleName, 'VISITEUR'> = 'AGRICULTEUR';
  nom = '';
  prenom = '';
  email = '';
  telephone = '';
  numeroAdherent = this.genererNumeroAdherent('AGRICULTEUR');
  adresse = '';
  matricule = '';

  compteIdGestion = '';

  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');
  /** Page courante de la liste des comptes (chargée depuis GET /api/utilisateurs). */
  readonly comptes = signal<CompteReponse[]>([]);
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly total = signal(0);
  readonly chargement = signal(false);
  recherche = '';
  private readonly taillePage = 20;

  constructor(private readonly usersApi: UtilisateursApiService) {}

  ngOnInit(): void {
    this.chargerComptes(0);
  }

  chargerComptes(page = this.page()): void {
    this.chargement.set(true);
    this.usersApi.listerComptes(page, this.taillePage, this.recherche).subscribe({
      next: (res) => {
        this.chargement.set(false);
        this.comptes.set(res.contenu);
        this.page.set(res.page);
        this.totalPages.set(res.totalPages);
        this.total.set(res.total);
      },
      error: (err) => {
        this.chargement.set(false);
        this.errorMsg.set(formatApiError(err, 'Impossible de charger la liste des comptes.'));
      },
    });
  }

  rechercher(): void {
    this.chargerComptes(0);
  }

  /** Après une action sur un compte : remplace la ligne si elle est affichée. */
  private remplacer(c: CompteReponse): void {
    this.comptes.update((list) => list.map((x) => (x.id === c.id ? c : x)));
  }

  genererNumeroAdherent(role: Exclude<RoleName, 'VISITEUR'> = this.roleSelectionne): string {
    const prefixes: Record<Exclude<RoleName, 'VISITEUR'>, string> = {
      AGRICULTEUR: 'AGR',
      CHEF_EQUIPE: 'CE',
      RESPONSABLE_COLLECTE: 'RC',
      RESPONSABLE_LOGISTIQUE: 'RL',
      RESPONSABLE_PRESSOIR: 'RP',
      ADMINISTRATEUR: 'ADM',
    };
    const year = new Date().getFullYear();
    const rand = Math.floor(100 + Math.random() * 900);
    return `${prefixes[role]}-${year}-${rand}`;
  }

  onRoleChange(role: Exclude<RoleName, 'VISITEUR'>): void {
    this.roleSelectionne = role;
    this.numeroAdherent = this.genererNumeroAdherent(role);
    if (role === 'CHEF_EQUIPE' && !this.matricule.trim()) {
      this.matricule = `CHEF-${Math.floor(100 + Math.random() * 900)}`;
    }
  }

  regenererNumeroAdherent(): void {
    this.numeroAdherent = this.genererNumeroAdherent(this.roleSelectionne);
  }

  creerCompte(): void {
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');

    const base = {
      nom: this.nom.trim(),
      prenom: this.prenom.trim(),
      email: this.email.trim(),
      telephone: this.telephone.trim(),
    };

    let obs$;
    switch (this.roleSelectionne) {
      case 'AGRICULTEUR':
        obs$ = this.usersApi.creerAgriculteur({
          ...base,
          numeroAdherent: this.numeroAdherent.trim() || undefined,
          adresse: this.adresse.trim() || undefined,
        });
        break;
      case 'CHEF_EQUIPE':
        obs$ = this.usersApi.creerChefEquipe({ ...base, matricule: this.matricule.trim() });
        break;
      case 'RESPONSABLE_COLLECTE':
        obs$ = this.usersApi.creerResponsableCollecte(base);
        break;
      case 'RESPONSABLE_LOGISTIQUE':
        obs$ = this.usersApi.creerResponsableLogistique(base);
        break;
      case 'RESPONSABLE_PRESSOIR':
        obs$ = this.usersApi.creerResponsablePressoir(base);
        break;
      case 'ADMINISTRATEUR':
        obs$ = this.usersApi.creerAdministrateur(base);
        break;
    }

    obs$.subscribe({
      next: (c) => {
        this.saving.set(false);
        this.chargerComptes(0);
        this.successMsg.set(
          `Compte ${c.role} créé pour ${c.prenom} ${c.nom}${c.numeroAdherent ? ' — N° ' + c.numeroAdherent : ''}. ` +
            `Une invitation a été envoyée à ${c.email} : le compte sera actif dès que cette personne aura choisi son mot de passe.`
        );
        this.nom = ''; this.prenom = ''; this.email = ''; this.telephone = '';
        this.adresse = ''; this.matricule = '';
        this.numeroAdherent = this.genererNumeroAdherent(this.roleSelectionne);
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  renvoyerInvitation(id: string): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.usersApi.renvoyerInvitation(id.trim()).subscribe({
      next: (c) => {
        this.successMsg.set(`Nouvelle invitation envoyée à ${c.email} (l'ancien lien ne fonctionne plus).`);
        this.remplacer(c);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  activer(id: string): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.usersApi.activerCompte(id.trim()).subscribe({
      next: (c) => {
        this.successMsg.set(`Compte ${c.email} ACTIVÉ.`);
        this.remplacer(c);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  desactiver(id: string): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.usersApi.desactiverCompte(id.trim()).subscribe({
      next: (c) => {
        this.successMsg.set(`Compte ${c.email} DÉSACTIVÉ (jeton JWT révoqué immédiatement côté serveur).`);
        this.remplacer(c);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
