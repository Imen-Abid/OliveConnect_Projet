import { Component, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { formatApiError } from '../../../core/utils/error-utils';

/**
 * Landing page of the invitation link emailed when an administrateur creates
 * an account (/activer-compte?token=...). The person chooses their own
 * password; the account is then active and they're logged straight in.
 */
@Component({
  selector: 'app-activer-compte',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './activer-compte.component.html',
  // Same form/card styles as the registration page.
  styleUrl: '../inscription/inscription.component.css',
})
export class ActiverCompteComponent {
  readonly token: string;
  motDePasse = '';
  confirmation = '';

  readonly submitting = signal(false);
  readonly errorMsg = signal('');

  constructor(
    route: ActivatedRoute,
    private readonly authService: AuthService,
    private readonly router: Router
  ) {
    this.token = route.snapshot.queryParamMap.get('token') ?? '';
    // Someone else may still be logged in on this browser: the new account must not inherit that session.
    if (this.token && this.authService.isAuthenticated()) {
      this.authService.logout();
    }
  }

  get motsDePasseDifferents(): boolean {
    return this.confirmation.length > 0 && this.motDePasse !== this.confirmation;
  }

  activer(): void {
    if (this.motDePasse.length < 8) {
      this.errorMsg.set('Le mot de passe doit contenir au moins 8 caractères.');
      return;
    }
    if (this.motDePasse !== this.confirmation) {
      this.errorMsg.set('Les deux mots de passe ne sont pas identiques.');
      return;
    }

    this.submitting.set(true);
    this.errorMsg.set('');
    this.authService.activerCompteParInvitation(this.token, this.motDePasse).subscribe({
      next: (res) => {
        this.submitting.set(false);
        this.router.navigate([this.authService.getDefaultRouteForRole(res.role)]);
      },
      error: (err) => {
        this.submitting.set(false);
        this.errorMsg.set(formatApiError(err, "Impossible d'activer le compte."));
      },
    });
  }
}
