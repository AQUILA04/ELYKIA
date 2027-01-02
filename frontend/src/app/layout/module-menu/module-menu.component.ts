import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { NavigationService } from '@core/navigation/navigation.service';
import { ElyPillComponent, ElyPillTone } from '@shared/ui';

@Component({
  selector: 'app-module-menu',
  standalone: true,
  imports: [RouterLink, ElyPillComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (nav.activeModule(); as mod) {
      <aside
        class="ely-menu"
        [attr.aria-label]="'Fonctionnalités du module ' + mod.label"
        data-testid="e2e-module-menu"
      >
        <div class="ely-menu__header">
          <div class="ely-menu__module-title">
            <span class="material-symbols-outlined ely-menu__module-icon" aria-hidden="true">
              {{ mod.icon }}
            </span>
            <span class="ely-menu__module-name">{{ mod.label }}</span>
          </div>

          <a
            class="ely-menu__overview"
            [routerLink]="['/modules', mod.id]"
            [class.ely-menu__overview--active]="nav.currentUrl() === '/modules/' + mod.id"
            [attr.aria-current]="nav.currentUrl() === '/modules/' + mod.id ? 'page' : null"
          >
            <span class="material-symbols-outlined" aria-hidden="true">dashboard</span>
            <span>Tableau de bord</span>
          </a>
        </div>

        <nav class="ely-menu__sections" aria-label="Fonctionnalités">
          @for (section of mod.sections; track section.title) {
            <div class="ely-menu__section">
              <div class="ely-menu__section-title">{{ section.title }}</div>
              <ul class="ely-menu__list">
                @for (item of section.items; track item.id) {
                  <li>
                    <a
                      class="ely-menu__link"
                      [routerLink]="item.route"
                      [class.ely-menu__link--active]="nav.activeFeature()?.id === item.id"
                      [attr.aria-current]="nav.activeFeature()?.id === item.id ? 'page' : null"
                      [attr.data-testid]="'e2e-menu-feature-' + item.id"
                    >
                      <span class="material-symbols-outlined ely-menu__link-icon" aria-hidden="true">
                        {{ item.icon }}
                      </span>
                      <span class="ely-menu__link-label">{{ item.label }}</span>
                      @if (nav.getBadgeCount(item.badgeKey); as count) {
                        <ely-pill [tone]="badgeTone(item.badgeKey)" [mono]="true">{{ count }}</ely-pill>
                      }
                    </a>
                  </li>
                }
              </ul>
            </div>
          }
        </nav>
      </aside>
    }
  `,
  styles: [
    `
      .ely-menu {
        width: var(--ely-menu-width, 256px);
        height: 100vh;
        position: sticky;
        top: 0;
        background: var(--ely-nav-bg);
        border-left: 1px solid var(--ely-nav-border);
        display: flex;
        flex-direction: column;
        padding: 16px 14px;
        gap: 16px;
        box-sizing: border-box;
        overflow-y: auto;
        font-family: var(--ely-font-sans);
        z-index: 20;
      }

      .ely-menu__header {
        display: flex;
        flex-direction: column;
        gap: 10px;
        padding-bottom: 12px;
        border-bottom: 1px solid var(--ely-nav-border);
      }

      .ely-menu__module-title {
        display: flex;
        align-items: center;
        gap: 8px;
        color: var(--ely-color-primary);
      }

      .ely-menu__module-icon {
        font-size: 20px;
      }

      .ely-menu__module-name {
        font-size: 14px;
        font-weight: 800;
        line-height: 1.25;
      }

      .ely-menu__overview {
        display: flex;
        align-items: center;
        gap: 8px;
        min-height: 44px;
        padding: 0 12px;
        border-radius: var(--ely-radius-sm);
        text-decoration: none;
        font-size: 13px;
        font-weight: 600;
        color: var(--ely-nav-text);
        background: var(--ely-surface-page);
        transition: background 0.15s ease, color 0.15s ease;

        .material-symbols-outlined {
          font-size: 18px;
        }

        &:hover:not(.ely-menu__overview--active) {
          background: var(--ely-nav-hover-bg);
          color: var(--ely-color-primary);
        }
      }

      .ely-menu__overview--active {
        background: var(--ely-nav-active-bg);
        color: var(--ely-nav-active-text);
      }

      .ely-menu__sections {
        display: flex;
        flex-direction: column;
        gap: 16px;
      }

      .ely-menu__section {
        display: flex;
        flex-direction: column;
        gap: 4px;
      }

      .ely-menu__section-title {
        font-family: var(--ely-font-mono);
        font-size: 11px;
        font-weight: 500;
        text-transform: uppercase;
        letter-spacing: 0.08em;
        color: var(--ely-nav-text-muted);
        padding: 0 10px 4px;
      }

      .ely-menu__list {
        list-style: none;
        margin: 0;
        padding: 0;
        display: flex;
        flex-direction: column;
        gap: 2px;
      }

      .ely-menu__link {
        display: flex;
        align-items: center;
        gap: 10px;
        min-height: 44px;
        padding: 6px 10px;
        border-radius: var(--ely-radius-sm);
        text-decoration: none;
        font-size: 13px;
        font-weight: 500;
        color: var(--ely-nav-text);
        transition: background 0.15s ease, color 0.15s ease;

        &:hover:not(.ely-menu__link--active) {
          background: var(--ely-nav-hover-bg);
          color: var(--ely-color-primary);
        }

        &:focus-visible {
          outline: 2px solid var(--ely-color-accent);
          outline-offset: 2px;
        }
      }

      .ely-menu__link--active {
        background: var(--ely-nav-active-bg);
        color: var(--ely-nav-active-text);
        font-weight: 600;
      }

      .ely-menu__link-icon {
        font-size: 20px;
        flex-shrink: 0;
        color: var(--ely-text-muted);
      }

      .ely-menu__link:hover .ely-menu__link-icon,
      .ely-menu__link--active .ely-menu__link-icon {
        color: inherit;
      }

      .ely-menu__link-label {
        flex: 1;
        min-width: 0;
        overflow: hidden;
        text-overflow: ellipsis;
        white-space: nowrap;
      }

      @media (max-width: 760px) {
        .ely-menu {
          width: 100%;
          height: auto;
          position: static;
          border-left: none;
          border-bottom: 1px solid var(--ely-nav-border);
          padding: 12px;
        }

        .ely-menu__list {
          flex-direction: row;
          flex-wrap: wrap;
          gap: 6px;
        }

        .ely-menu__link {
          min-height: 40px;
          border: 1px solid var(--ely-border);
        }
      }
    `,
  ],
})
export class ModuleMenuComponent {
  readonly nav = inject(NavigationService);

  badgeTone(badgeKey?: string): ElyPillTone {
    if (!badgeKey) {
      return 'primary';
    }
    if (
      badgeKey.includes('retard') ||
      badgeKey.includes('ecart') ||
      badgeKey.includes('doublon') ||
      badgeKey.includes('dette')
    ) {
      return 'late';
    }
    return 'primary';
  }
}
