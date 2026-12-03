import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, interval } from 'rxjs';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import { ExportService } from '../../../core/services/export.service';
import {
  PressoirReponse,
  QualiteOlives,
  ReceptionReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rp-receptions',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './receptions.component.html',
  styleUrl: './receptions.component.css',
})
export class RpReceptionsComponent implements OnInit {
  readonly pressoir = signal<PressoirReponse | null>(null);
  readonly historique = signal<ReceptionReponse[]>([]);
  readonly selectedReception = signal<ReceptionReponse | null>(null);
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  // Form nouvelle réception
  showNewForm = signal(false);
  tourneeId = '';
  poidsBrut = 2700;
  poidsNet = 2500;
  qualiteGlobale: QualiteOlives = 'BONNE';
  tauxOlivesAbimees = 2.0;
  tauxImpuretes = 1.0;
  indiceMaturite = 85;
  observation = '';

  // Sous-forms sur sélection
  addPeseeBrut = 1500;
  addPeseeNet = 1400;
  editQualite: QualiteOlives = 'BONNE';
  editAbimees = 2.0;
  editImpuretes = 1.0;
  searchText = '';
  filtreStatut = 'TOUS';
  filtreQualite = 'TOUS';
  private readonly destroyRef = inject(DestroyRef);

  constructor(
    private readonly pressoirsApi: PressoirsApiService,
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
    forkJoin({
      pressoir: this.pressoirsApi.monPressoir(),
      historique: this.pressoirsApi.monHistoriqueReceptions(),
    }).subscribe({
      next: ({ pressoir, historique }) => {
        this.pressoir.set(pressoir);
        this.historique.set(historique);
        this.loading.set(false);
        const cur = this.selectedReception();
        if (!silent && cur) {
          const fresh = historique.find((r) => r.id === cur.id);
          if (fresh) this.selectionner(fresh);
        }
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  filteredHistorique(): ReceptionReponse[] {
    const q = this.searchText.trim().toLowerCase();
    return this.historique().filter((r) => {
      if (this.filtreStatut !== 'TOUS' && r.statutReception !== this.filtreStatut) return false;
      if (this.filtreQualite !== 'TOUS' && r.qualiteGlobale !== this.filtreQualite) return false;
      if (!q) return true;
      return r.id.toLowerCase().includes(q) || r.tourneeId.toLowerCase().includes(q);
    });
  }

  exporterReceptionsCsv(): void {
    this.exportService.downloadCsv(
      'receptions-pressoir',
      ['ID', 'Date', 'Tournée ID', 'Poids Brut (kg)', 'Poids Net (kg)', 'Qualité', 'Statut', 'Nb Pesées'],
      this.filteredHistorique().map((r) => [
        r.id,
        r.dateReception,
        r.tourneeId,
        r.poidsBrut,
        r.poidsNet,
        r.qualiteGlobale,
        r.statutReception,
        r.pesees?.length || 0,
      ])
    );
  }

  exporterBonReceptionPdf(r: ReceptionReponse): void {
    const esc = (v: unknown) => this.exportService.escapeHtml(v);
    const pressoirNom = this.pressoir()?.nom || 'Pressoir Coopérative';
    const peseesHtml = (r.pesees || [])
      .map(
        (p, idx) => `<tr>
          <td>#${idx + 1}</td>
          <td>${esc(p.datePesee)}</td>
          <td>${esc(p.poidsBrut)} kg</td>
          <td>${esc(p.poidsNet)} kg</td>
        </tr>`
      )
      .join('');

    const html = `
      <div class="grid">
        <div class="box"><strong>Pressoir</strong><span>${esc(pressoirNom)}</span></div>
        <div class="box"><strong>N° Réception</strong><span>${esc(r.id)}</span></div>
        <div class="box"><strong>Tournée</strong><span>${esc(r.tourneeId)}</span></div>
        <div class="box"><strong>Date Réception</strong><span>${esc(r.dateReception)}</span></div>
        <div class="box"><strong>Poids Brut / Net</strong><span>${esc(r.poidsBrut)} kg / ${esc(r.poidsNet)} kg</span></div>
        <div class="box"><strong>Qualité &amp; Statut</strong><span>${esc(r.qualiteGlobale)} · ${esc(r.statutReception)}</span></div>
      </div>
      <h2>Détail des pesées (${r.pesees?.length || 0})</h2>
      <table>
        <thead><tr><th>Pesée</th><th>Date</th><th>Poids Brut</th><th>Poids Net</th></tr></thead>
        <tbody>${peseesHtml || '<tr><td colspan="4">Pesée globale uniquement</td></tr>'}</tbody>
      </table>
    `;
    this.exportService.printPdfDocument('Bon de Réception Pressoir', pressoirNom, html);
  }

  confirmerReception(): void {
    const p = this.pressoir();
    if (!p || !this.tourneeId.trim()) {
      this.errorMsg.set('Veuillez saisir l’ID de la tournée (tourneeId).');
      return;
    }
    this.errorMsg.set('');
    this.successMsg.set('');
    this.pressoirsApi
      .confirmerReception({
        pressoirId: p.id,
        tourneeId: this.tourneeId.trim(),
        poidsBrut: Number(this.poidsBrut),
        poidsNet: Number(this.poidsNet),
        qualiteGlobale: this.qualiteGlobale,
        tauxOlivesAbimees: Number(this.tauxOlivesAbimees),
        tauxImpuretes: Number(this.tauxImpuretes),
        indiceMaturite: Number(this.indiceMaturite),
        observation: this.observation.trim() || undefined,
      })
      .subscribe({
        next: (rec) => {
          this.showNewForm.set(false);
          this.tourneeId = '';
          this.successMsg.set(`Réception confirmée pour « ${p.nom} » (${rec.poidsNet} kg net).`);
          this.charger();
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  selectionner(r: ReceptionReponse): void {
    this.selectedReception.set(r);
    this.editQualite = r.qualiteGlobale;
    this.editAbimees = r.tauxOlivesAbimees ?? 0;
    this.editImpuretes = r.tauxImpuretes ?? 0;
  }

  ajouterPesee(r: ReceptionReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.pressoirsApi
      .ajouterPesee(r.id, { poidsBrut: Number(this.addPeseeBrut), poidsNet: Number(this.addPeseeNet) })
      .subscribe({
        next: (updated) => {
          this.successMsg.set(`Pesée ajoutée (${this.addPeseeNet} kg net · Total : ${updated.poidsNet} kg).`);
          this.charger();
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  majQualite(r: ReceptionReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.pressoirsApi
      .enregistrerQualite(r.id, {
        qualiteGlobale: this.editQualite,
        tauxOlivesAbimees: Number(this.editAbimees),
        tauxImpuretes: Number(this.editImpuretes),
      })
      .subscribe({
        next: (updated) => {
          this.successMsg.set(`Qualité mise à jour (${updated.qualiteGlobale}).`);
          this.charger();
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  refuser(r: ReceptionReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.pressoirsApi.refuserReception(r.id).subscribe({
      next: () => {
        this.successMsg.set(`Réception (${r.poidsNet} kg) refusée.`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
