import { Component, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { UtilisateursApiService } from '../../../core/services/utilisateurs-api.service';
import { InscriptionReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-inscription',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './inscription.component.html',
  styleUrl: './inscription.component.css',
})
export class InscriptionComponent {
  nom = '';
  prenom = '';
  email = '';
  telephone = '';
  motDePasse = '';
  adresse = '';
  commentaire = '';

  readonly submitting = signal(false);
  readonly errorMsg = signal('');
  readonly submittedResult = signal<InscriptionReponse | null>(null);

  constructor(private readonly utilisateursApi: UtilisateursApiService) {}

  onSubmit(): void {
    this.submitting.set(true);
    this.errorMsg.set('');
    this.submittedResult.set(null);

    this.utilisateursApi
      .soumettreInscription({
        nom: this.nom.trim(),
        prenom: this.prenom.trim(),
        email: this.email.trim(),
        telephone: this.telephone.trim(),
        motDePasse: this.motDePasse,
        adresse: this.adresse.trim(),
        commentaire: this.commentaire.trim() || undefined,
      })
      .subscribe({
        next: (res) => {
          this.submitting.set(false);
          this.submittedResult.set(res);
          this.nom = '';
          this.prenom = '';
          this.email = '';
          this.telephone = '';
          this.motDePasse = '';
          this.adresse = '';
          this.commentaire = '';
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMsg.set(formatApiError(err, 'Erreur lors de la soumission de la demande.'));
        },
      });
  }
}
