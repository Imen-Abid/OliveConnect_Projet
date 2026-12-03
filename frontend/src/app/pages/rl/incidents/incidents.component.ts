import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { IncidentReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rl-incidents',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './incidents.component.html',
  styleUrl: './incidents.component.css',
})
export class RlIncidentsComponent implements OnInit {
  readonly incidents = signal<IncidentReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');
  searchText = '';
  filtreGravite = 'TOUS';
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
    this.planifApi.listerIncidentsOuverts().subscribe({
      next: (list) => {
        this.incidents.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  filteredIncidents(): IncidentReponse[] {
    const q = this.searchText.trim().toLowerCase();
    return this.incidents().filter((i) => {
      if (this.filtreGravite !== 'TOUS' && i.gravite !== this.filtreGravite) return false;
      if (!q) return true;
      return (
        i.description.toLowerCase().includes(q) ||
        i.tourneeId.toLowerCase().includes(q) ||
        i.id.toLowerCase().includes(q)
      );
    });
  }

  resoudre(inc: IncidentReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi.resoudreIncident(inc.id).subscribe({
      next: () => {
        this.successMsg.set(`Incident « ${inc.description} » résolu.`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
