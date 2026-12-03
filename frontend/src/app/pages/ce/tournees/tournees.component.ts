import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, interval } from 'rxjs';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { ExportService } from '../../../core/services/export.service';
import {
  AffectationReponse,
  IncidentReponse,
  TourneeReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-ce-tournees',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './tournees.component.html',
  styleUrl: './tournees.component.css',
})
export class CeTourneesComponent implements OnInit {
  readonly tournees = signal<TourneeReponse[]>([]);
  readonly selected = signal<TourneeReponse | null>(null);
  readonly affectations = signal<AffectationReponse[]>([]);
  readonly incidents = signal<IncidentReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  quantiteReelle = 0;
  incidentDesc = '';
  incidentGravite = 'MOYENNE';
  filtreStatut = 'TOUS';
  searchText = '';
  private readonly destroyRef = inject(DestroyRef);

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
    if (!silent) {
      this.loading.set(true);
    }
    this.errorMsg.set('');
    this.planifApi.mesTournees().subscribe({
      next: (list) => {
        this.tournees.set(list);
        this.loading.set(false);
        const cur = this.selected();
        if (!silent && cur) {
          const fresh = list.find((t) => t.id === cur.id);
          if (fresh) this.selectionner(fresh);
        }
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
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

  exporterTourneesCsv(): void {
    this.exportService.downloadCsv(
      'feuille-route-tournees',
      ['ID Tournée', 'Date Prévue', 'Nb Demandes', 'Quantité (kg)', 'Statut'],
      this.filteredTournees().map((t) => [
        t.id,
        t.datePrevue,
        t.demandeIds?.length || 0,
        t.quantiteTotale,
        t.statutTournee,
      ])
    );
  }

  exporterFeuilleRoutePdf(t: TourneeReponse): void {
    const esc = (v: unknown) => this.exportService.escapeHtml(v);
    const affRows = this.affectations()
      .map(
        (a) => `<tr>
          <td>${esc(a.idAffectation)}</td>
          <td>${esc(a.ressourceId)}</td>
          <td>${esc(a.dateAffectation)}</td>
          <td>${esc(a.quantite)}</td>
          <td>${esc(a.statutAffectation)}</td>
        </tr>`
      )
      .join('');
    const incRows = this.incidents()
      .map(
        (i) => `<tr>
          <td>${esc(i.description)}</td>
          <td>${esc(i.gravite)}</td>
          <td>${esc(i.statutIncident)}</td>
        </tr>`
      )
      .join('');

    const html = `
      <div class="grid">
        <div class="box"><strong>ID Tournée</strong><span>${esc(t.id)}</span></div>
        <div class="box"><strong>Date Prévue</strong><span>${esc(t.datePrevue)}</span></div>
        <div class="box"><strong>Quantité Totale</strong><span>${esc(t.quantiteTotale)} kg</span></div>
        <div class="box"><strong>Statut</strong><span>${esc(t.statutTournee)}</span></div>
      </div>
      <h2>Ressources Affectées (${this.affectations().length})</h2>
      <table>
        <thead><tr><th>Affectation</th><th>Ressource ID</th><th>Date</th><th>Qté</th><th>Statut</th></tr></thead>
        <tbody>${affRows || '<tr><td colspan="5">Aucune ressource affectée</td></tr>'}</tbody>
      </table>
      <h2>Incidents Terrain (${this.incidents().length})</h2>
      <table>
        <thead><tr><th>Description</th><th>Gravité</th><th>Statut</th></tr></thead>
        <tbody>${incRows || '<tr><td colspan="3">Aucun incident signalé</td></tr>'}</tbody>
      </table>
    `;
    this.exportService.printPdfDocument('Feuille de Route Chef d’Équipe', `Tournée du ${t.datePrevue}`, html);
  }

  selectionner(t: TourneeReponse): void {
    this.selected.set(t);
    this.quantiteReelle = t.quantiteTotale || 0;
    forkJoin({
      affs: this.planifApi.listerAffectationsPourTournee(t.id),
      incs: this.planifApi.listerIncidentsPourTournee(t.id),
    }).subscribe({
      next: ({ affs, incs }) => {
        this.affectations.set(affs);
        this.incidents.set(incs);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  demarrer(t: TourneeReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi.demarrerTournee(t.id).subscribe({
      next: (res) => {
        this.successMsg.set(`Tournée du ${res.datePrevue} démarrée (EN_COURS).`);
        this.selected.set(res);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  enregistrerQuantite(t: TourneeReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi.enregistrerQuantite(t.id, Number(this.quantiteReelle)).subscribe({
      next: (res) => {
        this.successMsg.set(`Quantité récoltée mise à jour : ${res.quantiteTotale} kg.`);
        this.selected.set(res);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  cloturer(t: TourneeReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi.cloturerTournee(t.id).subscribe({
      next: (res) => {
        this.successMsg.set(`Tournée du ${res.datePrevue} clôturée (TERMINEE).`);
        this.selected.set(res);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  signalerIncident(t: TourneeReponse): void {
    if (!this.incidentDesc.trim()) {
      this.errorMsg.set('Veuillez décrire l’incident.');
      return;
    }
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi
      .signalerIncident({
        tourneeId: t.id,
        description: this.incidentDesc.trim(),
        gravite: this.incidentGravite,
      })
      .subscribe({
        next: (inc) => {
          this.incidentDesc = '';
          this.successMsg.set(`Incident « ${inc.description} » (${inc.gravite}) signalé.`);
          this.selectionner(t);
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  resoudreIncident(inc: IncidentReponse): void {
    const t = this.selected();
    this.planifApi.resoudreIncident(inc.id).subscribe({
      next: () => {
        this.successMsg.set(`Incident « ${inc.description} » marqué RESOLU.`);
        if (t) this.selectionner(t);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
