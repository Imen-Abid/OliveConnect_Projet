import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { catchError, forkJoin, interval, of } from 'rxjs';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import {
  AffectationReponse,
  CapacitePressoirReponse,
  ChefEquipeReponse,
  DemandeRecolteReponse,
  IncidentReponse,
  RessourceReponse,
  StatutCollecte,
  StatutTournee,
  SuiviTourneeReponse,
  TourneeReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

type ModeFormulaire = 'creation' | 'modification';

/**
 * RC09 Planifier les collectes, RC10 Constituer les tournées, RC12 (demander des
 * ressources à la logistique), RC13 Consulter l'avancement, RC15 Gérer les urgences
 * (réorganiser ou annuler une tournée planifiée).
 */
@Component({
  selector: 'app-rc-tournees',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './tournees.component.html',
  styleUrl: './tournees.component.css',
})
export class RcTourneesComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);

  readonly statut = signal<StatutTournee>('PLANIFIEE');
  readonly searchText = signal('');
  readonly tournees = signal<TourneeReponse[]>([]);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  // ---- Formulaire création / modification (RC09, RC10, RC15) ----
  readonly mode = signal<ModeFormulaire | null>(null);
  private tourneeEditeeId: string | null = null;
  readonly chefs = signal<ChefEquipeReponse[]>([]);
  /** Demandes proposées : validées non planifiées (+ celles de la tournée modifiée). */
  readonly demandesProposees = signal<DemandeRecolteReponse[]>([]);
  readonly selection = signal<ReadonlySet<string>>(new Set());
  readonly chargementDemandes = signal(false);
  chefEquipeId = '';
  datePrevue = demain();
  /** RP02/RP08: destination pressoir, with what each one can still take on datePrevue. */
  pressoirId = '';
  readonly capacites = signal<CapacitePressoirReponse[]>([]);
  readonly nomsPressoirs = signal<Record<string, string>>({});
  /** The edited tournée's own load, counted in its pressoir's day: given back when shown. */
  private chargeInitiale: { pressoirId: string; date: string; quantite: number } | null = null;
  readonly aujourdhui = dateLocale(0);

  readonly quantiteSelection = computed(() =>
    this.demandesProposees()
      .filter((d) => this.selection().has(d.id))
      .reduce((total, d) => total + (d.quantiteEstimee || 0), 0)
  );
  readonly urgentesSelection = computed(
    () => this.demandesProposees().filter((d) => this.selection().has(d.id) && d.typeRecolte === 'URGENTE').length
  );

  // ---- Détail (RC12, RC13, RC15) ----
  readonly selectedTournee = signal<TourneeReponse | null>(null);
  readonly demandesTournee = signal<DemandeRecolteReponse[]>([]);
  /** CE06/CE08 as seen by the RC (RC13): progress verger by verger and the chef's journal. */
  readonly suivi = signal<SuiviTourneeReponse | null>(null);
  readonly affectations = signal<AffectationReponse[]>([]);
  readonly incidents = signal<IncidentReponse[]>([]);
  private readonly ressources = signal<Map<string, RessourceReponse>>(new Map());
  readonly action = signal<'annuler' | 'ressources' | null>(null);
  motifAnnulation = '';
  messageRessources = '';

  readonly filteredTournees = computed(() => {
    const q = this.searchText().trim().toLowerCase();
    if (!q) return this.tournees();
    return this.tournees().filter(
      (t) =>
        t.id.toLowerCase().includes(q) ||
        (t.chefEquipeNom || '').toLowerCase().includes(q) ||
        t.datePrevue.toLowerCase().includes(q)
    );
  });

  constructor(
    private readonly planifApi: PlanificationApiService,
    private readonly vergersApi: VergersApiService,
    private readonly pressoirsApi: PressoirsApiService
  ) {}

  ngOnInit(): void {
    this.charger();
    this.planifApi.listerChefsEquipe().subscribe({ next: (c) => this.chefs.set(c), error: () => this.chefs.set([]) });
    this.chargerCapacites();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger(true));
  }

  changerStatut(statut: StatutTournee): void {
    this.statut.set(statut);
    this.charger();
  }

  charger(silent = false): void {
    if (!silent) this.loading.set(true);
    this.planifApi.listerTourneesParStatut(this.statut()).subscribe({
      next: (list) => {
        this.tournees.set([...list].sort((a, b) => a.datePrevue.localeCompare(b.datePrevue)));
        this.loading.set(false);
      },
      error: (err) => {
        if (!silent) this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  // ---------- Création / modification ----------

  ouvrirCreation(): void {
    this.effacerMessages();
    this.tourneeEditeeId = null;
    this.chefEquipeId = this.chefs()[0]?.id ?? '';
    this.datePrevue = demain();
    this.pressoirId = '';
    this.chargeInitiale = null;
    this.chargerCapacites();
    this.selection.set(new Set());
    this.demandesProposees.set([]);
    this.chargementDemandes.set(true);
    this.mode.set('creation');
    this.vergersApi.listerDemandesAPlanifier().subscribe({
      next: (list) => {
        this.demandesProposees.set(list);
        this.chargementDemandes.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.chargementDemandes.set(false);
      },
    });
  }

  ouvrirModification(t: TourneeReponse): void {
    this.effacerMessages();
    this.tourneeEditeeId = t.id;
    this.chefEquipeId = t.chefEquipeId;
    this.datePrevue = t.datePrevue;
    this.pressoirId = t.pressoirId ?? '';
    this.chargeInitiale = t.pressoirId
      ? { pressoirId: t.pressoirId, date: t.datePrevue, quantite: t.quantiteEstimee ?? t.quantiteTotale ?? 0 }
      : null;
    this.chargerCapacites();
    // Empty the list first: ticks made on a stale list would be overwritten by the answer.
    this.demandesProposees.set([]);
    this.selection.set(new Set());
    this.chargementDemandes.set(true);
    this.mode.set('modification');
    forkJoin({
      actuelles: this.planifApi.demandesDeLaTournee(t.id),
      libres: this.vergersApi.listerDemandesAPlanifier(),
    }).subscribe({
      next: ({ actuelles, libres }) => {
        // Current demandes first (ticked), then the ones still to plan.
        this.demandesProposees.set([...actuelles, ...libres]);
        this.selection.set(new Set(actuelles.map((d) => d.id)));
        this.chargementDemandes.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.chargementDemandes.set(false);
      },
    });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  /** RP08: every pressoir's capacity on the planned day; also gives the pressoir names for the list. */
  chargerCapacites(): void {
    this.pressoirsApi.capacites(this.datePrevue || undefined).subscribe({
      next: (c) => {
        this.capacites.set(c);
        this.nomsPressoirs.set(Object.fromEntries(c.map((x) => [x.pressoir.id, x.pressoir.nom])));
      },
      error: () => this.capacites.set([]),
    });
  }

  /** What the pressoir can still take that day, the edited tournée's own load given back. */
  disponible(c: CapacitePressoirReponse): number {
    const i = this.chargeInitiale;
    const rendu = i && i.pressoirId === c.pressoir.id && i.date === this.datePrevue ? i.quantite : 0;
    return c.jour.ferme ? 0 : Math.max(0, Math.min(c.jour.capacite, c.jour.disponible + rendu));
  }

  /** Warning shown (not blocking) when the selection exceeds the chosen pressoir's remaining capacity. */
  alerteCapacite(): string {
    const c = this.capacites().find((x) => x.pressoir.id === this.pressoirId);
    if (!c) return '';
    const dispo = this.disponible(c);
    const qte = this.quantiteSelection();
    return qte > dispo
      ? `${c.pressoir.nom} ne peut plus recevoir que ${this.kg(dispo)} ce jour-là (sélection : ${this.kg(qte)}).`
      : '';
  }

  kg(v: number): string {
    return `${Math.round(v).toLocaleString('fr-FR')} kg`;
  }

  commentairePressoir(): string {
    return this.capacites().find((x) => x.pressoir.id === this.pressoirId)?.pressoir.commentaireCapacite ?? '';
  }

  fermerFormulaire(): void {
    this.mode.set(null);
    this.tourneeEditeeId = null;
  }

  basculer(id: string): void {
    const s = new Set(this.selection());
    if (s.has(id)) s.delete(id);
    else s.add(id);
    this.selection.set(s);
  }

  enregistrer(): void {
    const demandeIds = this.demandesProposees().map((d) => d.id).filter((id) => this.selection().has(id));
    if (!this.chefEquipeId || demandeIds.length === 0) {
      this.errorMsg.set("Choisissez un chef d'équipe et au moins une demande.");
      return;
    }
    if (!this.datePrevue || this.datePrevue < this.aujourdhui) {
      this.errorMsg.set('La date prévue ne peut pas être dans le passé.');
      return;
    }
    if (!this.pressoirId) {
      this.errorMsg.set('Choisissez le pressoir où les olives seront livrées.');
      return;
    }
    const req = { chefEquipeId: this.chefEquipeId, datePrevue: this.datePrevue, demandeIds, pressoirId: this.pressoirId };
    const modification = this.mode() === 'modification' && this.tourneeEditeeId;
    this.saving.set(true);
    this.effacerMessages();
    (modification ? this.planifApi.modifierTournee(this.tourneeEditeeId!, req) : this.planifApi.planifierTournee(req)).subscribe({
      next: (t) => {
        this.saving.set(false);
        this.fermerFormulaire();
        this.successMsg.set(
          `Tournée du ${t.datePrevue} ${modification ? 'modifiée' : 'planifiée'} : ${t.demandeIds.length} collecte(s), ${t.quantiteTotale} kg. ` +
            "Le chef d'équipe, les agriculteurs et la logistique ont été prévenus."
        );
        this.statut.set('PLANIFIEE');
        this.charger();
        if (modification && this.selectedTournee()?.id === t.id) this.voirDetails(t);
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  // ---------- Détail ----------

  voirDetails(t: TourneeReponse): void {
    this.errorMsg.set('');
    this.action.set(null);
    forkJoin({
      detail: this.planifApi.consulterTournee(t.id),
      demandes: this.planifApi.demandesDeLaTournee(t.id),
      suivi: this.planifApi.suiviTournee(t.id).pipe(catchError(() => of(null))),
      affs: this.planifApi.listerAffectationsPourTournee(t.id),
      incidents: this.planifApi.listerIncidentsPourTournee(t.id).pipe(catchError(() => of([] as IncidentReponse[]))),
      ouvriers: this.planifApi.listerRessourcesParType('OUVRIER').pipe(catchError(() => of([] as RessourceReponse[]))),
      materiel: this.planifApi.listerRessourcesParType('MATERIEL').pipe(catchError(() => of([] as RessourceReponse[]))),
    }).subscribe({
      next: ({ detail, demandes, suivi, affs, incidents, ouvriers, materiel }) => {
        this.suivi.set(suivi);
        this.selectedTournee.set({ ...detail, chefEquipeNom: t.chefEquipeNom ?? this.nomChef(detail.chefEquipeId) });
        this.demandesTournee.set(demandes);
        this.affectations.set(affs);
        this.incidents.set(incidents);
        this.ressources.set(new Map([...ouvriers, ...materiel].map((r) => [r.id, r])));
        setTimeout(() => document.getElementById('detail-tournee')?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  libelleRessource(id: string): string {
    const r = this.ressources().get(id);
    if (!r) return id;
    if (r.typeRessource === 'OUVRIER') return `Ouvrier ${[r.prenom, r.nom].filter(Boolean).join(' ')}`.trim();
    const type = r.typeMateriel === 'BENNE' ? 'Benne' : r.typeMateriel === 'TRACTEUR' ? 'Tracteur' : 'Équipement';
    const detail = r.typeMateriel === 'BENNE' && r.capacite ? ` (${r.capacite} kg)` : r.immatriculation ? ` (${r.immatriculation})` : '';
    return `${type} ${r.reference}${detail}`;
  }

  nomChef(id: string): string {
    const c = this.chefs().find((x) => x.id === id);
    return c ? `${c.prenom} ${c.nom}` : id;
  }

  libelleCollecte(s: StatutCollecte): string {
    return { A_FAIRE: 'À faire', EN_COURS: 'En cours', TERMINEE: 'Terminée', NON_REALISEE: 'Non réalisée' }[s];
  }

  classeCollecte(s: StatutCollecte): string {
    return { A_FAIRE: 'planifiee', EN_COURS: 'en_cours', TERMINEE: 'terminee', NON_REALISEE: 'annulee' }[s];
  }

  /** Collected vs planned, for a tournée in progress or finished. */
  avancement(t: TourneeReponse): number | null {
    const prevue = t.quantiteEstimee;
    if (!prevue || (t.statutTournee !== 'EN_COURS' && t.statutTournee !== 'TERMINEE')) return null;
    return Math.round((t.quantiteTotale / prevue) * 100);
  }

  ouvrirAction(a: 'annuler' | 'ressources'): void {
    this.effacerMessages();
    this.motifAnnulation = '';
    this.messageRessources = '';
    this.action.set(this.action() === a ? null : a);
  }

  confirmerAnnulation(t: TourneeReponse): void {
    this.saving.set(true);
    this.planifApi.annulerTournee(t.id, this.motifAnnulation.trim()).subscribe({
      next: () => {
        this.saving.set(false);
        this.action.set(null);
        this.selectedTournee.set(null);
        this.successMsg.set(
          `Tournée du ${t.datePrevue} annulée : ses demandes sont de nouveau à planifier et ses ressources sont libérées.`
        );
        this.charger();
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  envoyerDemandeRessources(t: TourneeReponse): void {
    if (!this.messageRessources.trim()) {
      this.errorMsg.set('Précisez les ressources demandées.');
      return;
    }
    this.saving.set(true);
    this.planifApi.demanderRessources(t.id, this.messageRessources.trim()).subscribe({
      next: (r) => {
        this.saving.set(false);
        this.action.set(null);
        this.successMsg.set(`Demande envoyée à ${r.responsablesNotifies} responsable(s) logistique.`);
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  private effacerMessages(): void {
    this.errorMsg.set('');
    this.successMsg.set('');
  }
}

function demain(): string {
  return dateLocale(1);
}

/** yyyy-MM-dd in the user's time zone (toISOString() would give the UTC date, a day off around midnight). */
function dateLocale(decalageJours: number): string {
  const d = new Date();
  d.setDate(d.getDate() + decalageJours);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
