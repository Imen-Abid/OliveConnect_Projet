import { Component, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { GuidedTourService } from '../../core/services/guided-tour.service';
import { formatApiError } from '../../core/utils/error-utils';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.css',
})
export class LoginComponent {
  email = 'karim.mansour@oliveconnect.tn';
  motDePasse = 'password123';
  errorMessage = signal<string | null>(null);
  isLoading = signal(false);

  constructor(
    private readonly authService: AuthService,
    private readonly guidedTour: GuidedTourService,
    private readonly router: Router
  ) {
    const notice = sessionStorage.getItem('oliveconnect_auth_notice');
    if (notice) {
      this.errorMessage.set(notice);
      sessionStorage.removeItem('oliveconnect_auth_notice');
    }
  }

  onSubmit(): void {
    if (!this.email.trim() || !this.motDePasse.trim()) {
      this.errorMessage.set('Veuillez renseigner votre email et mot de passe.');
      return;
    }

    this.isLoading.set(true);
    this.errorMessage.set(null);

    this.authService.login(this.email.trim(), this.motDePasse).subscribe({
      next: (res) => {
        this.isLoading.set(false);
        this.router.navigate([this.authService.getDefaultRouteForRole(res.role)]);
        this.guidedTour.maybeOfferOnFirstLogin(res.utilisateurId);
      },
      error: (err) => {
        this.isLoading.set(false);
        this.errorMessage.set(formatApiError(err, 'Email ou mot de passe incorrect.'));
      },
    });
  }
}
