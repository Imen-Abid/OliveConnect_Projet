import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { UtilisateursApiService } from '../../../core/services/utilisateurs-api.service';
import { AuthService } from '../../../core/auth/auth.service';
import { CompteReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-profil',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './profil.component.html',
  styleUrl: './profil.component.css',
})
export class ProfilComponent implements OnInit {
  readonly profil = signal<CompteReponse | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  nom = '';
  prenom = '';
  telephone = '';

  constructor(
    private readonly utilisateursApi: UtilisateursApiService,
    private readonly authService: AuthService
  ) {}

  ngOnInit(): void {
    this.chargerProfil();
  }

  chargerProfil(): void {
    this.loading.set(true);
    this.errorMsg.set('');
    this.utilisateursApi.monProfil().subscribe({
      next: (data) => {
        this.profil.set(data);
        this.nom = data.nom;
        this.prenom = data.prenom;
        this.telephone = data.telephone;
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err, 'Impossible de charger votre profil.'));
        this.loading.set(false);
      },
    });
  }

  enregistrer(): void {
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');
    this.utilisateursApi
      .modifierMonProfil({ nom: this.nom.trim(), prenom: this.prenom.trim(), telephone: this.telephone.trim() })
      .subscribe({
        next: (updated) => {
          this.profil.set(updated);
          this.authService.updateCurrentUserNames(updated.nom, updated.prenom);
          this.saving.set(false);
          this.successMsg.set('Informations personnelles mises à jour.');
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err, 'Erreur lors de la modification du profil.'));
        },
      });
  }
}
