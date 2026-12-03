import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { forkJoin, interval } from 'rxjs';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import { ExportService } from '../../../core/services/export.service';
import {
  AlerteReponse,
  DemandeRecolteReponse,
  PressoirReponse,
  RessourceReponse,
  TourneeReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rc-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
})
export class RcDashboardComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  readonly demandesAttente = signal<DemandeRecolteReponse[]>([]);
  readonly alertesNouvelles = signal<AlerteReponse[]>([]);
  readonly tourneesPlanifiees = signal<TourneeReponse[]>([]);
  readonly tourneesEnCours = signal<TourneeReponse[]>([]);
  readonly pressoirsDispo = signal<PressoirReponse[]>([]);
  readonly ressourcesDispo = signal<RessourceReponse[]>([]);
  readonly loading = signal(false);
  readonly errorMsg = signal('');

  constructor(
    private readonly vergersApi: VergersApiService,
    private readonly planifApi: PlanificationApiService,
    private readonly pressoirsApi: PressoirsApiService,
    private readonly exportService: ExportService
  ) {}

  ngOnInit(): void {
    this.charger();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger());
  }

  charger(): void {
    this.loading.set(true);
    this.errorMsg.set('');
    forkJoin({
      demandes: this.vergersApi.listerDemandesEnAttente(),
      alertes: this.vergersApi.listerAlertesNouvelles(),
      planifiees: this.planifApi.listerTourneesParStatut('PLANIFIEE'),
      enCours: this.planifApi.listerTourneesParStatut('EN_COURS'),
      pressoirs: this.pressoirsApi.listerPressoirsParStatut('DISPONIBLE'),
      ressources: this.planifApi.listerRessourcesDisponibles(),
    }).subscribe({
      next: (res) => {
        this.demandesAttente.set(res.demandes);
        this.alertesNouvelles.set(res.alertes);
        this.tourneesPlanifiees.set(res.planifiees);
        this.tourneesEnCours.set(res.enCours);
        this.pressoirsDispo.set(res.pressoirs);
        this.ressourcesDispo.set(res.ressources);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  exporterBilanCsv(): void {
    this.exportService.downloadCsv(
      'bilan-campagne-oliveconnect',
      ['Indicateur', 'Valeur'],
      [
        ['Demandes en attente', this.demandesAttente().length],
        ['Alertes nouvelles', this.alertesNouvelles().length],
        ['Tournées planifiées', this.tourneesPlanifiees().length],
        ['Tournées en cours', this.tourneesEnCours().length],
        ['Ressources disponibles', this.ressourcesDispo().length],
        ['Pressoirs disponibles', this.pressoirsDispo().length],
      ]
    );
  }

  exporterBilanPdf(): void {
    const esc = (v: unknown) => this.exportService.escapeHtml(v);
    const demandesRows = this.demandesAttente()
      .map(
        (d) => `<tr>
          <td>${esc(d.id)}</td>
          <td>${esc(d.typeRecolte)}</td>
          <td>${esc(d.dateSouhaitee)}</td>
          <td>${esc(d.quantiteEstimee)} kg</td>
          <td>${esc(d.statutRecolte)}</td>
        </tr>`
      )
      .join('');

    const html = `
      <div class="grid">
        <div class="box"><strong>Demandes en Attente</strong><span>${this.demandesAttente().length}</span></div>
        <div class="box"><strong>Alertes Nouvelles</strong><span>${this.alertesNouvelles().length}</span></div>
        <div class="box"><strong>Tournées Planifiées / En Cours</strong><span>${this.tourneesPlanifiees().length} / ${this.tourneesEnCours().length}</span></div>
        <div class="box"><strong>Ressources / Pressoirs Dispos</strong><span>${this.ressourcesDispo().length} / ${this.pressoirsDispo().length}</span></div>
      </div>
      <h2>Demandes de récolte en attente (${this.demandesAttente().length})</h2>
      <table>
        <thead><tr><th>ID</th><th>Type</th><th>Date souhaitée</th><th>Quantité estimée</th><th>Statut</th></tr></thead>
        <tbody>${demandesRows || '<tr><td colspan="5">Aucune demande en attente</td></tr>'}</tbody>
      </table>
    `;
    this.exportService.printPdfDocument('Bilan de Campagne', 'Synthèse opérationnelle des collectes', html);
  }
}
