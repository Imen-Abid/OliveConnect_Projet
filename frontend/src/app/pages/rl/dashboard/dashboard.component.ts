import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { forkJoin, interval } from 'rxjs';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { IncidentReponse, RessourceReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rl-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
})
export class RlDashboardComponent implements OnInit {
  readonly ressourcesDispo = signal<RessourceReponse[]>([]);
  readonly ouvriersDispo = signal<RessourceReponse[]>([]);
  readonly incidentsOuverts = signal<IncidentReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  private readonly destroyRef = inject(DestroyRef);

  constructor(private readonly planifApi: PlanificationApiService) {}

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
      ressources: this.planifApi.listerRessourcesDisponibles(),
      ouvriers: this.planifApi.listerOuvriersDisponibles(),
      incidents: this.planifApi.listerIncidentsOuverts(),
    }).subscribe({
      next: ({ ressources, ouvriers, incidents }) => {
        this.ressourcesDispo.set(ressources);
        this.ouvriersDispo.set(ouvriers);
        this.incidentsOuverts.set(incidents);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }
}
