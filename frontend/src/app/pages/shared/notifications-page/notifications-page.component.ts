import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { interval } from 'rxjs';
import { VergersApiService } from '../../../core/services/vergers-api.service';
import { NotificationReponse } from '../../../core/models/api.models';
import { formatApiError } from '../../../core/utils/error-utils';

@Component({
  selector: 'app-notifications-page',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './notifications-page.component.html',
  styleUrl: './notifications-page.component.css',
})
export class NotificationsPageComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  readonly notifications = signal<NotificationReponse[]>([]);
  readonly nonLuesCount = signal(0);
  readonly filtre = signal<'TOUTES' | 'NON_LUES'>('TOUTES');
  readonly loading = signal(false);
  readonly errorMsg = signal('');

  constructor(private readonly vergersApi: VergersApiService) {}

  ngOnInit(): void {
    this.charger();
    interval(15000)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.charger());
  }

  charger(): void {
    this.loading.set(true);
    this.errorMsg.set('');

    const req$ =
      this.filtre() === 'NON_LUES'
        ? this.vergersApi.mesNotificationsNonLues()
        : this.vergersApi.mesNotifications();

    req$.subscribe({
      next: (list) => {
        this.notifications.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.errorMsg.set(formatApiError(err, 'Erreur lors du chargement des notifications.'));
        this.loading.set(false);
      },
    });

    this.vergersApi.compterNonLues().subscribe({
      next: (res) => this.nonLuesCount.set(res.nonLues),
      error: () => {},
    });
  }

  changerFiltre(f: 'TOUTES' | 'NON_LUES'): void {
    this.filtre.set(f);
    this.charger();
  }

  marquerLue(n: NotificationReponse): void {
    this.vergersApi.marquerNotificationLue(n.id).subscribe({
      next: () => this.charger(),
      error: (err) => this.errorMsg.set(formatApiError(err)),
    });
  }
}
