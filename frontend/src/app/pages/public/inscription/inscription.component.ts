import { Component, OnDestroy, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { UtilisateursApiService } from '../../../core/services/utilisateurs-api.service';
import { InscriptionReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

/** 'formulaire' → la demande est envoyée et un code est emailé → 'code' → email confirmé → 'termine'. */
type Etape = 'formulaire' | 'code' | 'termine';

/** Must match DemandeInscriptionService.DELAI_ENTRE_DEUX_ENVOIS on the backend. */
const DELAI_RENVOI_SECONDES = 60;

@Component({
  selector: 'app-inscription',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './inscription.component.html',
  styleUrl: './inscription.component.css',
})
export class InscriptionComponent implements OnDestroy {
  nom = '';
  prenom = '';
  email = '';
  telephone = '';
  motDePasse = '';
  adresse = '';
  commentaire = '';

  code = '';

  readonly etape = signal<Etape>('formulaire');
  readonly submitting = signal(false);
  readonly errorMsg = signal('');
  readonly infoMsg = signal('');
  readonly submittedResult = signal<InscriptionReponse | null>(null);
  /** Secondes avant de pouvoir redemander un code (0 = bouton actif). */
  readonly attenteRenvoi = signal(0);

  private minuteur: ReturnType<typeof setInterval> | null = null;

  constructor(private readonly utilisateursApi: UtilisateursApiService) {}

  ngOnDestroy(): void {
    this.arreterMinuteur();
  }

  onSubmit(): void {
    this.submitting.set(true);
    this.errorMsg.set('');
    this.infoMsg.set('');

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
          this.email = res.email;
          this.motDePasse = '';
          this.code = '';
          this.etape.set('code');
          this.infoMsg.set(`Un code à 6 chiffres a été envoyé à ${res.email}. Il est valable 15 minutes.`);
          this.demarrerMinuteur();
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMsg.set(formatApiError(err, 'Erreur lors de la soumission de la demande.'));
        },
      });
  }

  /** Pour quelqu'un qui a déjà reçu un code (page rechargée, retour plus tard...). */
  allerALaSaisieDuCode(): void {
    this.errorMsg.set('');
    this.infoMsg.set('Saisissez votre email et le code à 6 chiffres que vous avez reçu.');
    this.code = '';
    this.etape.set('code');
  }

  verifierCode(): void {
    this.submitting.set(true);
    this.errorMsg.set('');

    this.utilisateursApi.verifierEmailInscription({ email: this.email.trim(), code: this.code.trim() }).subscribe({
      next: (res) => {
        this.submitting.set(false);
        this.arreterMinuteur();
        this.infoMsg.set('');
        this.submittedResult.set(res);
        this.etape.set('termine');
      },
      error: (err) => {
        this.submitting.set(false);
        this.code = '';
        this.errorMsg.set(formatApiError(err, 'Code incorrect.'));
      },
    });
  }

  renvoyerCode(): void {
    this.errorMsg.set('');
    this.utilisateursApi.renvoyerCodeInscription(this.email.trim()).subscribe({
      next: () => {
        this.code = '';
        this.infoMsg.set(`Un nouveau code a été envoyé à ${this.email.trim()}. L'ancien ne fonctionne plus.`);
        this.demarrerMinuteur();
      },
      error: (err) => this.errorMsg.set(formatApiError(err, "Impossible d'envoyer un nouveau code.")),
    });
  }

  recommencer(): void {
    this.arreterMinuteur();
    this.errorMsg.set('');
    this.infoMsg.set('');
    this.submittedResult.set(null);
    this.code = '';
    this.etape.set('formulaire');
  }

  /** Keeps only digits, max 6 -- the field accepts a pasted "123 456" too. */
  onCodeInput(valeur: string): void {
    this.code = (valeur || '').replace(/\D/g, '').slice(0, 6);
  }

  private demarrerMinuteur(): void {
    this.arreterMinuteur();
    this.attenteRenvoi.set(DELAI_RENVOI_SECONDES);
    this.minuteur = setInterval(() => {
      const restant = this.attenteRenvoi() - 1;
      this.attenteRenvoi.set(Math.max(restant, 0));
      if (restant <= 0) this.arreterMinuteur();
    }, 1000);
  }

  private arreterMinuteur(): void {
    if (this.minuteur) {
      clearInterval(this.minuteur);
      this.minuteur = null;
    }
  }
}
