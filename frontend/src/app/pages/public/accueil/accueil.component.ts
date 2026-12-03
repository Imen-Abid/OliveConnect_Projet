import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { HealthService } from '../../../core/health.service';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-accueil',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './accueil.component.html',
  styleUrl: './accueil.component.css',
})
export class AccueilComponent implements OnInit {
  readonly backendStatus = signal<'checking' | 'up' | 'down'>('checking');
  readonly publicVergersCount = signal<number | null>(null);

  constructor(
    private readonly healthService: HealthService,
    private readonly vergersApi: VergersApiService,
    readonly authService: AuthService
  ) {}

  ngOnInit(): void {
    this.healthService.check().subscribe({
      next: (h) => this.backendStatus.set(h.status === 'UP' ? 'up' : 'down'),
      error: () => this.backendStatus.set('down'),
    });

    // Public search centered on Sfax (10.76, 34.74) within 250km
    this.vergersApi.rechercherParProximite(10.76, 34.74, 250).subscribe({
      next: (list) => this.publicVergersCount.set(list.length),
      error: () => this.publicVergersCount.set(null),
    });
  }
}
