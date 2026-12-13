import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { interval } from 'rxjs';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import {
  CalendrierTourneeReponse,
  DisponibiliteRessourceReponse,
  RessourceAffecteeSuivi,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import {
  CategorieRessource,
  LIBELLES_CATEGORIE,
  categorie,
  dateLocale,
  detailRessource,
  nomRessource,
} from '../../../core/utils/ressource-utils';

interface Jour {
  date: string;
  libelle: string;
  aujourdhui: boolean;
  tournees: CalendrierTourneeReponse[];
}

/**
 * RL06 "Consulter le calendrier des tournées" and RL08/RL09/RL10 "Affecter les
 * ouvriers / tracteurs et bennes / le matériel": the week's tournées, and for
 * the selected one the resources free on its day, to assign several at once.
 */
@Component({
  selector: 'app-rl-affectations',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './affectations.component.html',
  styleUrl: './affectations.component.css',
})
export class RlAffectationsComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);

  readonly debutSemaine = signal(lundiDe(new Date()));
  readonly tournees = signal<CalendrierTourneeReponse[]>([]);
  readonly masquerAnnulees = signal(true);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  readonly selection = signal<CalendrierTourneeReponse | null>(null);
  readonly disponibilites = signal<DisponibiliteRessourceReponse[]>([]);
  readonly choisies = signal<ReadonlySet<string>>(new Set());
  readonly categories: CategorieRessource[] = ['OUVRIER', 'TRACTEUR', 'BENNE', 'EQUIPEMENT'];
  readonly libellesCategorie = LIBELLES_CATEGORIE;
  readonly nom = nomRessource;
  readonly detail = detailRessource;

  readonly jours = computed<Jour[]>(() => {
    const aujourdhui = dateLocale(new Date());
    return Array.from({ length: 7 }, (_, i) => {
      const date = dateLocale(this.debutSemaine(), i);
      const d = new Date(date + 'T00:00:00');
      return {
        date,
        libelle: d.toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'short' }),
        aujourdhui: date === aujourdhui,
        tournees: this.tournees().filter(
          (t) => t.datePrevue === date && !(this.masquerAnnulees() && t.statutTournee === 'ANNULEE')
        ),
      };
    });
  });

  readonly titreSemaine = computed(() => {
    const fmt = (s: string) => new Date(s + 'T00:00:00').toLocaleDateString('fr-FR', { day: 'numeric', month: 'long' });
    return `Semaine du ${fmt(dateLocale(this.debutSemaine()))} au ${fmt(dateLocale(this.debutSemaine(), 6))}`;
  });

  readonly aEquiper = computed(
    () => this.tournees().filter((t) => t.statutTournee === 'PLANIFIEE' && this.alertes(t).length > 0).length
  );

  /** Free resources of the selected tournée's day, by category. */
  readonly parCategorie = computed(() => {
    const groupes = new Map<CategorieRessource, DisponibiliteRessourceReponse[]>();
    for (const c of this.categories) groupes.set(c, []);
    for (const d of this.disponibilites()) groupes.get(categorie(d.ressource))!.push(d);
    for (const liste of groupes.values()) liste.sort((a, b) => Number(b.libre) - Number(a.libre));
    return groupes;
  });

  readonly capaciteApres = computed(() => {
    const t = this.selection();
    if (!t) return 0;
    const ajoutee = this.disponibilites()
      .filter((d) => this.choisies().has(d.ressource.id) && categorie(d.ressource) === 'BENNE')
      .reduce((s, d) => s + (d.ressource.capacite || 0), 0);
    return t.capaciteBennes + ajoutee;
  });

  constructor(private readonly planifApi: PlanificationApiService) {}

  ngOnInit(): void {
    this.charger();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger(true));
  }

  changerSemaine(decalage: number): void {
    if (decalage === 0) this.debutSemaine.set(lundiDe(new Date()));
    else this.debutSemaine.set(new Date(dateLocale(this.debutSemaine(), decalage * 7) + 'T00:00:00'));
    this.selection.set(null);
    this.charger();
  }

  charger(silent = false): void {
    if (!silent) this.loading.set(true);
    this.planifApi.calendrier(dateLocale(this.debutSemaine()), dateLocale(this.debutSemaine(), 6)).subscribe({
      next: (list) => {
        this.tournees.set(list);
        this.loading.set(false);
        const sel = this.selection();
        if (sel) {
          const fresh = list.find((t) => t.id === sel.id);
          this.selection.set(fresh ?? null);
        }
      },
      error: (err) => {
        if (!silent) this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  /** What is missing to run the tournée: shown on the calendar cards. */
  alertes(t: CalendrierTourneeReponse): string[] {
    if (t.statutTournee !== 'PLANIFIEE' && t.statutTournee !== 'EN_COURS') return [];
    const a: string[] = [];
    if (t.ouvriers === 0) a.push('aucun ouvrier');
    if (t.tracteurs === 0) a.push('aucun tracteur');
    if (t.bennes === 0) a.push('aucune benne');
    else if (t.quantitePrevue && t.capaciteBennes < t.quantitePrevue) a.push('capacité des bennes insuffisante');
    return a;
  }

  modifiable(t: CalendrierTourneeReponse): boolean {
    return t.statutTournee === 'PLANIFIEE' || t.statutTournee === 'EN_COURS';
  }

  ouvrir(t: CalendrierTourneeReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.selection.set(t);
    this.choisies.set(new Set());
    this.disponibilites.set([]);
    if (this.modifiable(t)) this.chargerDisponibilites(t.datePrevue);
    setTimeout(() => document.getElementById('detail-tournee')?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }

  private chargerDisponibilites(date: string): void {
    this.planifApi.disponibiliteAu(date).subscribe({
      next: (list) => this.disponibilites.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  basculer(d: DisponibiliteRessourceReponse): void {
    if (!d.libre) return;
    const s = new Set(this.choisies());
    if (s.has(d.ressource.id)) s.delete(d.ressource.id);
    else s.add(d.ressource.id);
    this.choisies.set(s);
  }

  affecter(): void {
    const t = this.selection();
    if (!t || this.choisies().size === 0) return;
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi.affecterPlusieurs(t.id, [...this.choisies()]).subscribe({
      next: (affs) => {
        this.saving.set(false);
        this.successMsg.set(`${affs.length} ressource(s) affectée(s) à la tournée du ${formatJour(t.datePrevue)}.`);
        this.choisies.set(new Set());
        this.chargerDisponibilites(t.datePrevue);
        this.charger();
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  retirer(r: RessourceAffecteeSuivi): void {
    const t = this.selection();
    if (!t) return;
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi.libererAffectation(r.affectationId).subscribe({
      next: () => {
        this.successMsg.set(`${r.libelle} retiré(e) de la tournée.`);
        this.chargerDisponibilites(t.datePrevue);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  actif(r: RessourceAffecteeSuivi): boolean {
    return r.statutAffectation === 'PLANIFIEE' || r.statutAffectation === 'EN_COURS';
  }

  formatJour(date: string): string {
    return formatJour(date);
  }
}

function lundiDe(d: Date): Date {
  const x = new Date(d.getFullYear(), d.getMonth(), d.getDate());
  const decalage = (x.getDay() + 6) % 7;
  x.setDate(x.getDate() - decalage);
  return x;
}

function formatJour(date: string): string {
  return new Date(date + 'T00:00:00').toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
}
