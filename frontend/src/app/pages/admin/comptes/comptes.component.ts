import { Component, signal } from '@angular/core';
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
export class AdminComptesComponent {
  roleSelectionne: Exclude<RoleName, 'VISITEUR'> = 'AGRICULTEUR';
  nom = '';
  prenom = '';
  email = '';
  telephone = '';
  motDePasse = '';
  numeroAdherent = this.genererNumeroAdherent('AGRICULTEUR');
  adresse = '';
  matricule = '';

  compteIdGestion = '';

  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');
  readonly comptesSession = signal<CompteReponse[]>([
    { id: '6b0e1625a4d7981a2706645f', nom: 'Trabelsi', prenom: 'Mouldi', email: 'mouldi.trabelsi@oliveconnect.tn', telephone: '22000001', actif: true, role: 'AGRICULTEUR', dateCreation: '', numeroAdherent: 'AGR-001' },
    { id: '6b0e1624a4d7981a2706645e', nom: 'Mansour', prenom: 'Karim', email: 'karim.mansour@oliveconnect.tn', telephone: '22000002', actif: true, role: 'RESPONSABLE_COLLECTE', dateCreation: '' },
    { id: '6b0e1625a4d7981a27066460', nom: 'Gharbi', prenom: 'Sami', email: 'sami.gharbi@oliveconnect.tn', telephone: '22000003', actif: true, role: 'CHEF_EQUIPE', dateCreation: '', matricule: 'CHEF-001' },
    { id: '6b0e1625a4d7981a27066461', nom: 'Jlassi', prenom: 'Amel', email: 'amel.jlassi@oliveconnect.tn', telephone: '22000004', actif: true, role: 'RESPONSABLE_LOGISTIQUE', dateCreation: '' },
    { id: '6b0e1626a4d7981a27066462', nom: 'Ben Salah', prenom: 'Hedi', email: 'hedi.bensalah@oliveconnect.tn', telephone: '22000005', actif: true, role: 'RESPONSABLE_PRESSOIR', dateCreation: '' },
  ]);

  constructor(private readonly usersApi: UtilisateursApiService) {}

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
      motDePasse: this.motDePasse,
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
        this.comptesSession.update((list) => [c, ...list]);
        this.successMsg.set(`Compte ${c.role} créé pour ${c.prenom} ${c.nom} (${c.email})${this.numeroAdherent ? ' — N° ' + (c.numeroAdherent || this.numeroAdherent) : ''}.`);
        this.nom = ''; this.prenom = ''; this.email = ''; this.telephone = '';
        this.motDePasse = ''; this.adresse = ''; this.matricule = '';
        this.numeroAdherent = this.genererNumeroAdherent(this.roleSelectionne);
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  activer(id: string): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.usersApi.activerCompte(id.trim()).subscribe({
      next: (c) => {
        this.successMsg.set(`Compte ${c.email} ACTIVÉ.`);
        this.comptesSession.update((list) => list.map((x) => (x.id === c.id ? c : x)));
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
        this.comptesSession.update((list) => list.map((x) => (x.id === c.id ? c : x)));
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
