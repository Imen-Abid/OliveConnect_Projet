import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { PressoirsApiService } from '../../../core/services/pressoirs-api.service';
import {
  PressoirReponse,
  ReceptionReponse,
  StatutReception,
} from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-admin-pressoirs',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './pressoirs.component.html',
  styleUrl: './pressoirs.component.css',
})
export class AdminPressoirsComponent implements OnInit {
  statutReception: StatutReception = 'CONFIRMEE';
  readonly receptions = signal<ReceptionReponse[]>([]);
  readonly pressoirsCrees = signal<PressoirReponse[]>([]);
  readonly errorMsg = signal('');
  readonly successMsg = signal('');

  nom = '';
  location = 'Sfax';
  adresse = '';
  capaciteTotale = 25000;
  responsableId = '6b0e1626a4d7981a27066462'; // Hedi Ben Salah

  constructor(private readonly pressoirsApi: PressoirsApiService) {}

  ngOnInit(): void {
    this.chargerReceptions();
  }

  creerPressoir(): void {
    this.errorMsg.set('');
    this.successMsg.set('');
    this.pressoirsApi
      .creerPressoir({
        nom: this.nom.trim(),
        location: this.location.trim(),
        adresse: this.adresse.trim(),
        capaciteTotale: Number(this.capaciteTotale),
        responsableId: this.responsableId.trim(),
      })
      .subscribe({
        next: (p) => {
          this.pressoirsCrees.update((list) => [p, ...list]);
          this.nom = ''; this.adresse = '';
          this.successMsg.set(`Pressoir « ${p.nom} » créé à ${p.location}.`);
        },
        error: (err) => this.errorMsg.set(formatApiError(err)),
      });
  }

  chargerReceptions(): void {
    this.errorMsg.set('');
    this.pressoirsApi.listerReceptionsParStatut(this.statutReception).subscribe({
      next: (list) => this.receptions.set(list),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
