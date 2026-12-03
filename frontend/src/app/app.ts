import { Component, HostListener, OnDestroy, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { HealthService } from './core/health.service';
import { SidebarComponent } from './components/sidebar/sidebar.component';
import { GuidedTourModalComponent } from './components/guided-tour/guided-tour-modal.component';
import { UiStateService } from './core/services/ui-state.service';
import { ToastService } from './core/services/toast.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, SidebarComponent, GuidedTourModalComponent],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App implements OnInit, OnDestroy {
  readonly backendStatus = signal<'checking' | 'up' | 'down'>('checking');
  readonly isOnline = signal<boolean>(typeof navigator !== 'undefined' ? navigator.onLine : true);
  readonly lastSyncAt = signal<string>('');
  readonly hideSidebar = signal(false);
  private healthTimer: ReturnType<typeof setInterval> | null = null;

  constructor(
    readonly healthService: HealthService,
    readonly uiService: UiStateService,
    readonly toastService: ToastService,
    private readonly router: Router
  ) {
    this.updateSidebarVisibility(this.router.url);
    this.router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe((e) => this.updateSidebarVisibility(e.urlAfterRedirects));
  }

  ngOnInit(): void {
    this.checkHealth();
    this.healthTimer = setInterval(() => this.checkHealth(), 15000);
  }

  ngOnDestroy(): void {
    if (this.healthTimer) clearInterval(this.healthTimer);
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    const target = event.target as HTMLElement | null;
    if (!target) return;
    const copyEl = target.closest('.id-chip, .copyable') as HTMLElement | null;
    if (!copyEl) return;

    const text = (copyEl.dataset['copy'] || copyEl.textContent || '').trim();
    if (!text) return;

    if (navigator.clipboard?.writeText) {
      navigator.clipboard.writeText(text).then(
        () => this.toastService.show(`Copié : ${text}`),
        () => {}
      );
    }
  }

  @HostListener('window:online')
  onOnline(): void {
    this.isOnline.set(true);
    this.checkHealth();
  }

  @HostListener('window:offline')
  onOffline(): void {
    this.isOnline.set(false);
    this.backendStatus.set('down');
  }

  manualRefresh(): void {
    this.checkHealth();
    const currentUrl = this.router.url;
    this.router.navigateByUrl('/aide', { skipLocationChange: true }).then(() => {
      this.router.navigateByUrl(currentUrl);
      this.toastService.show('Vue actualisée');
    });
  }

  private updateSidebarVisibility(url: string): void {
    const cleanUrl = url.split('?')[0];
    this.hideSidebar.set(cleanUrl === '/login');
  }

  private checkHealth(): void {
    if (!this.isOnline()) {
      this.backendStatus.set('down');
      return;
    }
    this.healthService.check().subscribe({
      next: (health) => {
        this.backendStatus.set(health.status === 'UP' ? 'up' : 'down');
        this.lastSyncAt.set(new Date().toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit', second: '2-digit' }));
      },
      error: () => this.backendStatus.set('down'),
    });
  }
}
