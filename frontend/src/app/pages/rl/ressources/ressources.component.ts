import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import {
  DisponibiliteRessourceReponse,
  ModifierRessourceRequest,
  RessourceReponse,
  UtilisationRessourceReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import {
  CategorieRessource,
  LIBELLES_CATEGORIE,
  categorie,
  dateLocale,
  detailRessource,
  estHorsService,
  nomRessource,
} from '../../../core/utils/ressource-utils';

type Panneau =
  | { mode: 'modifier'; r: RessourceReponse }
  | { mode: 'service'; r: RessourceReponse }
  | { mode: 'historique'; r: RessourceReponse };

/**
 * RL02-RL05 (ouvriers, tracteurs, bennes, matériel: ajouter, modifier,
 * consulter, suivre), RL07 (disponibilité à une date) and RL11 (signaler une
 * indisponibilité ou une remise en service).
 */
@Component({
  selector: 'app-rl-ressources',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './ressources.component.html',
  styleUrl: './ressources.component.css',
})
export class RlRessourcesComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);

  dateConsultee = dateLocale(new Date());
  readonly categorieFiltre = signal<CategorieRessource | 'TOUS'>('TOUS');
  readonly etatFiltre = signal<'TOUS' | 'LIBRES' | 'OCCUPEES' | 'HORS_SERVICE'>('TOUS');
  readonly recherche = signal('');
  readonly lignes = signal<DisponibiliteRessourceReponse[]>([]);
  readonly createTab = signal<CategorieRessource>('OUVRIER');
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  readonly categories: CategorieRessource[] = ['OUVRIER', 'TRACTEUR', 'BENNE', 'EQUIPEMENT'];
  readonly libellesCategorie = LIBELLES_CATEGORIE;
  readonly nom = nomRessource;
  readonly detail = detailRessource;
  readonly horsService = estHorsService;
  readonly categorieDe = categorie;

  readonly panneau = signal<Panneau | null>(null);
  readonly historique = signal<UtilisationRessourceReponse[]>([]);
  edition: ModifierRessourceRequest = {};
  motif = '';

  // Creation forms
  ouvRef = ''; ouvNom = ''; ouvPrenom = ''; ouvRole = 'Cueilleur';
  trRef = ''; trImmat = '';
  benRef = ''; benCap = 3000;
  eqRef = ''; eqType = 'Peigne vibreur';

  readonly filtrees = computed(() => {
    const q = this.recherche().trim().toLowerCase();
    return this.lignes().filter((l) => {
      const r = l.ressource;
      if (this.categorieFiltre() !== 'TOUS' && categorie(r) !== this.categorieFiltre()) return false;
      const hs = estHorsService(r);
      if (this.etatFiltre() === 'LIBRES' && !l.libre) return false;
      if (this.etatFiltre() === 'OCCUPEES' && (l.libre || hs)) return false;
      if (this.etatFiltre() === 'HORS_SERVICE' && !hs) return false;
      if (!q) return true;
      return [r.reference, r.nom, r.prenom, r.role, r.immatriculation, r.type, r.description]
        .some((v) => (v || '').toLowerCase().includes(q));
    });
  });

  readonly compteurs = computed(() => {
    const l = this.lignes();
    return {
      libres: l.filter((x) => x.libre).length,
      occupees: l.filter((x) => !x.libre && !estHorsService(x.ressource)).length,
      horsService: l.filter((x) => estHorsService(x.ressource)).length,
    };
  });

  constructor(private readonly planifApi: PlanificationApiService) {}

  ngOnInit(): void {
    this.charger();
    interval(30000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger(true));
  }

  charger(silent = false): void {
    if (!silent) this.loading.set(true);
    this.planifApi.disponibiliteAu(this.dateConsultee || dateLocale(new Date())).subscribe({
      next: (list) => {
        this.lignes.set(list.sort((a, b) => nomRessource(a.ressource).localeCompare(nomRessource(b.ressource))));
        this.loading.set(false);
      },
      error: (err) => {
        if (!silent) this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  formatJour(date: string): string {
    return new Date(date + 'T00:00:00').toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
  }

  // ---------- RL02-RL05: modifier ----------

  ouvrirModification(r: RessourceReponse): void {
    this.effacerMessages();
    this.edition = {
      reference: r.reference,
      description: r.description || '',
      nom: r.nom || '',
      prenom: r.prenom || '',
      role: r.role || '',
      immatriculation: r.immatriculation || '',
      capacite: r.capacite ?? undefined,
      type: r.type || '',
    };
    this.ouvrirPanneau({ mode: 'modifier', r });
  }

  enregistrerModification(r: RessourceReponse): void {
    const e = this.edition;
    const c = categorie(r);
    const req: ModifierRessourceRequest = { reference: e.reference?.trim(), description: e.description?.trim() ?? '' };
    if (c === 'OUVRIER') Object.assign(req, { nom: e.nom?.trim(), prenom: e.prenom?.trim(), role: e.role?.trim() });
    if (c === 'TRACTEUR') req.immatriculation = e.immatriculation?.trim();
    if (c === 'BENNE') req.capacite = Number(e.capacite);
    if (c === 'EQUIPEMENT') req.type = e.type?.trim();
    this.saving.set(true);
    this.planifApi.modifierRessource(r.id, req).subscribe({
      next: (maj) => {
        this.saving.set(false);
        this.panneau.set(null);
        this.successMsg.set(`${nomRessource(maj)} mis(e) à jour.`);
        this.charger();
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  // ---------- RL11: disponibilité ----------

  ouvrirService(r: RessourceReponse): void {
    this.effacerMessages();
    this.motif = '';
    this.ouvrirPanneau({ mode: 'service', r });
  }

  changerService(r: RessourceReponse, disponible: boolean): void {
    this.saving.set(true);
    this.planifApi.changerDisponibilite(r.id, disponible, this.motif.trim()).subscribe({
      next: (res) => {
        this.saving.set(false);
        this.panneau.set(null);
        const nom = nomRessource(res.ressource);
        if (disponible) {
          this.successMsg.set(`${nom} est de nouveau en service.`);
        } else if (res.tourneesImpactees.length > 0) {
          const dates = res.tourneesImpactees.map((u) => u.datePrevue || u.date).join(', ');
          this.successMsg.set(
            `${nom} est hors service. Cette ressource reste prévue sur les tournées du ${dates} : remplacez-la dans le calendrier. ` +
              "Le responsable de collecte et les chefs d'équipe concernés ont été prévenus."
          );
        } else {
          this.successMsg.set(`${nom} est hors service ; aucune tournée prévue n'est concernée.`);
        }
        this.charger();
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMsg.set(formatApiError(err));
      },
    });
  }

  // ---------- RL03: suivre ----------

  ouvrirHistorique(r: RessourceReponse): void {
    this.effacerMessages();
    this.historique.set([]);
    this.ouvrirPanneau({ mode: 'historique', r });
    this.planifApi.historiqueRessource(r.id).subscribe({
      next: (h) => this.historique.set(h),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  private ouvrirPanneau(p: Panneau): void {
    this.panneau.set(p);
    setTimeout(() => document.getElementById('panneau-ressource')?.scrollIntoView({ behavior: 'smooth', block: 'center' }));
  }

  // ---------- Création ----------

  creerOuvrier(): void {
    this.creer(
      this.planifApi.creerOuvrier({ reference: this.ouvRef.trim(), nom: this.ouvNom.trim(), prenom: this.ouvPrenom.trim(), role: this.ouvRole.trim() }),
      () => { this.ouvRef = ''; this.ouvNom = ''; this.ouvPrenom = ''; }
    );
  }

  creerTracteur(): void {
    this.creer(this.planifApi.creerTracteur({ reference: this.trRef.trim(), immatriculation: this.trImmat.trim() }), () => {
      this.trRef = ''; this.trImmat = '';
    });
  }

  creerBenne(): void {
    this.creer(this.planifApi.creerBenne({ reference: this.benRef.trim(), capacite: Number(this.benCap) }), () => {
      this.benRef = '';
    });
  }

  creerEquipement(): void {
    this.creer(this.planifApi.creerEquipement({ reference: this.eqRef.trim(), type: this.eqType.trim() }), () => {
      this.eqRef = '';
    });
  }

  private creer(action: ReturnType<PlanificationApiService['creerBenne']>, reinitialiser: () => void): void {
    this.effacerMessages();
    action.subscribe({
      next: (r) => {
        this.successMsg.set(`${nomRessource(r)} ajouté(e).`);
        reinitialiser();
        this.categorieFiltre.set(categorie(r));
        this.charger();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  private effacerMessages(): void {
    this.errorMsg.set('');
    this.successMsg.set('');
  }
}
