import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { PerformancesReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

/** RC14 "Consulter les performances": rendements, délais et taux de remplissage des bennes. */
@Component({
  selector: 'app-rc-performances',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './performances.component.html',
  styleUrl: './performances.component.css',
})
export class RcPerformancesComponent implements OnInit {
  readonly perf = signal<PerformancesReponse | null>(null);
  readonly loading = signal(false);
  readonly errorMsg = signal('');

  constructor(private readonly planifApi: PlanificationApiService) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.loading.set(true);
    this.errorMsg.set('');
    this.planifApi.performances().subscribe({
      next: (p) => {
        this.perf.set(p);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  /** "—" rather than 0 when the data behind a figure doesn't exist. */
  val(v: number | null | undefined, unite = ''): string {
    return v == null ? '—' : `${v}${unite}`;
  }

  /** Colour hint for a yield or fill rate: good from 90 %, weak under 70 %. */
  niveau(pourcent: number | null | undefined): string {
    if (pourcent == null) return '';
    if (pourcent >= 90) return 'bon';
    if (pourcent < 70) return 'faible';
    return 'moyen';
  }
}
