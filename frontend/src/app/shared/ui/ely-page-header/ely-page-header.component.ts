import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'ely-page-header',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="ely-page-header">
      @if (surtitle() || lastUpdate()) {
        <div class="ely-page-header__top">
          @if (surtitle()) {
            <span class="ely-page-header__surtitle">{{ surtitle() }}</span>
          }
          @if (lastUpdate()) {
            <span class="ely-page-header__updated">{{ lastUpdate() }}</span>
          }
        </div>
      }

      <div class="ely-page-header__main">
        <div class="ely-page-header__title-group">
          @if (icon()) {
            <span class="material-symbols-outlined ely-page-header__icon" aria-hidden="true">
              {{ icon() }}
            </span>
          }
          <h1 class="ely-page-header__title">{{ title() }}</h1>
        </div>
        <div class="ely-page-header__actions">
          <ng-content select="[elyHeaderActions]" />
          <ng-content select="[header-actions]" />
        </div>
      </div>

      @if (subtitle()) {
        <p class="ely-page-header__subtitle">{{ subtitle() }}</p>
      }
    </section>
  `,
  styles: [
    `
      .ely-page-header {
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md);
        padding: 20px 24px;
        box-shadow: var(--ely-shadow-sm);
        display: flex;
        flex-direction: column;
        gap: 8px;
        font-family: var(--ely-font-sans);
      }

      .ely-page-header__top {
        display: flex;
        justify-content: space-between;
        align-items: center;
        flex-wrap: wrap;
        gap: 8px;
      }

      .ely-page-header__surtitle,
      .ely-page-header__updated {
        font-family: var(--ely-font-mono);
        font-size: 11px;
        font-weight: 500;
        letter-spacing: 0.1em;
        text-transform: uppercase;
        color: var(--ely-text-subtle);
      }

      .ely-page-header__main {
        display: flex;
        justify-content: space-between;
        align-items: center;
        flex-wrap: wrap;
        gap: 12px;
      }

      .ely-page-header__title-group {
        display: flex;
        align-items: center;
        gap: 10px;
        min-width: 0;
      }

      .ely-page-header__icon {
        font-size: 24px;
        color: var(--ely-color-primary);
        flex-shrink: 0;
      }

      .ely-page-header__title {
        font-size: 22px;
        font-weight: 800;
        color: var(--ely-color-primary);
        margin: 0;
        padding: 0;
        line-height: 1.15;
      }

      .ely-page-header__actions {
        display: flex;
        flex-wrap: wrap;
        align-items: center;
        gap: 8px;
      }

      .ely-page-header__subtitle {
        font-size: 13px;
        color: var(--ely-text-muted);
        margin: 0;
        line-height: 1.45;
      }
    `,
  ],
})
export class ElyPageHeaderComponent {
  readonly title = input.required<string>();
  readonly surtitle = input<string | null>(null);
  readonly subtitle = input<string | null>(null);
  readonly icon = input<string | null>(null);
  readonly lastUpdate = input<string | null>(null);
}
