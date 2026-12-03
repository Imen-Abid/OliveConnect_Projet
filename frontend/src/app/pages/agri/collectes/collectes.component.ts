import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { forkJoin, interval } from 'rxjs';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import {
  DemandeRecolteReponse,
  StatutDemande,
  TypeRecolte,
  VergerReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-agri-collectes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './collectes.component.html',
  styleUrl: './collectes.component.css',
})
export class AgriCollectesComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  readonly demandes = signal<DemandeRecolteReponse[]>([]);
  readonly vergers = signal<VergerReponse[]>([]);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  filtreStatut: StatutDemande | 'TOUS' = 'TOUS';
  filtreType: TypeRecolte | 'TOUS' = 'TOUS';
  searchQuery = '';

  // Nouvelle demande
  showNewForm = signal(false);
  vergerId = '';
  dateSouhaitee = new Date(Date.now() + 2 * 86400000).toISOString().slice(0, 10);
  quantiteEstimee = 150;
  typeRecolte: TypeRecolte = 'PLANIFIEE';
  commentaire = '';

  // Modification
  editingDemande = signal<DemandeRecolteReponse | null>(null);
  editDateSouhaitee = '';
  editQuantite = 0;
  editCommentaire = '';

  constructor(private readonly vergersApi: VergersApiService) {}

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
      demandes: this.vergersApi.mesDemandes(),
      vergers: this.vergersApi.mesVergers(),
    }).subscribe({
      next: ({ demandes, vergers }) => {
        this.demandes.set(demandes);
        this.vergers.set(vergers);
        if (!this.vergerId && vergers.length > 0) {
          this.vergerId = vergers[0].id;
        }
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  nomVerger(id: string): string {
    return this.vergers().find((v) => v.id === id)?.nom ?? id;
  }

  demandesFiltrees(): DemandeRecolteReponse[] {
    const q = this.searchQuery.trim().toLowerCase();
    return this.demandes().filter((d) => {
      const matchStatut = this.filtreStatut === 'TOUS' || d.statutRecolte === this.filtreStatut;
      const matchType = this.filtreType === 'TOUS' || d.typeRecolte === this.filtreType;
      const nom = this.nomVerger(d.vergerId).toLowerCase();
      const matchQ = !q || nom.includes(q) || d.id.toLowerCase().includes(q) || (d.commentaire || '').toLowerCase().includes(q);
      return matchStatut && matchType && matchQ;
    });
  }

  declarer(): void {
    if (!this.vergerId) {
      this.errorMsg.set('Veuillez sélectionner un verger.');
      return;
    }
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');

    this.vergersApi
      .declarerRecolte({
        vergerId: this.vergerId,
        dateSouhaitee: this.dateSouhaitee,
        quantiteEstimee: Number(this.quantiteEstimee),
        typeRecolte: this.typeRecolte,
        commentaire: this.commentaire.trim() || undefined,
      })
      .subscribe({
        next: (created) => {
          this.saving.set(false);
          this.showNewForm.set(false);
          this.commentaire = '';
          this.successMsg.set(`Demande « ${this.nomVerger(created.vergerId)} » créée (${created.typeRecolte} · ${created.statutRecolte}).`);
          this.charger();
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }

  ouvrirModification(d: DemandeRecolteReponse): void {
    this.editingDemande.set(d);
    this.editDateSouhaitee = d.dateSouhaitee;
    this.editQuantite = d.quantiteEstimee;
    this.editCommentaire = d.commentaire ?? '';
  }

  sauvegarderModification(): void {
    const target = this.editingDemande();
    if (!target) return;
    this.saving.set(true);
    this.errorMsg.set('');
    this.successMsg.set('');

    this.vergersApi
      .modifierDemande(target.id, {
        dateSouhaitee: this.editDateSouhaitee,
        quantiteEstimee: Number(this.editQuantite),
        commentaire: this.editCommentaire.trim() || undefined,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.editingDemande.set(null);
          this.successMsg.set('Demande modifiée avec succès.');
          this.charger();
        },
        error: (err) => {
          this.saving.set(false);
          this.errorMsg.set(formatApiError(err));
        },
      });
  }

  annuler(d: DemandeRecolteReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.vergersApi.annulerDemande(d.id).subscribe({
      next: () => {
        this.successMsg.set(`Demande « ${this.nomVerger(d.vergerId)} » annulée.`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
