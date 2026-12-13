import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { forkJoin, interval } from 'rxjs';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import {
  BilanPressoir,
  CapaciteJourReponse,
  PressoirReponse,
  QualiteOlives,
  StatutPressoir,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { dateLocale } from '../../../core/utils/ressource-utils';

type Periode = '7' | '30' | 'SAISON' | 'PERSO';

@Component({
  selector: 'app-rp-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
})
export class RpDashboardComponent implements OnInit {
  readonly pressoir = signal<PressoirReponse | null>(null);
  readonly previsions = signal<CapaciteJourReponse[]>([]);
  readonly bilan = signal<BilanPressoir | null>(null);
  readonly livraisonsAttendues = signal(0);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  /** RP09 form. */
  nouvelleCapaciteTotale = 0;
  nouveauStatut: StatutPressoir = 'DISPONIBLE';
  commentaire = '';

  /** RP10 period. */
  readonly periode = signal<Periode>('30');
  debutPerso = dateLocale(new Date(), -29);
  finPerso = dateLocale(new Date());

  readonly qualites: QualiteOlives[] = ['BONNE', 'MOYENNE', 'INSUFFISANTE'];
  readonly libellesQualite: Record<QualiteOlives, string> = { BONNE: 'Bonne', MOYENNE: 'Moyenne', INSUFFISANTE: 'Insuffisante' };

  readonly aujourdhui = computed(() => this.previsions()[0] ?? null);
  /** Highest bar of the 7-day forecast: the capacity, or the load when above it. */
  readonly echellePrevisions = computed(() =>
    Math.max(1, ...this.previsions().map((j) => Math.max(j.capacite, j.chargeRecue + j.chargeAttendue))),
  );
  readonly maxJour = computed(() => Math.max(1, ...(this.bilan()?.parJour ?? []).map((j) => j.quantiteNette)));

  private readonly destroyRef = inject(DestroyRef);

  constructor(private readonly pressoirsApi: PressoirsApiService) {}

  ngOnInit(): void {
    this.charger();
    interval(60000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger(true));
  }

  charger(silent = false): void {
    if (!silent) {
      this.loading.set(true);
    }
    this.errorMsg.set('');
    forkJoin({
      pressoir: this.pressoirsApi.monPressoir(),
      previsions: this.pressoirsApi.mesPrevisions(7),
      livraisons: this.pressoirsApi.mesLivraisons(),
    }).subscribe({
      next: ({ pressoir, previsions, livraisons }) => {
        this.pressoir.set(pressoir);
        this.previsions.set(previsions);
        this.livraisonsAttendues.set(livraisons.length);
        if (!silent) {
          this.nouvelleCapaciteTotale = pressoir.capaciteTotale;
          this.nouveauStatut = pressoir.statutPressoir;
          this.commentaire = pressoir.commentaireCapacite ?? '';
        }
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
    this.chargerBilan();
  }

  choisirPeriode(p: Periode): void {
    this.periode.set(p);
    if (p !== 'PERSO') {
      this.chargerBilan();
    }
  }

  chargerBilan(): void {
    const [debut, fin] = this.bornes();
    if (debut > fin) {
      this.errorMsg.set('La date de début doit précéder la date de fin.');
      return;
    }
    this.pressoirsApi.mesPerformances(debut, fin).subscribe({
      next: (b) => this.bilan.set(b),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  /** The harvest season starts on 1 October. */
  private bornes(): [string, string] {
    const maintenant = new Date();
    switch (this.periode()) {
      case '7':
        return [dateLocale(maintenant, -6), dateLocale(maintenant)];
      case 'SAISON': {
        const annee = maintenant.getMonth() >= 9 ? maintenant.getFullYear() : maintenant.getFullYear() - 1;
        return [`${annee}-10-01`, dateLocale(maintenant)];
      }
      case 'PERSO':
        return [this.debutPerso, this.finPerso];
      default:
        return [dateLocale(maintenant, -29), dateLocale(maintenant)];
    }
  }

  actualiserCapacite(): void {
    const p = this.pressoir();
    if (!p) return;
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');
    this.pressoirsApi
      .actualiserCapacite(p.id, {
        nouvelleCapaciteTotale: Number(this.nouvelleCapaciteTotale),
        nouveauStatut: this.nouveauStatut,
        commentaire: this.commentaire.trim() || null,
      })
      .subscribe({
        next: (maj) => {
          this.saving.set(false);
          this.successMsg.set(
            `Capacité mise à jour : ${this.kg(maj.capaciteTotale)}/jour, ${this.libelleStatut(maj.statutPressoir).toLowerCase()}. ` +
              'Les responsables de collecte ont été prévenus.',
          );
          this.charger(true);
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }

  libelleStatut(s: StatutPressoir): string {
    return s === 'DISPONIBLE' ? 'Disponible' : s === 'OCCUPE' ? 'Occupé (saturé)' : 'Indisponible';
  }

  kg(v: number | null | undefined): string {
    return `${Math.round(v ?? 0).toLocaleString('fr-FR')} kg`;
  }

  jour(d: string, long = false): string {
    return new Date(`${d}T00:00:00`).toLocaleDateString('fr-FR', long
      ? { weekday: 'long', day: 'numeric', month: 'long' }
      : { weekday: 'short', day: 'numeric' });
  }

  hauteur(valeur: number, echelle: number): number {
    return Math.min(100, Math.round((valeur / echelle) * 100));
  }

  partQualite(b: BilanPressoir, q: QualiteOlives): number {
    return b.quantiteNette > 0 ? Math.round(((b.kgParQualite[q] ?? 0) * 100) / b.quantiteNette) : 0;
  }
}
