import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import {
  PressoirReponse,
  RessourceReponse,
  StatutPressoir,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rc-pressoirs',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './pressoirs.component.html',
  styleUrl: './pressoirs.component.css',
})
export class RcPressoirsComponent implements OnInit {
  statutPressoir: StatutPressoir = 'DISPONIBLE';
  quantiteMinimale = 1000;

  readonly pressoirs = signal<PressoirReponse[]>([]);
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
      pressoirs: this.pressoirsApi.listerPressoirsParStatut(this.statutPressoir),
      bennes: this.planifApi.trouverBennesSuffisantes(this.quantiteMinimale),
      ressources: this.planifApi.listerRessourcesDisponibles(),
    }).subscribe({
      next: (res) => {
        this.pressoirs.set(res.pressoirs);
        this.bennesSuffisantes.set(res.bennes);
        this.ressourcesDispo.set(res.ressources);
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  chercherBennes(): void {
    this.planifApi.trouverBennesSuffisantes(Number(this.quantiteMinimale)).subscribe({
      next: (list) => this.bennesSuffisantes.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
