import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import {
  CapacitePressoirReponse,
  RessourceReponse,
  StatutPressoir,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';
import { dateLocale } from '../../../core/utils/ressource-utils';

@Component({
  selector: 'app-rc-pressoirs',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './pressoirs.component.html',
  styleUrl: './pressoirs.component.css',
})
export class RcPressoirsComponent implements OnInit {
  readonly statutPressoir = signal<StatutPressoir | 'TOUS'>('TOUS');
  /** RP08: the day whose remaining capacity is shown. */
  date = dateLocale(new Date());
  quantiteMinimale = 1000;

  readonly capacites = signal<CapacitePressoirReponse[]>([]);
  readonly pressoirs = computed(() =>
    this.capacites().filter((c) => this.statutPressoir() === 'TOUS' || c.pressoir.statutPressoir === this.statutPressoir()),
  );
  readonly bennesSuffisantes = signal<RessourceReponse[]>([]);
  readonly ressourcesDispo = signal<RessourceReponse[]>([]);
  readonly errorMsg = signal('');

  constructor(
    private readonly pressoirsApi: PressoirsApiService,
    private readonly planifApi: PlanificationApiService
  ) {}

  ngOnInit(): void {
    this.chargerTout();
  }

  chargerTout(): void {
    this.errorMsg.set('');
    forkJoin({
      capacites: this.pressoirsApi.capacites(this.date),
      bennes: this.planifApi.trouverBennesSuffisantes(this.quantiteMinimale),
      ressources: this.planifApi.listerRessourcesDisponibles(),
    }).subscribe({
      next: (res) => {
        this.capacites.set(res.capacites);
        this.bennesSuffisantes.set(res.bennes);
        this.ressourcesDispo.set(res.ressources);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  kg(v: number): string {
    return `${Math.round(v).toLocaleString('fr-FR')} kg`;
  }

  chercherBennes(): void {
    this.planifApi.trouverBennesSuffisantes(Number(this.quantiteMinimale)).subscribe({
      next: (list) => this.bennesSuffisantes.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
