import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, interval } from 'rxjs';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import { ExportService } from '../../../core/services/export.service';
import {
  CollecteLivraison,
  LivraisonReponse,
  PeseeVergerRequest,
  PressoirReponse,
  QualiteOlives,
  ReceptionReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { dateLocale } from '../../../core/utils/ressource-utils';

/** One weighing line of the reception form: a verger, or the whole benne (demandeId null). */
interface LignePesee {
  demandeId: string | null;
  libelle: string;
  detail: string;
  brut: number | null;
  net: number | null;
}

@Component({
  selector: 'app-rp-receptions',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './receptions.component.html',
  styleUrl: './receptions.component.css',
})
export class RpReceptionsComponent implements OnInit {
  readonly pressoir = signal<PressoirReponse | null>(null);
  readonly livraisons = signal<LivraisonReponse[]>([]);
  readonly historique = signal<ReceptionReponse[]>([]);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  // RP03-RP06: reception of the selected delivery.
  readonly enReception = signal<LivraisonReponse | null>(null);
  readonly parVerger = signal(true);
  readonly lignes = signal<LignePesee[]>([]);
  qualiteGlobale: QualiteOlives = 'BONNE';
  tauxOlivesAbimees: number | null = null;
  tauxImpuretes: number | null = null;
  indiceMaturite: number | null = null;
  observation = '';

  // RP07: history filters.
  debut = dateLocale(new Date(), -29);
  fin = dateLocale(new Date());
  readonly filtreStatut = signal('TOUS');
  readonly filtreQualite = signal('TOUS');
  readonly recherche = signal('');

  // Detail of a reception.
  readonly selection = signal<ReceptionReponse | null>(null);
  peseeBrut: number | null = null;
  peseeNet: number | null = null;
  peseeDemande = '';
  editQualite: QualiteOlives = 'BONNE';
  editAbimees: number | null = null;
  editImpuretes: number | null = null;
  motifRefus = '';

  readonly libellesQualite: Record<QualiteOlives, string> = { BONNE: 'Bonne', MOYENNE: 'Moyenne', INSUFFISANTE: 'Insuffisante' };

  readonly totaux = computed(() => {
    const l = this.lignes();
    return {
      brut: l.reduce((s, x) => s + (Number(x.brut) || 0), 0),
      net: l.reduce((s, x) => s + (Number(x.net) || 0), 0),
    };
  });

  readonly historiqueFiltre = computed(() => {
    const q = this.recherche().trim().toLowerCase();
    return this.historique().filter((r) => {
      if (this.filtreStatut() !== 'TOUS' && r.statutReception !== this.filtreStatut()) return false;
      if (this.filtreQualite() !== 'TOUS' && r.qualiteGlobale !== this.filtreQualite()) return false;
      if (!q) return true;
      const texte = [r.chefEquipeNom, r.datePrevue, ...(r.collectes ?? []).flatMap((c) => [c.vergerNom, c.agriculteurNom])]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      return texte.includes(q);
    });
  });

  private readonly destroyRef = inject(DestroyRef);

  constructor(
    private readonly pressoirsApi: PressoirsApiService,
    private readonly exportService: ExportService,
  ) {}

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
    forkJoin({
      pressoir: this.pressoirsApi.monPressoir(),
      livraisons: this.pressoirsApi.mesLivraisons(),
      historique: this.pressoirsApi.monHistoriqueReceptions(this.debut, this.fin),
    }).subscribe({
      next: ({ pressoir, livraisons, historique }) => {
        this.pressoir.set(pressoir);
        this.livraisons.set(livraisons);
        this.historique.set(historique);
        const cur = this.selection();
        if (cur) {
          this.selection.set(historique.find((r) => r.id === cur.id) ?? null);
        }
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  chargerHistorique(): void {
    if (this.debut && this.fin && this.debut > this.fin) {
      this.errorMsg.set('La date de début doit précéder la date de fin.');
      return;
    }
    this.errorMsg.set('');
    this.pressoirsApi.monHistoriqueReceptions(this.debut, this.fin).subscribe({
      next: (h) => this.historique.set(h),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  // ---- RP02 / RP03 ----

  collectesLivrees(l: LivraisonReponse): CollecteLivraison[] {
    return l.collectes.filter((c) => c.statut !== 'NON_REALISEE');
  }

  ouvrirReception(l: LivraisonReponse): void {
    this.enReception.set(l);
    this.errorMsg.set('');
    this.successMsg.set('');
    this.parVerger.set(this.collectesLivrees(l).length > 1);
    this.preparerLignes(l);
    this.qualiteGlobale = 'BONNE';
    this.tauxOlivesAbimees = null;
    this.tauxImpuretes = null;
    this.indiceMaturite = null;
    this.observation = '';
    setTimeout(() => document.getElementById('form-reception')?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }

  changerMode(parVerger: boolean): void {
    this.parVerger.set(parVerger);
    const l = this.enReception();
    if (l) this.preparerLignes(l);
  }

  private preparerLignes(l: LivraisonReponse): void {
    if (this.parVerger()) {
      this.lignes.set(
        this.collectesLivrees(l).map((c) => ({
          demandeId: c.demandeId,
          libelle: c.vergerNom,
          detail:
            `${c.agriculteurNom ?? 'Agriculteur inconnu'} · ` +
            (c.quantiteRecoltee != null ? `récolté ${this.kg(c.quantiteRecoltee)}` : `estimé ${this.kg(c.quantiteEstimee)}`),
          brut: null,
          net: null,
        })),
      );
    } else {
      this.lignes.set([
        { demandeId: null, libelle: 'Livraison complète', detail: `annoncé ${this.kg(l.quantiteAnnoncee)}`, brut: null, net: null },
      ]);
    }
  }

  majLigne(i: number, champ: 'brut' | 'net', valeur: number | null): void {
    this.lignes.update((l) => l.map((x, j) => (j === i ? { ...x, [champ]: valeur } : x)));
  }

  ecart(net: number, annonce: number | null | undefined): string {
    if (!annonce) return '—';
    const e = ((net - annonce) * 100) / annonce;
    return `${e > 0 ? '+' : ''}${e.toFixed(1)} %`;
  }

  confirmerReception(): void {
    const p = this.pressoir();
    const l = this.enReception();
    if (!p || !l) return;
    const saisies = this.lignes().filter((x) => x.brut != null || x.net != null);
    if (saisies.length === 0) {
      this.errorMsg.set('Saisissez au moins une pesée (poids brut et net).');
      return;
    }
    for (const x of saisies) {
      if (!x.brut || !x.net || x.brut <= 0 || x.net <= 0) {
        this.errorMsg.set(`${x.libelle} : saisissez un poids brut et un poids net positifs.`);
        return;
      }
      if (Number(x.net) > Number(x.brut)) {
        this.errorMsg.set(`${x.libelle} : le poids net ne peut pas dépasser le poids brut.`);
        return;
      }
    }
    const taux: [number | null, string][] = [
      [this.tauxOlivesAbimees, 'olives abîmées'],
      [this.tauxImpuretes, 'impuretés'],
    ];
    for (const [t, nom] of taux) {
      if (t != null && (t < 0 || t > 100)) {
        this.errorMsg.set(`Le taux d'${nom} doit être compris entre 0 et 100 %.`);
        return;
      }
    }
    const pesees: PeseeVergerRequest[] = saisies.map((x) => ({
      demandeId: x.demandeId,
      poidsBrut: Number(x.brut),
      poidsNet: Number(x.net),
    }));
    this.saving.set(true);
    this.errorMsg.set('');
    this.pressoirsApi
      .confirmerReception({
        pressoirId: p.id,
        tourneeId: l.tourneeId,
        pesees,
        qualiteGlobale: this.qualiteGlobale,
        tauxOlivesAbimees: this.tauxOlivesAbimees,
        tauxImpuretes: this.tauxImpuretes,
        indiceMaturite: this.indiceMaturite,
        observation: this.observation.trim() || undefined,
      })
      .subscribe({
        next: (rec) => {
          this.saving.set(false);
          this.enReception.set(null);
          this.successMsg.set(
            `Livraison du ${this.jour(l.datePrevue)} réceptionnée : ${this.kg(rec.poidsNet)} nets ` +
              `(${this.ecart(rec.poidsNet, rec.quantiteAnnoncee)} par rapport à l'annoncé). ` +
              'Les agriculteurs et le responsable de collecte ont été prévenus.',
          );
          this.charger(true);
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }

  // ---- RP07 detail ----

  selectionner(r: ReceptionReponse): void {
    this.selection.set(r);
    this.editQualite = r.qualiteGlobale;
    this.editAbimees = r.tauxOlivesAbimees ?? null;
    this.editImpuretes = r.tauxImpuretes ?? null;
    this.peseeBrut = null;
    this.peseeNet = null;
    this.peseeDemande = '';
    this.motifRefus = '';
    setTimeout(() => document.getElementById('detail-reception')?.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }

  nomVerger(r: ReceptionReponse, demandeId?: string | null): string {
    if (!demandeId) return 'Benne complète';
    return r.collectes?.find((c) => c.demandeId === demandeId)?.vergerNom ?? 'Verger';
  }

  vergers(r: ReceptionReponse): string {
    return (
      (r.collectes ?? [])
        .filter((c) => c.statut !== 'NON_REALISEE')
        .map((c) => c.vergerNom)
        .join(', ') || '—'
    );
  }

  ajouterPesee(r: ReceptionReponse): void {
    if (!this.peseeBrut || !this.peseeNet || this.peseeBrut <= 0 || this.peseeNet <= 0 || this.peseeNet > this.peseeBrut) {
      this.errorMsg.set('Saisissez un poids brut et un poids net positifs, le net ne dépassant pas le brut.');
      return;
    }
    this.errorMsg.set('');
    this.pressoirsApi
      .ajouterPesee(r.id, { poidsBrut: Number(this.peseeBrut), poidsNet: Number(this.peseeNet), demandeId: this.peseeDemande || null })
      .subscribe({
        next: (maj) => {
          this.successMsg.set(`Pesée ajoutée : total ${this.kg(maj.poidsNet)} nets.`);
          this.charger(true);
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  majQualite(r: ReceptionReponse): void {
    this.errorMsg.set('');
    this.pressoirsApi
      .enregistrerQualite(r.id, {
        qualiteGlobale: this.editQualite,
        tauxOlivesAbimees: this.editAbimees,
        tauxImpuretes: this.editImpuretes,
      })
      .subscribe({
        next: (maj) => {
          this.successMsg.set(`Qualité corrigée : ${this.libellesQualite[maj.qualiteGlobale]}.`);
          this.charger(true);
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  refuser(r: ReceptionReponse): void {
    if (!this.motifRefus.trim()) {
      this.errorMsg.set('Indiquez le motif du refus : il est transmis aux agriculteurs et au responsable de collecte.');
      return;
    }
    this.errorMsg.set('');
    this.pressoirsApi.refuserReception(r.id, this.motifRefus.trim()).subscribe({
      next: () => {
        this.successMsg.set('Livraison refusée ; les personnes concernées ont été prévenues.');
        this.charger(true);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  // ---- Exports ----

  exporterReceptionsCsv(): void {
    this.exportService.downloadCsv(
      'receptions-pressoir',
      [
        'Date réception', 'Tournée du', "Chef d'équipe", 'Vergers', 'Agriculteurs', 'Annoncé (kg)', 'Brut (kg)', 'Net (kg)',
        'Qualité', 'Abîmées (%)', 'Impuretés (%)', 'Statut', 'Motif refus',
      ],
      this.historiqueFiltre().map((r) => [
        r.dateReception,
        r.datePrevue ?? '',
        r.chefEquipeNom ?? '',
        this.vergers(r),
        [...new Set((r.collectes ?? []).map((c) => c.agriculteurNom).filter(Boolean))].join(', '),
        r.quantiteAnnoncee ?? '',
        r.poidsBrut,
        r.poidsNet,
        r.qualiteGlobale,
        r.tauxOlivesAbimees ?? '',
        r.tauxImpuretes ?? '',
        r.statutReception,
        r.motifRefus ?? '',
      ]),
    );
  }

  exporterBonReceptionPdf(r: ReceptionReponse): void {
    const esc = (v: unknown) => this.exportService.escapeHtml(v);
    const pressoirNom = this.pressoir()?.nom || 'Pressoir';
    const vergersHtml = (r.collectes ?? [])
      .filter((c) => c.statut !== 'NON_REALISEE')
      .map(
        (c) =>
          `<tr><td>${esc(c.vergerNom)}</td><td>${esc(c.agriculteurNom ?? '')}</td>` +
          `<td>${esc(c.quantiteRecoltee ?? c.quantiteEstimee ?? '')} kg</td><td>${c.poidsNet != null ? esc(c.poidsNet) + ' kg' : '—'}</td></tr>`,
      )
      .join('');
    const peseesHtml = (r.pesees || [])
      .map(
        (p, i) =>
          `<tr><td>#${i + 1}</td><td>${esc(this.nomVerger(r, p.demandeId))}</td>` +
          `<td>${esc(new Date(p.datePesee).toLocaleString('fr-FR'))}</td><td>${esc(p.poidsBrut)} kg</td><td>${esc(p.poidsNet)} kg</td></tr>`,
      )
      .join('');
    const html = `
      <div class="grid">
        <div class="box"><strong>Pressoir</strong><span>${esc(pressoirNom)}</span></div>
        <div class="box"><strong>Date de réception</strong><span>${esc(new Date(r.dateReception).toLocaleString('fr-FR'))}</span></div>
        <div class="box"><strong>Tournée</strong><span>${esc(r.datePrevue ?? '')} · ${esc(r.chefEquipeNom ?? '')}</span></div>
        <div class="box"><strong>Poids brut / net</strong><span>${esc(r.poidsBrut)} kg / ${esc(r.poidsNet)} kg</span></div>
        <div class="box"><strong>Qualité</strong><span>${esc(this.libellesQualite[r.qualiteGlobale])} · abîmées ${esc(r.tauxOlivesAbimees ?? '—')} % · impuretés ${esc(r.tauxImpuretes ?? '—')} %</span></div>
        <div class="box"><strong>Statut</strong><span>${esc(r.statutReception)}${r.motifRefus ? ' — ' + esc(r.motifRefus) : ''}</span></div>
      </div>
      <h2>Vergers livrés</h2>
      <table><thead><tr><th>Verger</th><th>Agriculteur</th><th>Récolté</th><th>Pesé (net)</th></tr></thead>
      <tbody>${vergersHtml || '<tr><td colspan="4">—</td></tr>'}</tbody></table>
      <h2>Pesées (${r.pesees?.length || 0})</h2>
      <table><thead><tr><th>Pesée</th><th>Verger</th><th>Date</th><th>Brut</th><th>Net</th></tr></thead>
      <tbody>${peseesHtml}</tbody></table>`;
    this.exportService.printPdfDocument('Bon de réception', pressoirNom, html);
  }

  kg(v: number | null | undefined): string {
    return v == null ? '—' : `${Math.round(v).toLocaleString('fr-FR')} kg`;
  }

  jour(d: string | null | undefined): string {
    return d ? new Date(`${d}T00:00:00`).toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' }) : '—';
  }
}
