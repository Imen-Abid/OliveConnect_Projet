import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, interval } from 'rxjs';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import {
  AffectationReponse,
  StatutTournee,
  TourneeReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rc-tournees',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './tournees.component.html',
  styleUrl: './tournees.component.css',
})
export class RcTourneesComponent implements OnInit {
  statut: StatutTournee = 'PLANIFIEE';
  searchText = '';
  private readonly destroyRef = inject(DestroyRef);
  readonly tournees = signal<TourneeReponse[]>([]);
  readonly selectedTournee = signal<TourneeReponse | null>(null);
  readonly affectations = signal<AffectationReponse[]>([]);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  // Form création tournée (POST /api/tournees)
  showCreateForm = signal(false);
  chefEquipeId = '6b0e1625a4d7981a27066460'; // Sami Gharbi (CHEF_EQUIPE seed)
  datePrevue = new Date(Date.now() + 86400000).toISOString().slice(0, 10);
  demandeIdsText = '6b0e1626a4d7981a27066467';
  knownValidatedDemandes = signal<string[]>([]);

  constructor(private readonly planifApi: PlanificationApiService) {}

  ngOnInit(): void {
    try {
      const saved: string[] = JSON.parse(sessionStorage.getItem('rc_validated_demandes') || '[]');
      const seeded = ['6b0e1626a4d7981a27066467'];
      const merged = Array.from(new Set([...saved, ...seeded]));
      this.knownValidatedDemandes.set(merged);
    } catch {}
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
    this.planifApi.listerTourneesParStatut(this.statut).subscribe({
      next: (list) => {
        this.tournees.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  filteredTournees(): TourneeReponse[] {
    const q = this.searchText.trim().toLowerCase();
    if (!q) return this.tournees();
    return this.tournees().filter(
      (t) =>
        t.id.toLowerCase().includes(q) ||
        t.chefEquipeId.toLowerCase().includes(q) ||
        t.datePrevue.toLowerCase().includes(q) ||
        t.demandeIds.some((d) => d.toLowerCase().includes(q))
    );
  }

  ajouterDemandeId(id: string): void {
    const current = this.demandeIdsText
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);
    if (!current.includes(id)) {
      current.push(id);
      this.demandeIdsText = current.join(', ');
    }
  }

  planifier(): void {
    const demandeIds = this.demandeIdsText
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);
    if (!this.chefEquipeId.trim() || demandeIds.length === 0) {
      this.errorMsg.set('Veuillez saisir un chefEquipeId et au moins une demande VALIDEE.');
      return;
    }

    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');

    this.planifApi
      .planifierTournee({
        chefEquipeId: this.chefEquipeId.trim(),
        datePrevue: this.datePrevue,
        demandeIds,
      })
      .subscribe({
        next: (created) => {
          this.saving.set(false);
          this.showCreateForm.set(false);
          this.successMsg.set(`Tournée du ${created.datePrevue} planifiée (${created.quantiteTotale} kg).`);
          this.statut = 'PLANIFIEE';
          this.charger();
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }

  voirDetails(t: TourneeReponse): void {
    this.errorMsg.set('');
    forkJoin({
      detail: this.planifApi.consulterTournee(t.id),
      affs: this.planifApi.listerAffectationsPourTournee(t.id),
    }).subscribe({
      next: ({ detail, affs }) => {
        this.selectedTournee.set(detail);
        this.affectations.set(affs);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
