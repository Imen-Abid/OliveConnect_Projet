import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-error-403',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="module-page" style="max-width: 560px; margin: 40px auto;">
      <div class="content-glass-card glass-panel" style="text-align: center; align-items: center;">
        <div class="badge-tag">ERREUR 403 · ACCÈS REFUSÉ</div>
        <h2 style="font-size: 1.8rem;">Droits Insuffisants</h2>
        <p class="page-subtitle">
          Votre profil actuel (<strong>{{ authService.userRole() }}</strong>) n'est pas autorisé à accéder à cette ressource.
        </p>
        <a [routerLink]="authService.getDefaultRouteForRole()" class="btn-primary">
          Retour à mon espace
        </a>
      </div>
    </div>
  `,
})
export class Error403Component {
  constructor(readonly authService: AuthService) {}
}
