import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { CompanyBrandingService } from '@core/services/company-branding.service';
import { NavigationService } from '@core/navigation/navigation.service';

@Component({
  selector: 'app-module-rail',
  standalone: true,
  imports: [RouterLink, NgxPermissionsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="ely-rail" aria-label="Modules de l’application" data-testid="e2e-module-rail">
      <a
        class="ely-rail__brand"
        routerLink="/modules"
        [attr.title]="branding.displayName()"
        [attr.aria-label]="branding.displayName() + ' — Accueil'"
      >
        @if (branding.logoMarkUrl(); as markUrl) {
          <img [src]="markUrl" [alt]="branding.shortName()" class="ely-rail__brand-img" />
        } @else {
          <span class="ely-rail__brand-monogram" aria-hidden="true">{{ branding.brandInitials() }}</span>
        }
      </a>

      <div class="ely-rail__items">
        <a
          class="ely-rail__item"
          routerLink="/modules"
          [class.ely-rail__item--active]="nav.isHomeActive()"
          [attr.aria-current]="nav.isHomeActive() ? 'page' : null"
          data-testid="e2e-rail-home"
        >
          <span class="material-symbols-outlined ely-rail__icon" aria-hidden="true">home</span>
          <span class="ely-rail__label">Accueil</span>
        </a>

        @for (mod of nav.visibleModules(); track mod.id) {
          <a
            class="ely-rail__item"
            [routerLink]="['/modules', mod.id]"
            [class.ely-rail__item--active]="nav.activeModule()?.id === mod.id"
            [attr.aria-current]="nav.activeModule()?.id === mod.id ? 'page' : null"
            [attr.title]="mod.label"
            [attr.data-testid]="'e2e-rail-module-' + mod.id"
          >
            <span class="material-symbols-outlined ely-rail__icon" aria-hidden="true">{{ mod.icon }}</span>
            <span class="ely-rail__label">{{ mod.shortLabel }}</span>
          </a>
        }
      </div>

      <div class="ely-rail__footer">
        <a
          *ngxPermissionsOnly="['ROLE_AI_CHAT']"
          class="ely-rail__item"
          routerLink="/ai-chat"
          [class.ely-rail__item--active]="nav.currentUrl().startsWith('/ai-chat')"
          [attr.aria-current]="nav.currentUrl().startsWith('/ai-chat') ? 'page' : null"
          title="Elykia IA"
          aria-label="Elykia IA"
        >
          <span class="material-symbols-outlined ely-rail__icon" aria-hidden="true">auto_awesome</span>
          <span class="ely-rail__label">IA</span>
        </a>

        <a
          class="ely-rail__item"
          href="user-guide/index.html"
          target="_blank"
          rel="noopener noreferrer"
          title="Guide d’utilisation"
          aria-label="Guide d’utilisation"
        >
          <span class="material-symbols-outlined ely-rail__icon" aria-hidden="true">menu_book</span>
          <span class="ely-rail__label">Guide</span>
        </a>
      </div>
    </nav>
  `,
  styles: [
    `
      .ely-rail {
        width: var(--ely-rail-width, 92px);
        height: 100vh;
        position: sticky;
        top: 0;
        background: var(--ely-nav-bg);
        border-right: 1px solid var(--ely-nav-border);
        display: flex;
        flex-direction: column;
        align-items: center;
        padding: 12px 8px;
        gap: 8px;
        box-sizing: border-box;
        font-family: var(--ely-font-sans);
        z-index: 30;
      }

      .ely-rail__brand {
        width: 48px;
        height: 48px;
        border-radius: var(--ely-radius-md);
        background: var(--ely-color-primary);
        color: var(--ely-color-on-primary);
        display: flex;
        align-items: center;
        justify-content: center;
        text-decoration: none;
        flex-shrink: 0;
        overflow: hidden;
        margin-bottom: 4px;
        box-shadow: var(--ely-shadow-sm);
      }

      .ely-rail__brand-img {
        width: 100%;
        height: 100%;
        object-fit: contain;
        background: var(--ely-surface-card);
      }

      .ely-rail__brand-monogram {
        font-family: var(--ely-font-mono);
        font-size: 16px;
        font-weight: 700;
        letter-spacing: 0.04em;
        color: var(--ely-color-on-primary);
      }

      .ely-rail__items {
        flex: 1;
        width: 100%;
        display: flex;
        flex-direction: column;
        align-items: center;
        gap: 4px;
        overflow-y: auto;
        scrollbar-width: thin;
      }

      .ely-rail__footer {
        width: 100%;
        display: flex;
        flex-direction: column;
        align-items: center;
        gap: 4px;
        padding-top: 8px;
        border-top: 1px solid var(--ely-nav-border);
      }

      .ely-rail__item {
        width: 100%;
        min-height: 54px;
        padding: 6px 4px;
        border-radius: var(--ely-radius-sm);
        display: flex;
        flex-direction: column;
        align-items: center;
        justify-content: center;
        gap: 3px;
        text-decoration: none;
        color: var(--ely-text-muted);
        transition: background 0.15s ease, color 0.15s ease;

        &:hover:not(.ely-rail__item--active) {
          background: var(--ely-nav-hover-bg);
          color: var(--ely-color-primary);
        }

        &:focus-visible {
          outline: 2px solid var(--ely-color-accent);
          outline-offset: 2px;
        }
      }

      .ely-rail__item--active {
        background: var(--ely-nav-active-bg);
        color: var(--ely-nav-active-text);
        box-shadow: var(--ely-shadow-sm);
      }

      .ely-rail__icon {
        font-size: 22px;
        line-height: 1;
      }

      .ely-rail__label {
        font-size: 11px;
        font-weight: 600;
        line-height: 1.1;
        text-align: center;
        max-width: 100%;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }

      @media (max-width: 760px) {
        .ely-rail {
          width: 100%;
          height: auto;
          position: sticky;
          top: 0;
          flex-direction: row;
          padding: 8px 10px;
          border-right: none;
          border-bottom: 1px solid var(--ely-nav-border);
          overflow-x: auto;
        }

        .ely-rail__brand {
          width: 40px;
          height: 40px;
          margin-bottom: 0;
        }

        .ely-rail__items {
          flex-direction: row;
          overflow-y: visible;
          overflow-x: auto;
        }

        .ely-rail__footer {
          width: auto;
          flex-direction: row;
          padding-top: 0;
          padding-left: 8px;
          border-top: none;
          border-left: 1px solid var(--ely-nav-border);
        }

        .ely-rail__item {
          width: auto;
          min-width: 60px;
          min-height: 44px;
          padding: 6px 10px;
        }
      }
    `,
  ],
})
export class ModuleRailComponent {
  readonly nav = inject(NavigationService);
  readonly branding = inject(CompanyBrandingService);
}
