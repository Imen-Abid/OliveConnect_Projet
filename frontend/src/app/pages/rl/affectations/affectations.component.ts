import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PlanificationApiService } from '../../../core/services/planification-api.service';
import {
  AffectationReponse,
  RessourceReponse,
  TourneeReponse,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-rl-affectations',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './affectations.component.html',
  styleUrl: './affectations.component.css',
})
export class RlAffectationsComponent implements OnInit {
  readonly ressourcesDispo = signal<RessourceReponse[]>([]);
  readonly affectationsTournee = signal<AffectationReponse[]>([]);
  readonly tourneeDetail = signal<TourneeReponse | null>(null);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  tourneeId = '';
  ressourceId = '';
  dateAffectation = new Date(Date.now() + 86400000).toISOString().slice(0, 10);
  quantite = 1;

  constructor(private readonly planifApi: PlanificationApiService) {}

  ngOnInit(): void {
    this.chargerRessources();
  }

  chargerRessources(): void {
    this.planifApi.listerRessourcesDisponibles().subscribe({
      next: (list) => {
        this.ressourcesDispo.set(list);
        if (!this.ressourceId && list.length > 0) this.ressourceId = list[0].id;
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  chargerPourTournee(): void {
    if (!this.tourneeId.trim()) return;
    this.errorMsg.set('');
    this.planifApi.consulterTournee(this.tourneeId.trim()).subscribe({
      next: (t) => this.tourneeDetail.set(t),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
    this.planifApi.listerAffectationsPourTournee(this.tourneeId.trim()).subscribe({
      next: (list) => this.affectationsTournee.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }

  affecter(): void {
    if (!this.tourneeId.trim() || !this.ressourceId) {
      this.errorMsg.set('Veuillez renseigner tourneeId et ressourceId.');
      return;
    }
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi
      .affecter({
        tourneeId: this.tourneeId.trim(),
        ressourceId: this.ressourceId,
        dateAffectation: this.dateAffectation,
        quantite: Number(this.quantite),
      })
      .subscribe({
        next: (aff) => {
          this.successMsg.set(`Affectation ${aff.idAffectation} créée (${aff.statutAffectation}).`);
          this.chargerRessources();
          this.chargerPourTournee();
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  liberer(aff: AffectationReponse): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.planifApi.libererAffectation(aff.idAffectation).subscribe({
      next: () => {
        this.successMsg.set(`Affectation ${aff.idAffectation} libérée.`);
        this.chargerRessources();
        this.chargerPourTournee();
      },
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
