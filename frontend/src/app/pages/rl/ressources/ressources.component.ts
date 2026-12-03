import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import { RessourceReponse, TypeRessource } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rl-ressources',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './ressources.component.html',
  styleUrl: './ressources.component.css',
})
export class RlRessourcesComponent implements OnInit {
  typeFiltre: TypeRessource = 'MATERIEL';
  searchText = '';
  filtreStatut = 'TOUS';
  private readonly destroyRef = inject(DestroyRef);
  readonly ressources = signal<RessourceReponse[]>([]);
  readonly createTab = signal<'OUVRIER' | 'TRACTEUR' | 'BENNE' | 'EQUIPEMENT'>('OUVRIER');
  readonly loading = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  // Forms
  ouvRef = ''; ouvNom = ''; ouvPrenom = ''; ouvRole = 'Cueilleur';
  trRef = ''; trImmat = '';
  benRef = ''; benCap = 3000;
  eqRef = ''; eqType = 'Peigne vibreur';

  constructor(private readonly planifApi: PlanificationApiService) {}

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
    this.planifApi.listerRessourcesParType(this.typeFiltre).subscribe({
      next: (list) => {
        this.ressources.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  filteredRessources(): RessourceReponse[] {
    const q = this.searchText.trim().toLowerCase();
    return this.ressources().filter((r) => {
      if (this.filtreStatut !== 'TOUS' && r.statutRessource !== this.filtreStatut) return false;
      if (!q) return true;
      return (
        r.reference.toLowerCase().includes(q) ||
        (r.nom || '').toLowerCase().includes(q) ||
        (r.prenom || '').toLowerCase().includes(q) ||
        (r.immatriculation || '').toLowerCase().includes(q) ||
        (r.typeMateriel || '').toLowerCase().includes(q) ||
        r.id.toLowerCase().includes(q)
      );
    });
  }

  creerOuvrier(): void {
    this.errorMsg.set('');
    this.planifApi
      .creerOuvrier({ reference: this.ouvRef.trim(), nom: this.ouvNom.trim(), prenom: this.ouvPrenom.trim(), role: this.ouvRole.trim() })
      .subscribe({
        next: (r) => {
          this.successMsg.set(`Ouvrier ${r.reference} créé.`);
          this.ouvRef = ''; this.ouvNom = ''; this.ouvPrenom = '';
          this.typeFiltre = 'OUVRIER';
          this.charger();
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  creerTracteur(): void {
    this.errorMsg.set('');
    this.planifApi.creerTracteur({ reference: this.trRef.trim(), immatriculation: this.trImmat.trim() }).subscribe({
      next: (r) => {
        this.successMsg.set(`Tracteur ${r.reference} créé.`);
        this.trRef = ''; this.trImmat = '';
        this.typeFiltre = 'MATERIEL';
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  creerBenne(): void {
    this.errorMsg.set('');
    this.planifApi.creerBenne({ reference: this.benRef.trim(), capacite: Number(this.benCap) }).subscribe({
      next: (r) => {
        this.successMsg.set(`Benne ${r.reference} créée.`);
        this.benRef = '';
        this.typeFiltre = 'MATERIEL';
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  creerEquipement(): void {
    this.errorMsg.set('');
    this.planifApi.creerEquipement({ reference: this.eqRef.trim(), type: this.eqType.trim() }).subscribe({
      next: (r) => {
        this.successMsg.set(`Équipement ${r.reference} créé.`);
        this.eqRef = '';
        this.typeFiltre = 'MATERIEL';
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  toggleDispoOuvrier(r: RessourceReponse): void {
    const nextState = !(r.disponibilite ?? true);
    this.planifApi.mettreAJourDisponibiliteOuvrier(r.id, nextState).subscribe({
      next: () => {
        this.successMsg.set(`Disponibilité de ${r.reference} mise à jour (${nextState}).`);
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
