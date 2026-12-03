import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { UtilisateursApiService } from '../../../core/services/utilisateurs-api.service';
import { InscriptionReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-admin-inscriptions',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './inscriptions.component.html',
  styleUrl: './inscriptions.component.css',
})
export class AdminInscriptionsComponent implements OnInit {
  readonly demandes = signal<InscriptionReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');
  searchText = '';
  private readonly destroyRef = inject(DestroyRef);

  constructor(private readonly usersApi: UtilisateursApiService) {}

  ngOnInit(): void {
    this.charger();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger(true));
  }

  charger(silent = false): void {
    if (!silent) {
      this.loading.set(true);
    }
    this.errorMsg.set('');
    this.usersApi.listerInscriptionsEnAttente().subscribe({
      next: (list) => {
        this.demandes.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  filteredDemandes(): InscriptionReponse[] {
    const q = this.searchText.trim().toLowerCase();
    if (!q) return this.demandes();
    return this.demandes().filter(
      (d) =>
        d.nom.toLowerCase().includes(q) ||
        d.prenom.toLowerCase().includes(q) ||
        d.email.toLowerCase().includes(q) ||
        (d.telephone || '').toLowerCase().includes(q) ||
        d.id.toLowerCase().includes(q)
    );
  }

  accepter(d: InscriptionReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.usersApi.accepterInscription(d.id).subscribe({
      next: (compte) => {
        this.successMsg.set(`Demande acceptée ! Compte Agriculteur créé pour ${compte.email} (N° ${compte.numeroAdherent || compte.id}).`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  refuser(d: InscriptionReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.usersApi.refuserInscription(d.id).subscribe({
      next: () => {
        this.successMsg.set(`Demande de ${d.prenom} ${d.nom} refusée.`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
