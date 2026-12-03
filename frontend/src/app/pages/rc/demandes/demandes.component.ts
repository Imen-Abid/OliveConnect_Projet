import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { DemandeRecolteReponse, TypeRecolte } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rc-demandes',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './demandes.component.html',
  styleUrl: './demandes.component.css',
})
export class RcDemandesComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  readonly demandes = signal<DemandeRecolteReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  searchText = signal('');
  filtreType = signal<TypeRecolte | 'TOUS'>('TOUS');

  readonly filteredDemandes = computed(() => {
    const q = this.searchText().trim().toLowerCase();
    const t = this.filtreType();
    return this.demandes().filter((d) => {
      const matchT = t === 'TOUS' || d.typeRecolte === t;
      const matchQ =
        !q ||
        d.id.toLowerCase().includes(q) ||
        d.vergerId.toLowerCase().includes(q) ||
        (d.commentaire || '').toLowerCase().includes(q);
      return matchT && matchQ;
    });
  });

  constructor(private readonly vergersApi: VergersApiService) {}

  ngOnInit(): void {
    this.charger();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger());
  }

  charger(): void {
    this.loading.set(true);
    this.errorMsg.set('');
    this.vergersApi.listerDemandesEnAttente().subscribe({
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

  valider(d: DemandeRecolteReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.vergersApi.validerDemande(d.id).subscribe({
      next: (res) => {
        // Remember validated demande IDs in sessionStorage so RcTourneesComponent can offer them
        try {
          const existing: string[] = JSON.parse(sessionStorage.getItem('rc_validated_demandes') || '[]');
          if (!existing.includes(res.id)) {
            existing.unshift(res.id);
            sessionStorage.setItem('rc_validated_demandes', JSON.stringify(existing.slice(0, 20)));
          }
        } catch {}
        this.successMsg.set(`Demande de récolte (${res.typeRecolte} · ${res.quantiteEstimee} kg) VALIDÉE.`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  refuser(d: DemandeRecolteReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.vergersApi.refuserDemande(d.id).subscribe({
      next: (res) => {
        this.successMsg.set(`Demande de récolte (${res.typeRecolte} · ${res.quantiteEstimee} kg) REFUSÉE.`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
