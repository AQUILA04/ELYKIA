import { ChangeDetectionStrategy, Component, ViewEncapsulation, input } from '@angular/core';

@Component({
  selector: 'ely-data-table',
  standalone: true,
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="ely-table-card">
      @if (title()) {
        <header class="ely-table-card__header">
          <div class="ely-table-card__heading">
            <h2 class="ely-table-card__title">{{ title() }}</h2>
            @if (subtitle()) {
              <span class="ely-table-card__subtitle">{{ subtitle() }}</span>
            }
          </div>
          <div class="ely-table-card__actions">
            <ng-content select="[elyTableActions]" />
          </div>
        </header>
      }
      <div class="ely-table-card__wrapper">
        <ng-content />
      </div>
      <ng-content select="[elyTableFooter]" />
    </section>
  `,
  styles: [
    `
      .ely-table-card {
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md);
        box-shadow: var(--ely-shadow-sm);
        overflow: hidden;
        font-family: var(--ely-font-sans);
      }

      .ely-table-card__header {
        display: flex;
        align-items: center;
        justify-content: space-between;
        flex-wrap: wrap;
        gap: 10px;
        padding: 14px 18px;
        border-bottom: 1px solid var(--ely-border);
      }

      .ely-table-card__heading {
        display: flex;
        flex-direction: column;
        gap: 2px;
      }

      .ely-table-card__title {
        margin: 0;
        font-size: 14px;
        font-weight: 700;
        color: var(--ely-color-primary);
      }

      .ely-table-card__subtitle {
        font-size: 12px;
        color: var(--ely-text-subtle);
      }

      .ely-table-card__actions {
        display: flex;
        align-items: center;
        gap: 8px;
      }

      .ely-table-card__wrapper {
        width: 100%;
        overflow-x: auto;
      }

      .ely-table-card table.ely-table {
        width: 100%;
        border-collapse: collapse;
        font-size: 13px;
        color: var(--ely-text);
      }

      .ely-table-card table.ely-table thead th {
        padding: 11px 14px;
        background: var(--ely-color-primary-surface);
        color: var(--ely-color-primary);
        font-size: 11px;
        font-weight: 700;
        text-transform: uppercase;
        letter-spacing: 0.06em;
        text-align: left;
        border-bottom: 1px solid var(--ely-border);
        white-space: nowrap;
      }

      .ely-table-card table.ely-table tbody td {
        padding: 11px 14px;
        border-bottom: 1px solid var(--ely-border);
        vertical-align: middle;
      }

      .ely-table-card table.ely-table tbody tr:last-child td {
        border-bottom: none;
      }

      .ely-table-card table.ely-table tbody tr:hover {
        background: var(--ely-color-primary-surface);
      }

      .ely-table-card table.ely-table th.ely-num,
      .ely-table-card table.ely-table td.ely-num {
        text-align: right;
        font-family: var(--ely-font-mono);
        font-variant-numeric: tabular-nums;
        white-space: nowrap;
      }
    `,
  ],
})
export class ElyDataTableComponent {
  readonly title = input<string | null>(null);
  readonly subtitle = input<string | null>(null);
}
