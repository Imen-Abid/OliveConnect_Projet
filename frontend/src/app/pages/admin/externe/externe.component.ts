import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { forkJoin, interval } from 'rxjs';
import { ExterneApiService } from '../../../core/services/externe-api.service';
import {
  CapteurMaturiteReponse,
  MesureMaturiteReponse,
  MesureMeteoReponse,
  ServiceMeteoReponse,
  SystemePressoirReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-admin-externe',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './externe.component.html',
  styleUrl: './externe.component.css',
})
export class AdminExterneComponent implements OnInit {
  readonly meteoSources = signal<ServiceMeteoReponse[]>([]);
  readonly capteurs = signal<CapteurMaturiteReponse[]>([]);
  readonly systemesPressoir = signal<SystemePressoirReponse[]>([]);

  readonly mesuresMeteo = signal<MesureMeteoReponse[]>([]);
  readonly derniereMeteo = signal<MesureMeteoReponse | null>(null);
  readonly mesuresCapteur = signal<MesureMaturiteReponse[]>([]);

  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly selectedLabel = signal('');
  private readonly destroyRef = inject(DestroyRef);

  constructor(private readonly externeApi: ExterneApiService) {}

  ngOnInit(): void {
    this.chargerSources();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.chargerSources(true));
  }

  chargerSources(silent = false): void {
    if (!silent) {
      this.loading.set(true);
    }
    this.errorMsg.set('');
    forkJoin({
      meteo: this.externeApi.listerServicesMeteo(),
      capteurs: this.externeApi.listerCapteurs(),
      systemes: this.externeApi.listerSystemesPressoir(),
    }).subscribe({
      next: (res) => {
        this.meteoSources.set(res.meteo);
        this.capteurs.set(res.capteurs);
        this.systemesPressoir.set(res.systemes);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  inspecterMeteo(s: ServiceMeteoReponse): void {
    this.selectedLabel.set(`Météo : ${s.nom}`);
    this.mesuresCapteur.set([]);
    this.externeApi.historiqueMeteo(s.id).subscribe({
      next: (list) => this.mesuresMeteo.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
    this.externeApi.derniereMeteo(s.id).subscribe({
      next: (m) => this.derniereMeteo.set(m),
      error: () => this.derniereMeteo.set(null),
    });
  }

  inspecterCapteur(c: CapteurMaturiteReponse): void {
    this.selectedLabel.set(`Capteur : ${c.nom}`);
    this.mesuresMeteo.set([]);
    this.derniereMeteo.set(null);
    this.externeApi.historiqueMaturiteCapteur(c.id).subscribe({
      next: (list) => this.mesuresCapteur.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
