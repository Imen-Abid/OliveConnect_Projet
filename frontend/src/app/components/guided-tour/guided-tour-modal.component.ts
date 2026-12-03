import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { GuidedTourService } from '../../core/services/guided-tour.service';

@Component({
  selector: 'app-guided-tour-modal',
  standalone: true,
  imports: [CommonModule],
  template: `
    @if (tour.isOpen() && tour.currentStep(); as step) {
      <div class="tour-backdrop" (click)="tour.close()">
        <div class="tour-card glass-panel" (click)="$event.stopPropagation()">
          <div class="tour-head">
            <span class="badge-tag">VISITE GUIDÉE · ÉTAPE {{ tour.currentIndex() + 1 }} / {{ tour.steps().length }}</span>
            <button type="button" (click)="tour.close()" class="tour-close" aria-label="Fermer">✕</button>
          </div>

          <h3>{{ step.title }}</h3>
          <p class="tour-desc">{{ step.description }}</p>

          <div class="tour-tip">
            <strong>Astuce terrain :</strong> {{ step.tip }}
          </div>

          <div class="tour-dots">
            @for (s of tour.steps(); track $index) {
              <span class="tour-dot" [class.active]="$index === tour.currentIndex()"></span>
            }
          </div>

          <div class="tour-actions">
            <button type="button" (click)="tour.goToCurrentRoute()" class="btn-secondary btn-sm">
              Ouvrir cette page
            </button>
            <div class="tour-nav">
              <button type="button" (click)="tour.prev()" [disabled]="tour.currentIndex() === 0" class="btn-secondary btn-sm">
                Précédent
              </button>
              <button type="button" (click)="tour.next()" class="btn-primary btn-sm">
                {{ tour.currentIndex() + 1 === tour.steps().length ? 'Terminer' : 'Suivant' }}
              </button>
            </div>
          </div>
        </div>
      </div>
    }
  `,
  styles: [`
    .tour-backdrop {
      position: fixed;
      inset: 0;
      z-index: 2500;
      background: rgba(4, 10, 6, 0.72);
      backdrop-filter: blur(6px);
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 16px;
    }
    .tour-card {
      width: 100%;
      max-width: 500px;
      padding: 24px;
      display: flex;
      flex-direction: column;
      gap: 14px;
      border-color: rgba(120, 214, 60, 0.45);
    }
    .tour-head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
    }
    .tour-close {
      background: rgba(255, 255, 255, 0.08);
      border: 1px solid rgba(255, 255, 255, 0.16);
      color: #fff;
      width: 32px;
      height: 32px;
      border-radius: 10px;
      cursor: pointer;
    }
    .tour-card h3 {
      font-size: 1.25rem;
      font-weight: 800;
      color: #fff;
    }
    .tour-desc {
      color: var(--text-secondary);
      line-height: 1.5;
      font-size: 0.92rem;
    }
    .tour-tip {
      background: rgba(120, 214, 60, 0.12);
      border: 1px solid rgba(120, 214, 60, 0.28);
      border-radius: 12px;
      padding: 10px 14px;
      font-size: 0.84rem;
      color: #d9f8c4;
    }
    .tour-dots {
      display: flex;
      gap: 6px;
      justify-content: center;
    }
    .tour-dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: rgba(255, 255, 255, 0.2);
    }
    .tour-dot.active {
      width: 22px;
      border-radius: 999px;
      background: var(--lime-accent);
    }
    .tour-actions {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      flex-wrap: wrap;
      margin-top: 4px;
    }
    .tour-nav {
      display: flex;
      gap: 8px;
    }
  `],
})
export class GuidedTourModalComponent {
  constructor(readonly tour: GuidedTourService) {}
}
