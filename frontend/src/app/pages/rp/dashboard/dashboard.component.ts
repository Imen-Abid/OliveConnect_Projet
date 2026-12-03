import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { forkJoin, interval } from 'rxjs';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import {
  PerformancePressoir,
  PressoirReponse,
  StatutPressoir,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rp-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
})
export class RpDashboardComponent implements OnInit {
  readonly pressoir = signal<PressoirReponse | null>(null);
  readonly perf = signal<PerformancePressoir | null>(null);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  nouvelleCapaciteTotale = 35000;
  nouveauStatut: StatutPressoir = 'DISPONIBLE';
  private readonly destroyRef = inject(DestroyRef);

  constructor(private readonly pressoirsApi: PressoirsApiService) {}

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
    forkJoin({
      pressoir: this.pressoirsApi.monPressoir(),
      perf: this.pressoirsApi.mesPerformances(),
    }).subscribe({
      next: ({ pressoir, perf }) => {
        this.pressoir.set(pressoir);
        this.perf.set(perf);
        if (!silent) {
          this.nouvelleCapaciteTotale = pressoir.capaciteTotale;
          this.nouveauStatut = pressoir.statutPressoir;
        }
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  actualiserCapacite(): void {
    const p = this.pressoir();
    if (!p) return;
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');
    this.pressoirsApi
      .actualiserCapacite(p.id, {
        nouvelleCapaciteTotale: Number(this.nouvelleCapaciteTotale),
        nouveauStatut: this.nouveauStatut,
      })
      .subscribe({
        next: (updated) => {
          this.pressoir.set(updated);
          this.saving.set(false);
          this.successMsg.set(`Capacité (${updated.capaciteTotale} kg) et statut (${updated.statutPressoir}) mis à jour.`);
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }
}
