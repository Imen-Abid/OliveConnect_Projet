import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-error-404',
  standalone: true,
  imports: [CommonModule, RouterModule],
  template: `
    <div class="module-page" style="max-width: 560px; margin: 40px auto;">
      <div class="content-glass-card glass-panel" style="text-align: center; align-items: center;">
        <div class="badge-tag">ERREUR 404 · INTROUVABLE</div>
        <h2 style="font-size: 1.8rem;">Page Introuvable</h2>
        <p class="page-subtitle">La route demandée n'existe pas dans l'application OliveConnect.</p>
        <a [routerLink]="authService.getDefaultRouteForRole()" class="btn-primary">
          Retour à l'accueil
        </a>
      </div>
    </div>
  `,
})
export class Error404Component {
  constructor(readonly authService: AuthService) {}
}
