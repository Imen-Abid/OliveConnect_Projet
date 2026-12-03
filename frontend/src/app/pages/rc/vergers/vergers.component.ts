import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { ExterneApiService } from '../../../core/services/externe-api.service';
import {
  MesureMaturiteReponse,
  StatutVerger,
  VergerReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { MapMarkerItem, OliveMapComponent } from '../../../components/olive-map/olive-map.component';

@Component({
  selector: 'app-rc-vergers',
  standalone: true,
  imports: [CommonModule, FormsModule, OliveMapComponent],
  templateUrl: './vergers.component.html',
  styleUrl: './vergers.component.css',
})
export class RcVergersComponent implements OnInit {
  statut: StatutVerger = 'DISPONIBLE';
  searchText = '';
  private readonly destroyRef = inject(DestroyRef);
  readonly vergers = signal<VergerReponse[]>([]);
  readonly selectedVerger = signal<VergerReponse | null>(null);
  readonly mesuresMaturite = signal<MesureMaturiteReponse[]>([]);
  readonly derniereMaturite = signal<MesureMaturiteReponse | null>(null);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly infoMsg = signal('');

  readonly mapMarkers = computed<MapMarkerItem[]>(() =>
    this.filteredVergers()
      .filter((v) => v.longitude != null && v.latitude != null)
      .map((v) => ({
        id: v.id,
        title: v.nom,
        subtitle: v.statutVerger,
        details: [`Superficie : ${v.superficie} ha`, `Rendement : ${v.rendementEstime} kg`],
        longitude: v.longitude!,
        latitude: v.latitude!,
        tone: v.statutVerger === 'DISPONIBLE' ? 'green' : 'amber',
      }))
  );

  constructor(
    private readonly vergersApi: VergersApiService,
    private readonly externeApi: ExterneApiService
  ) {}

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
    this.vergersApi.listerVergersParStatut(this.statut).subscribe({
      next: (list) => {
        this.vergers.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  filteredVergers(): VergerReponse[] {
    const q = this.searchText.trim().toLowerCase();
    if (!q) return this.vergers();
    return this.vergers().filter(
      (v) => v.nom.toLowerCase().includes(q) || v.id.toLowerCase().includes(q)
    );
  }

  onMarkerClick(item: MapMarkerItem): void {
    const found = this.vergers().find((v) => v.id === item.id);
    if (found) this.inspecterMaturite(found);
  }

  inspecterMaturite(v: VergerReponse): void {
    this.selectedVerger.set(v);
    this.mesuresMaturite.set([]);
    this.derniereMaturite.set(null);
    this.infoMsg.set('');

    this.externeApi.historiqueMaturiteVerger(v.id).subscribe({
      next: (list) => {
        this.mesuresMaturite.set(list);
        if (list.length === 0) {
          this.infoMsg.set(`Aucune mesure capteur enregistrée pour « ${v.nom} ».`);
        }
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });

    this.externeApi.derniereMaturiteVerger(v.id).subscribe({
      next: (m) => this.derniereMaturite.set(m),
      error: () => {},
    });
  }
}
