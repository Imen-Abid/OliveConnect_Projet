import { Component, DestroyRef, ElementRef, OnInit, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { Subscription, catchError, forkJoin, interval, of } from 'rxjs';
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
  /** Id of the source whose history is shown: highlights its row. */
  readonly selectedId = signal<string | null>(null);
  readonly loadingMesures = signal(false);
  readonly mesuresErreur = signal('');

  /**
   * The history panel sits below the three tables, usually off-screen: without
   * scrolling to it, clicking "Historique" looked like it did nothing.
   */
  private readonly panneauMesures = viewChild<ElementRef<HTMLElement>>('panneauMesures');
  /** Pending history request: cancelled when another source is clicked, so a slow
   *  earlier response can never overwrite the one the user asked for last. */
  private mesuresSub?: Subscription;
  /** Reloads the history currently shown (null when the panel is closed). */
  private rechargerMesures: ((silencieux: boolean) => void) | null = null;
  private readonly destroyRef = inject(DestroyRef);

  constructor(private readonly externeApi: ExterneApiService) {
    this.destroyRef.onDestroy(() => this.mesuresSub?.unsubscribe());
  }

  ngOnInit(): void {
    this.chargerSources();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.chargerSources(true);
        // New readings arrive every few minutes: keep the open history current too.
        this.rechargerMesures?.(true);
      });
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
    this.ouvrirPanneau(s.id, `Météo : ${s.nom}`);
    this.rechargerMesures = (silencieux) => this.chargerMeteo(s.id, silencieux);
    this.chargerMeteo(s.id, false);
  }

  inspecterCapteur(c: CapteurMaturiteReponse): void {
    this.ouvrirPanneau(c.id, `Capteur : ${c.nom}`);
    this.rechargerMesures = (silencieux) => this.chargerCapteur(c.id, silencieux);
    this.chargerCapteur(c.id, false);
  }

  private chargerMeteo(sourceId: string, silencieux: boolean): void {
    this.mesuresSub?.unsubscribe();
    this.mesuresSub = forkJoin({
      historique: this.externeApi.historiqueMeteo(sourceId),
      // 404 simply means "no reading yet" for this source: not an error worth showing.
      derniere: this.externeApi.derniereMeteo(sourceId).pipe(catchError(() => of(null))),
    }).subscribe({
      next: ({ historique, derniere }) => {
        this.mesuresMeteo.set(historique);
        this.derniereMeteo.set(derniere);
        this.loadingMesures.set(false);
        this.mesuresErreur.set('');
      },
      // A failed background refresh keeps the readings already shown.
      error: (err) => (silencieux ? undefined : this.echecMesures(err)),
    });
  }

  private chargerCapteur(capteurId: string, silencieux: boolean): void {
    this.mesuresSub?.unsubscribe();
    this.mesuresSub = this.externeApi.historiqueMaturiteCapteur(capteurId).subscribe({
      next: (list) => {
        this.mesuresCapteur.set(list);
        this.loadingMesures.set(false);
        this.mesuresErreur.set('');
      },
      error: (err) => (silencieux ? undefined : this.echecMesures(err)),
    });
  }

  private ouvrirPanneau(id: string, label: string): void {
    this.mesuresSub?.unsubscribe();
    this.rechargerMesures = null;
    this.selectedId.set(id);
    this.selectedLabel.set(label);
    this.mesuresMeteo.set([]);
    this.derniereMeteo.set(null);
    this.mesuresCapteur.set([]);
    this.mesuresErreur.set('');
    this.loadingMesures.set(true);
    // The panel is only rendered once selectedLabel is set: wait for that render, then scroll.
    setTimeout(() => this.panneauMesures()?.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }

  private echecMesures(err: unknown): void {
    this.mesuresErreur.set(formatApiError(err));
    this.loadingMesures.set(false);
  }

  fermerPanneau(): void {
    this.mesuresSub?.unsubscribe();
    this.rechargerMesures = null;
    this.selectedId.set(null);
    this.selectedLabel.set('');
    this.loadingMesures.set(false);
  }
}
