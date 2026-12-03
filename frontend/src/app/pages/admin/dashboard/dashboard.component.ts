import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { forkJoin, interval } from 'rxjs';
import { UtilisateursApiService } from '../../../core/services/utilisateurs-api.service';
import { ExterneApiService } from '../../../core/services/externe-api.service';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import {
  CapteurMaturiteReponse,
  InscriptionReponse,
  ReceptionReponse,
  ServiceMeteoReponse,
  SystemePressoirReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
})
export class AdminDashboardComponent implements OnInit {
  readonly inscriptions = signal<InscriptionReponse[]>([]);
  readonly meteoSources = signal<ServiceMeteoReponse[]>([]);
  readonly capteurs = signal<CapteurMaturiteReponse[]>([]);
  readonly systemesPressoir = signal<SystemePressoirReponse[]>([]);
  readonly receptions = signal<ReceptionReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  private readonly destroyRef = inject(DestroyRef);

  constructor(
    private readonly usersApi: UtilisateursApiService,
    private readonly externeApi: ExterneApiService,
    private readonly pressoirsApi: PressoirsApiService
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
    forkJoin({
      inscriptions: this.usersApi.listerInscriptionsEnAttente(),
      meteo: this.externeApi.listerServicesMeteo(),
      capteurs: this.externeApi.listerCapteurs(),
      systemes: this.externeApi.listerSystemesPressoir(),
      receptions: this.pressoirsApi.listerReceptionsParStatut('CONFIRMEE'),
    }).subscribe({
      next: (res) => {
        this.inscriptions.set(res.inscriptions);
        this.meteoSources.set(res.meteo);
        this.capteurs.set(res.capteurs);
        this.systemesPressoir.set(res.systemes);
        this.receptions.set(res.receptions);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }
}
