import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { AlerteReponse, TypeAlerte } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { MapMarkerItem, OliveMapComponent } from '../../../components/olive-map/olive-map.component';

@Component({
  selector: 'app-rc-alertes',
  standalone: true,
  imports: [CommonModule, FormsModule, OliveMapComponent],
  templateUrl: './alertes.component.html',
  styleUrl: './alertes.component.css',
})
export class RcAlertesComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  readonly alertes = signal<AlerteReponse[]>([]);
  readonly alertesVerger = signal<AlerteReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  filtreType = signal<TypeAlerte | 'TOUS'>('TOUS');
  searchText = signal('');

  readonly filteredAlertes = computed(() => {
    const t = this.filtreType();
    const q = this.searchText().trim().toLowerCase();
    return this.alertes().filter((a) => {
      const matchT = t === 'TOUS' || a.typeAlerte === t;
      const matchQ = !q || a.id.toLowerCase().includes(q) || a.vergerId.toLowerCase().includes(q) || (a.description || '').toLowerCase().includes(q);
      return matchT && matchQ;
    });
  });

  vergerIdSearch = '6b0e1626a4d7981a27066463';

  readonly mapMarkers = computed<MapMarkerItem[]>(() => {
    const all = [...this.alertes(), ...this.alertesVerger()];
    const seen = new Set<string>();
    const items: MapMarkerItem[] = [];
    for (const a of all) {
      if (seen.has(a.id) || a.longitude == null || a.latitude == null) continue;
      seen.add(a.id);
      items.push({
        id: a.id,
        title: `Alerte ${a.typeAlerte}`,
        subtitle: a.statutAlerte,
        details: [a.description || 'Aucune description', `Verger : ${a.vergerId}`],
        longitude: a.longitude,
        latitude: a.latitude,
        tone: a.statutAlerte === 'NOUVELLE' ? 'red' : a.statutAlerte === 'EN_COURS' ? 'amber' : 'green',
      });
    }
    return items;
  });

  constructor(private readonly vergersApi: VergersApiService) {}

  ngOnInit(): void {
    this.chargerNouvelles();
    interval(20000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.chargerNouvelles());
  }

  chargerNouvelles(): void {
    this.loading.set(true);
    this.errorMsg.set('');
    this.vergersApi.listerAlertesNouvelles().subscribe({
      next: (list) => {
        this.alertes.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  prendreEnCharge(a: AlerteReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.vergersApi.prendreEnChargeAlerte(a.id).subscribe({
      next: () => {
        this.successMsg.set(`Alerte ${a.typeAlerte} prise en charge (EN_COURS).`);
        this.chargerNouvelles();
        if (this.alertesVerger().length > 0) this.chercherParVerger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  cloturer(a: AlerteReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.vergersApi.cloturerAlerte(a.id).subscribe({
      next: () => {
        this.successMsg.set(`Alerte ${a.typeAlerte} clôturée (TRAITEE).`);
        this.chargerNouvelles();
        if (this.alertesVerger().length > 0) this.chercherParVerger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  chercherParVerger(): void {
    if (!this.vergerIdSearch.trim()) return;
    this.errorMsg.set('');
    this.vergersApi.listerAlertesPourVerger(this.vergerIdSearch.trim()).subscribe({
      next: (list) => this.alertesVerger.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
