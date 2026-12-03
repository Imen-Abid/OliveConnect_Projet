import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { AlerteReponse, TypeAlerte, VergerReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { MapCoords, MapMarkerItem, OliveMapComponent } from '../../../components/olive-map/olive-map.component';

@Component({
  selector: 'app-agri-alertes',
  standalone: true,
  imports: [CommonModule, FormsModule, OliveMapComponent],
  templateUrl: './alertes.component.html',
  styleUrl: './alertes.component.css',
})
export class AgriAlertesComponent implements OnInit {
  readonly vergers = signal<VergerReponse[]>([]);
  readonly envoyees = signal<AlerteReponse[]>([]);
  readonly mode = signal<'MATURITE' | 'PROBLEME'>('MATURITE');
  readonly sending = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  vergerId = '';
  typeProbleme: TypeAlerte = 'PLUIE';
  description = '';
  longitude = signal<number | null>(null);
  latitude = signal<number | null>(null);

  readonly mapMarkers = computed<MapMarkerItem[]>(() => {
    const vergerMarkers: MapMarkerItem[] = this.vergers()
      .filter((v) => v.longitude != null && v.latitude != null)
      .map((v) => ({
        id: v.id,
        title: v.nom,
        subtitle: 'Verger',
        longitude: v.longitude!,
        latitude: v.latitude!,
        tone: 'green',
      }));
    const alertMarkers: MapMarkerItem[] = this.envoyees()
      .filter((a) => a.longitude != null && a.latitude != null)
      .map((a) => ({
        id: a.id,
        title: `Alerte ${a.typeAlerte}`,
        subtitle: a.statutAlerte,
        details: a.description ? [a.description] : [],
        longitude: a.longitude!,
        latitude: a.latitude!,
        tone: 'red',
      }));
    return [...vergerMarkers, ...alertMarkers];
  });

  constructor(private readonly vergersApi: VergersApiService) {}

  ngOnInit(): void {
    this.vergersApi.mesVergers().subscribe({
      next: (list) => {
        this.vergers.set(list);
        if (list.length > 0) this.vergerId = list[0].id;
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  onMapPick(coords: MapCoords): void {
    this.longitude.set(coords.longitude);
    this.latitude.set(coords.latitude);
  }

  geolocaliser(): void {
    if (!navigator.geolocation) {
      this.errorMsg.set('Géolocalisation indisponible.');
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        this.longitude.set(Number(pos.coords.longitude.toFixed(5)));
        this.latitude.set(Number(pos.coords.latitude.toFixed(5)));
      },
      () => this.errorMsg.set('Permission GPS refusée ou indisponible (la position du verger sera utilisée par défaut).')
    );
  }

  envoyer(): void {
    if (!this.vergerId) {
      this.errorMsg.set('Veuillez choisir un verger.');
      return;
    }
    this.sending.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');

    const toNum = (v: number | null | string): number | null => {
      if (v === null || v === undefined || v === '') return null;
      const n = Number(v);
      return Number.isFinite(n) ? n : null;
    };

    const req$ =
      this.mode() === 'MATURITE'
        ? this.vergersApi.signalerMaturite({
            vergerId: this.vergerId,
            description: this.description.trim() || undefined,
            longitude: toNum(this.longitude()),
            latitude: toNum(this.latitude()),
          })
        : this.vergersApi.signalerProbleme({
            vergerId: this.vergerId,
            type: this.typeProbleme,
            description: this.description.trim() || undefined,
            longitude: toNum(this.longitude()),
            latitude: toNum(this.latitude()),
          });

    req$.subscribe({
      next: (created) => {
        this.sending.set(false);
        this.description = '';
        this.envoyees.update((arr) => [created, ...arr]);
        this.successMsg.set(`Alerte ${created.typeAlerte} enregistrée et notifiée au Responsable de Collecte.`);
      },
      error: (err) => {
        this.sending.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }
}
