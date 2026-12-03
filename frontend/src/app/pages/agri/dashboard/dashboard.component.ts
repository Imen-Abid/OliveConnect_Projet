import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { forkJoin } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { DemandeRecolteReponse, VergerReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-agri-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css',
})
export class AgriDashboardComponent implements OnInit {
  readonly vergers = signal<VergerReponse[]>([]);
  readonly demandes = signal<DemandeRecolteReponse[]>([]);
  readonly nonLues = signal(0);
  readonly loading = signal(false);
  readonly errorMsg = signal('');

  constructor(
    readonly authService: AuthService,
    private readonly vergersApi: VergersApiService
  ) {}

  ngOnInit(): void {
    this.charger();
  }

  charger(): void {
    this.loading.set(true);
    this.errorMsg.set('');
    forkJoin({
      vergers: this.vergersApi.mesVergers(),
      demandes: this.vergersApi.mesDemandes(),
      notifs: this.vergersApi.compterNonLues(),
    }).subscribe({
      next: ({ vergers, demandes, notifs }) => {
        this.vergers.set(vergers);
        this.demandes.set(demandes);
        this.nonLues.set(notifs.nonLues);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err));
        this.loading.set(false);
      },
    });
  }

  countDemandesByStatut(statut: string): number {
    return this.demandes().filter((d) => d.statutRecolte === statut).length;
  }
}
