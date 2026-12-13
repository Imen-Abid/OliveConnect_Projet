import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Observable, catchError, forkJoin, interval, of } from 'rxjs';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { ExportService } from '../../../core/services/export.service';
import {
  CollecteSuivi,
  IncidentReponse,
  StatutCollecte,
  SuiviTourneeReponse,
  TourneeReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { MapMarkerItem, OliveMapComponent } from '../../../components/olive-map/olive-map.component';

type FormulaireCollecte = { demandeId: string; mode: 'terminer' | 'non-realisee' };

const LIBELLES_COLLECTE: Record<StatutCollecte, string> = {
  A_FAIRE: 'À faire',
  EN_COURS: 'En cours',
  TERMINEE: 'Terminée',
  NON_REALISEE: 'Non réalisée',
};

/**
 * Chef d'équipe: CE02 (tournées affectées), CE03/CE04 (vergers à récolter et
 * leurs caractéristiques, ressources), CE05 (démarrer), CE06/CE07/CE08 (avancement,
 * quantité et statut verger par verger), CE09 (incidents), CE10 (clôturer).
 */
@Component({
  selector: 'app-ce-tournees',
  standalone: true,
  imports: [CommonModule, FormsModule, OliveMapComponent],
  templateUrl: './tournees.component.html',
  styleUrl: './tournees.component.css',
})
export class CeTourneesComponent implements OnInit {
  readonly tournees = signal<TourneeReponse[]>([]);
  readonly selected = signal<TourneeReponse | null>(null);
  readonly suivi = signal<SuiviTourneeReponse | null>(null);
  readonly incidents = signal<IncidentReponse[]>([]);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  /** The verger whose "terminer" / "non réalisée" form is open. */
  readonly formulaire = signal<FormulaireCollecte | null>(null);
  readonly confirmationCloture = signal(false);
  quantiteSaisie: number | null = null;
  commentaireSaisi = '';
  motifSaisi = '';
  messageAvancement = '';

  incidentDesc = '';
  incidentGravite = 'MOYENNE';
  filtreStatut = 'TOUS';
  searchText = '';
  private readonly destroyRef = inject(DestroyRef);

  readonly restantes = computed(
    () => this.suivi()?.collectes.filter((c) => c.statut === 'A_FAIRE' || c.statut === 'EN_COURS') ?? []
  );

  readonly progression = computed(() => {
    const s = this.suivi();
    if (!s || s.collectesTotal === 0) return 0;
    return Math.round(((s.collectesTerminees + s.collectesNonRealisees) / s.collectesTotal) * 100);
  });

  readonly marqueurs = computed<MapMarkerItem[]>(() =>
    (this.suivi()?.collectes ?? [])
      .filter((c) => c.longitude != null && c.latitude != null)
      .map((c, i) => ({
        id: c.demandeId,
        title: `${i + 1}. ${c.vergerNom || 'Verger'}`,
        subtitle: this.libelleCollecte(c.statut),
        details: [
          c.agriculteurNom ? `Agriculteur : ${c.agriculteurNom}` : '',
          c.agriculteurTelephone ? `Tél. : ${c.agriculteurTelephone}` : '',
          c.quantiteEstimee != null ? `Estimé : ${c.quantiteEstimee} kg` : '',
        ].filter(Boolean),
        longitude: c.longitude!,
        latitude: c.latitude!,
        tone: c.statut === 'TERMINEE' ? 'green' : c.statut === 'EN_COURS' ? 'amber' : c.statut === 'NON_REALISEE' ? 'red' : 'blue',
      }))
  );

  readonly centreCarte = computed(() => {
    const m = this.marqueurs();
    if (m.length === 0) return null;
    return {
      lat: m.reduce((t, x) => t + x.latitude, 0) / m.length,
      lng: m.reduce((t, x) => t + x.longitude, 0) / m.length,
    };
  });

  constructor(
    private readonly planifApi: PlanificationApiService,
    private readonly exportService: ExportService
  ) {}

  ngOnInit(): void {
    this.charger();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger(true));
  }

  charger(silent = false): void {
    if (!silent) this.loading.set(true);
    this.planifApi.mesTournees().subscribe({
      next: (list) => {
        this.tournees.set([...list].sort((a, b) => a.datePrevue.localeCompare(b.datePrevue)));
        this.loading.set(false);
        const cur = this.selected();
        const fresh = cur ? list.find((t) => t.id === cur.id) : null;
        // Silent refresh: don't reload the detail while the chef is typing in a form.
        if (fresh && (!silent || (!this.formulaire() && !this.confirmationCloture()))) {
          this.selected.set(fresh);
          this.chargerSuivi(fresh.id);
        }
      },
      error: (err) => {
        if (!silent) this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  filteredTournees(): TourneeReponse[] {
    const q = this.searchText.trim().toLowerCase();
    return this.tournees().filter((t) => {
      if (this.filtreStatut !== 'TOUS' && t.statutTournee !== this.filtreStatut) return false;
      if (!q) return true;
      return t.id.toLowerCase().includes(q) || t.datePrevue.toLowerCase().includes(q);
    });
  }

  selectionner(t: TourneeReponse): void {
    this.selected.set(t);
    this.suivi.set(null);
    this.formulaire.set(null);
    this.confirmationCloture.set(false);
    this.chargerSuivi(t.id, true);
  }

  private chargerSuivi(id: string, defiler = false): void {
    forkJoin({
      suivi: this.planifApi.suiviTournee(id),
      incidents: this.planifApi.listerIncidentsPourTournee(id).pipe(catchError(() => of([] as IncidentReponse[]))),
    }).subscribe({
      next: ({ suivi, incidents }) => {
        if (this.selected()?.id !== id) return;
        this.suivi.set(suivi);
        this.incidents.set(incidents);
        if (defiler) {
          setTimeout(() => document.getElementById('detail-tournee')?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
        }
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  libelleCollecte(s: StatutCollecte): string {
    return LIBELLES_COLLECTE[s];
  }

  /** CSS class reusing the global status pills. */
  classeCollecte(s: StatutCollecte): string {
    return { A_FAIRE: 'planifiee', EN_COURS: 'en_cours', TERMINEE: 'terminee', NON_REALISEE: 'annulee' }[s];
  }

  lienCarte(c: CollecteSuivi): string {
    return `https://www.openstreetmap.org/?mlat=${c.latitude}&mlon=${c.longitude}#map=16/${c.latitude}/${c.longitude}`;
  }

  // ---------- Tournée ----------

  demarrer(t: TourneeReponse): void {
    this.executer(this.planifApi.demarrerTournee(t.id), `Tournée du ${t.datePrevue} démarrée. Commencez par le premier verger.`);
  }

  demanderCloture(): void {
    if (this.restantes().length > 0) {
      this.confirmationCloture.set(true);
      return;
    }
    this.cloturer();
  }

  cloturer(): void {
    const t = this.selected();
    if (!t) return;
    this.confirmationCloture.set(false);
    this.executer(this.planifApi.cloturerTournee(t.id), `Tournée du ${t.datePrevue} clôturée.`);
  }

  // ---------- Vergers (CE06/CE07/CE08) ----------

  commencer(c: CollecteSuivi): void {
    const t = this.selected();
    if (!t) return;
    this.executerSuivi(this.planifApi.commencerCollecte(t.id, c.demandeId), `Récolte commencée sur « ${c.vergerNom} ».`);
  }

  ouvrirFormulaire(c: CollecteSuivi, mode: FormulaireCollecte['mode']): void {
    this.effacerMessages();
    this.quantiteSaisie = c.quantiteRecoltee ?? c.quantiteEstimee ?? null;
    this.commentaireSaisi = c.statut === 'TERMINEE' ? c.commentaire || '' : '';
    this.motifSaisi = '';
    this.formulaire.set({ demandeId: c.demandeId, mode });
  }

  validerTerminer(c: CollecteSuivi): void {
    const t = this.selected();
    if (!t) return;
    const q = Number(this.quantiteSaisie);
    if (this.quantiteSaisie == null || isNaN(q) || q < 0) {
      this.errorMsg.set('Saisissez la quantité récoltée sur ce verger (0 ou plus).');
      return;
    }
    const correction = c.statut === 'TERMINEE';
    this.executerSuivi(
      this.planifApi.terminerCollecte(t.id, c.demandeId, q, this.commentaireSaisi.trim()),
      correction ? `Quantité corrigée pour « ${c.vergerNom} » : ${q} kg.` : `« ${c.vergerNom} » terminé : ${q} kg. L'agriculteur a été prévenu.`
    );
  }

  validerNonRealisee(c: CollecteSuivi): void {
    const t = this.selected();
    if (!t) return;
    if (!this.motifSaisi.trim()) {
      this.errorMsg.set('Indiquez pourquoi ce verger ne peut pas être récolté.');
      return;
    }
    this.executerSuivi(
      this.planifApi.collecteNonRealisee(t.id, c.demandeId, this.motifSaisi.trim()),
      `« ${c.vergerNom} » déclaré non réalisé : le responsable de collecte va le replanifier.`
    );
  }

  envoyerAvancement(): void {
    const t = this.selected();
    if (!t || !this.messageAvancement.trim()) {
      this.errorMsg.set("Écrivez d'abord votre message d'avancement.");
      return;
    }
    this.saving.set(true);
    this.effacerMessages();
    this.planifApi.envoyerPointAvancement(t.id, this.messageAvancement.trim()).subscribe({
      next: (r) => {
        this.saving.set(false);
        this.messageAvancement = '';
        this.successMsg.set(`Point d'avancement envoyé à ${r.responsablesNotifies} responsable(s) de collecte.`);
        this.chargerSuivi(t.id);
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  // ---------- Incidents (CE09) ----------

  signalerIncident(t: TourneeReponse): void {
    if (!this.incidentDesc.trim()) {
      this.errorMsg.set('Veuillez décrire l’incident.');
      return;
    }
    this.effacerMessages();
    this.planifApi
      .signalerIncident({ tourneeId: t.id, description: this.incidentDesc.trim(), gravite: this.incidentGravite })
      .subscribe({
        next: (inc) => {
          this.incidentDesc = '';
          this.successMsg.set(`Incident « ${inc.description} » (${inc.gravite}) signalé.`);
          this.chargerSuivi(t.id);
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  resoudreIncident(inc: IncidentReponse): void {
    const t = this.selected();
    this.planifApi.resoudreIncident(inc.id).subscribe({
      next: () => {
        this.successMsg.set(`Incident « ${inc.description} » marqué RESOLU.`);
        if (t) this.chargerSuivi(t.id);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  // ---------- Exports ----------

  exporterTourneesCsv(): void {
    this.exportService.downloadCsv(
      'feuille-route-tournees',
      ['ID Tournée', 'Date Prévue', 'Nb Demandes', 'Quantité (kg)', 'Statut'],
      this.filteredTournees().map((t) => [t.id, t.datePrevue, t.demandeIds?.length || 0, t.quantiteTotale, t.statutTournee])
    );
  }

  /** Printable route sheet: vergers in order with contacts and location, resources, incidents. */
  exporterFeuilleRoutePdf(): void {
    const s = this.suivi();
    if (!s) return;
    const esc = (v: unknown) => this.exportService.escapeHtml(v);
    const vergers = s.collectes
      .map(
        (c, i) => `<tr>
          <td>${i + 1}</td>
          <td><strong>${esc(c.vergerNom)}</strong><br>${esc(c.superficie ?? '—')} ha${c.latitude != null ? ` · ${esc(c.latitude)}, ${esc(c.longitude)}` : ''}</td>
          <td>${esc(c.agriculteurNom ?? '—')}<br>${esc(c.agriculteurTelephone ?? '')}<br>${esc(c.agriculteurAdresse ?? '')}</td>
          <td>${esc(c.typeRecolte ?? '')}</td>
          <td>${esc(c.quantiteEstimee ?? '—')} kg</td>
          <td>${esc(c.quantiteRecoltee != null ? c.quantiteRecoltee + ' kg' : '')}</td>
          <td>${esc(this.libelleCollecte(c.statut))}</td>
        </tr>`
      )
      .join('');
    const ressources = s.ressources
      .map((r) => `<tr><td>${esc(r.libelle)}</td><td>${esc(r.dateAffectation)}</td><td>${esc(r.statutAffectation)}</td></tr>`)
      .join('');
    const incidents = this.incidents()
      .map((i) => `<tr><td>${esc(i.description)}</td><td>${esc(i.gravite)}</td><td>${esc(i.statutIncident)}</td></tr>`)
      .join('');
    const html = `
      <div class="grid">
        <div class="box"><strong>Date prévue</strong><span>${esc(s.datePrevue)}</span></div>
        <div class="box"><strong>Vergers</strong><span>${esc(s.collectesTotal)}</span></div>
        <div class="box"><strong>Quantité prévue</strong><span>${esc(s.quantiteEstimee ?? '—')} kg</span></div>
        <div class="box"><strong>Statut</strong><span>${esc(s.statutTournee)}</span></div>
      </div>
      <h2>Vergers à récolter (${s.collectesTotal})</h2>
      <table>
        <thead><tr><th>#</th><th>Verger</th><th>Agriculteur</th><th>Type</th><th>Estimé</th><th>Récolté</th><th>Statut</th></tr></thead>
        <tbody>${vergers}</tbody>
      </table>
      <h2>Ressources affectées (${s.ressources.length})</h2>
      <table>
        <thead><tr><th>Ressource</th><th>Date</th><th>Statut</th></tr></thead>
        <tbody>${ressources || '<tr><td colspan="3">Aucune ressource affectée</td></tr>'}</tbody>
      </table>
      <h2>Incidents terrain (${this.incidents().length})</h2>
      <table>
        <thead><tr><th>Description</th><th>Gravité</th><th>Statut</th></tr></thead>
        <tbody>${incidents || '<tr><td colspan="3">Aucun incident signalé</td></tr>'}</tbody>
      </table>
    `;
    this.exportService.printPdfDocument('Feuille de Route Chef d’Équipe', `Tournée du ${s.datePrevue}`, html);
  }

  // ---------- Helpers ----------

  private executer(action: Observable<TourneeReponse>, succes: string): void {
    this.saving.set(true);
    this.effacerMessages();
    action.subscribe({
      next: (res) => {
        this.saving.set(false);
        this.successMsg.set(succes);
        this.selected.set(res);
        this.charger();
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  private executerSuivi(action: Observable<SuiviTourneeReponse>, succes: string): void {
    this.saving.set(true);
    this.effacerMessages();
    action.subscribe({
      next: (suivi) => {
        this.saving.set(false);
        this.formulaire.set(null);
        this.suivi.set(suivi);
        this.successMsg.set(succes);
        this.charger(true);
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
