import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { StatutVerger, VergerReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { MapCoords, MapMarkerItem, OliveMapComponent } from '../../../components/olive-map/olive-map.component';

@Component({
  selector: 'app-carte-publique',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, OliveMapComponent],
  templateUrl: './carte-publique.component.html',
  styleUrl: './carte-publique.component.css',
})
export class CartePubliqueComponent implements OnInit {
  longitude = 10.76;
  latitude = 34.74;
  rayonKm = 150;
  filtreStatut: StatutVerger | 'TOUS' = 'TOUS';
  searchText = '';
  private readonly destroyRef = inject(DestroyRef);

  readonly vergers = signal<VergerReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');

  readonly mapMarkers = computed<MapMarkerItem[]>(() =>
    this.filteredVergers()
      .filter((v) => v.longitude != null && v.latitude != null)
      .map((v) => ({
        id: v.id,
        title: v.nom,
        subtitle: v.statutVerger,
        details: [`Superficie : ${v.superficie} ha`, `Rendement estimé : ${v.rendementEstime} kg`],
        longitude: v.longitude!,
        latitude: v.latitude!,
        tone: v.statutVerger === 'DISPONIBLE' ? 'green' : 'amber',
      }))
  );

  constructor(private readonly vergersApi: VergersApiService) {}

  ngOnInit(): void {
    this.rechercher();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.rechercher(true));
  }

  rechercher(silent = false): void {
    if (!silent) {
      this.loading.set(true);
    }
    this.errorMsg.set('');
    this.vergersApi.rechercherParProximite(this.longitude, this.latitude, this.rayonKm).subscribe({
      next: (data) => {
        this.vergers.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err, 'Erreur lors de la recherche géospatiale.'));
        this.loading.set(false);
      },
    });
  }

  onMapPick(coords: MapCoords): void {
    this.longitude = coords.longitude;
    this.latitude = coords.latitude;
    this.rechercher();
  }

  utiliserMaPosition(): void {
    if (!navigator.geolocation) {
      this.errorMsg.set('Géolocalisation non supportée par votre navigateur.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        this.longitude = Number(pos.coords.longitude.toFixed(4));
        this.latitude = Number(pos.coords.latitude.toFixed(4));
        this.rechercher();
      },
      () => this.errorMsg.set('Impossible d’obtenir votre position GPS.')
    );
  }

  filteredVergers(): VergerReponse[] {
    const q = this.searchText.trim().toLowerCase();
    return this.vergers().filter((v) => {
      if (this.filtreStatut !== 'TOUS' && v.statutVerger !== this.filtreStatut) return false;
      if (!q) return true;
      return v.nom.toLowerCase().includes(q) || v.statutVerger.toLowerCase().includes(q);
    });
  }
}
