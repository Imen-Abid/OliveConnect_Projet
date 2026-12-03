import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { StatutVerger, VergerReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { MapCoords, MapMarkerItem, OliveMapComponent } from '../../../components/olive-map/olive-map.component';

@Component({
  selector: 'app-agri-vergers',
  standalone: true,
  imports: [CommonModule, FormsModule, OliveMapComponent],
  templateUrl: './vergers.component.html',
  styleUrl: './vergers.component.css',
})
export class AgriVergersComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  readonly vergers = signal<VergerReponse[]>([]);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  searchText = signal('');
  filtreStatut = signal<StatutVerger | 'TOUS'>('TOUS');

  readonly filteredVergers = computed(() => {
    const q = this.searchText().trim().toLowerCase();
    const st = this.filtreStatut();
    return this.vergers().filter((v) => {
      const matchQ = !q || v.nom.toLowerCase().includes(q) || v.id.toLowerCase().includes(q);
      const matchSt = st === 'TOUS' || v.statutVerger === st;
      return matchQ && matchSt;
    });
  });

  showCreateForm = signal(false);
  newNom = '';
  newLongitude = 10.76;
  newLatitude = 34.74;
  newSuperficie = 5.0;
  newRendement = 2000;

  editingVerger = signal<VergerReponse | null>(null);
  editNom = '';
  editSuperficie = 0;
  editRendement = 0;

  readonly mapMarkers = computed<MapMarkerItem[]>(() =>
    this.vergers()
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
    this.vergersApi.mesVergers().subscribe({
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

  onPickCoords(coords: MapCoords): void {
    if (!this.showCreateForm()) return;
    this.newLongitude = coords.longitude;
    this.newLatitude = coords.latitude;
  }

  creerVerger(): void {
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');
    this.vergersApi
      .declarerVerger({
        nom: this.newNom.trim(),
        longitude: Number(this.newLongitude),
        latitude: Number(this.newLatitude),
        superficie: Number(this.newSuperficie),
        rendementEstime: Number(this.newRendement),
      })
      .subscribe({
        next: (created) => {
          this.saving.set(false);
          this.showCreateForm.set(false);
          this.newNom = '';
          this.successMsg.set(`Verger « ${created.nom} » déclaré avec succès.`);
          this.charger();
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }

  ouvrirEdition(v: VergerReponse): void {
    this.editingVerger.set(v);
    this.editNom = v.nom;
    this.editSuperficie = v.superficie;
    this.editRendement = v.rendementEstime;
  }

  sauvegarderEdition(): void {
    const target = this.editingVerger();
    if (!target) return;
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');
    this.vergersApi
      .modifierVerger(target.id, {
        nom: this.editNom.trim(),
        superficie: Number(this.editSuperficie),
        rendementEstime: Number(this.editRendement),
      })
      .subscribe({
        next: (updated) => {
          this.saving.set(false);
          this.editingVerger.set(null);
          this.successMsg.set(`Verger « ${updated.nom} » mis à jour.`);
          this.charger();
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }
}
