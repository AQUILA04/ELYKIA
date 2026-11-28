import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { CompanyBrandingService } from '@core/services/company-branding.service';
import { NavigationService } from '@core/navigation/navigation.service';
import {
  ElyAttentionListComponent,
  ElyEmptyStateComponent,
  ElyPageHeaderComponent,
  ElyPillComponent,
} from '@shared/ui';

@Component({
  selector: 'app-portal-home',
  standalone: true,
  imports: [
    RouterLink,
    ElyPageHeaderComponent,
    ElyAttentionListComponent,
    ElyPillComponent,
    ElyEmptyStateComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="ely-portal" data-testid="e2e-portal-home">
      <ely-page-header
        [surtitle]="branding.displayName()"
        title="Accueil · Portail des modules"
        subtitle="Sélectionnez un module métier pour ouvrir son tableau de bord et ses fonctionnalités."
        icon="apps"
      >
        <button
          elyHeaderActions
          type="button"
          class="ely-btn-primary"
          (click)="nav.refreshNavigationData()"
        >
          <span class="material-symbols-outlined" aria-hidden="true">refresh</span>
          Actualiser
        </button>
      </ely-page-header>

      <ely-attention-list [items]="nav.attentionPoints()" />

      @if (nav.visibleModules().length === 0) {
        <ely-empty-state
          icon="lock"
          title="Aucun module autorisé"
          subtitle="Votre profil ne dispose d’aucune permission active pour le moment."
        />
      } @else {
        <section class="ely-portal__grid" aria-label="Modules disponibles">
          @for (mod of nav.visibleModules(); track mod.id) {
            <a
              class="ely-portal__card"
              [routerLink]="['/modules', mod.id]"
              [attr.data-testid]="'e2e-portal-card-' + mod.id"
            >
              <div class="ely-portal__card-top">
                <span class="ely-portal__card-icon-box" aria-hidden="true">
                  <span class="material-symbols-outlined">{{ mod.icon }}</span>
                </span>
                <ely-pill tone="primary" [mono]="true">
                  {{ countFeatures(mod) }} fonctionnalités
                </ely-pill>
              </div>
              <h2 class="ely-portal__card-title">{{ mod.label }}</h2>
              <p class="ely-portal__card-desc">{{ mod.description }}</p>
              <span class="ely-portal__card-cta">
                Ouvrir le module
                <span class="material-symbols-outlined" aria-hidden="true">arrow_forward</span>
              </span>
            </a>
          }
        </section>
      }
    </div>
  `,
  styles: [
    `
      .ely-portal {
        display: flex;
        flex-direction: column;
        gap: 18px;
        font-family: var(--ely-font-sans);
      }

      .ely-btn-primary {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        min-height: 40px;
        padding: 0 16px;
        border: none;
        border-radius: var(--ely-radius-sm);
        background: var(--ely-color-primary);
        color: var(--ely-color-on-primary);
        font-family: var(--ely-font-sans);
        font-size: 13px;
        font-weight: 600;
        cursor: pointer;
        box-shadow: var(--ely-shadow-sm);

        .material-symbols-outlined {
          font-size: 18px;
        }

        &:hover {
          background: var(--ely-color-primary-hover);
        }
      }

      .ely-portal__grid {
        display: grid;
        grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
        gap: 16px;
      }

      .ely-portal__card {
        position: relative;
        overflow: hidden;
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md);
        padding: 18px 20px 18px 24px;
        box-shadow: var(--ely-shadow-sm);
        text-decoration: none;
        color: var(--ely-text);
        display: flex;
        flex-direction: column;
        gap: 10px;
        transition: transform 0.16s ease, box-shadow 0.16s ease, border-color 0.16s ease;

        &::before {
          content: '';
          position: absolute;
          left: 0;
          top: 0;
          bottom: 0;
          width: 4px;
          background: var(--ely-color-primary);
        }

        &:hover {
          transform: translateY(-2px);
          box-shadow: var(--ely-shadow-md);
          border-color: var(--ely-color-primary);
        }
      }

      .ely-portal__card-top {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 10px;
      }

      .ely-portal__card-icon-box {
        width: 40px;
        height: 40px;
        border-radius: var(--ely-radius-sm);
        background: var(--ely-color-primary-surface);
        color: var(--ely-color-primary);
        display: flex;
        align-items: center;
        justify-content: center;
      }

      .ely-portal__card-title {
        margin: 0;
        font-size: 16px;
        font-weight: 700;
        color: var(--ely-color-primary);
      }

      .ely-portal__card-desc {
        margin: 0;
        flex: 1;
        font-size: 13px;
        color: var(--ely-text-muted);
        line-height: 1.45;
      }

      .ely-portal__card-cta {
        display: inline-flex;
        align-items: center;
        gap: 4px;
        font-size: 12px;
        font-weight: 700;
        color: var(--ely-color-primary);

        .material-symbols-outlined {
          font-size: 16px;
        }
      }
    `,
  ],
})
export class PortalHomeComponent {
  readonly nav = inject(NavigationService);
  readonly branding = inject(CompanyBrandingService);

  countFeatures(mod: { sections: readonly { items: readonly unknown[] }[] }): number {
    return mod.sections.reduce((sum, s) => sum + s.items.length, 0);
  }
}
