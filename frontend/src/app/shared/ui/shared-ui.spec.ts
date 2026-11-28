import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, expect, it } from 'vitest';
import { buildBrandCssVariables } from '@core/utils/color-palette.util';
import {
  ElyAttentionItem,
  ElyAttentionListComponent,
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageHeaderComponent,
  ElyPanelComponent,
  ElyPillComponent,
  ElySegmentedComponent,
} from './index';

@Component({
  standalone: true,
  imports: [
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyAttentionListComponent,
    ElySegmentedComponent,
    ElyPillComponent,
    ElyPanelComponent,
    ElyDataTableComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <ely-page-header
      title="Ventes & Recouvrement"
      surtitle="Module"
      subtitle="Suivi commercial"
      icon="receipt_long"
      lastUpdate="12:00"
    />
    <ely-kpi-card label="Encaissé" value="48 600 000 F" tone="ok" subtext="Ce mois" />
    <ely-attention-list [items]="attentionItems" />
    <ely-segmented [options]="periods" [value]="period" (valueChange)="period = $event" />
    <ely-pill tone="late" [mono]="true">12</ely-pill>
    <ely-panel title="Répartition" [rows]="[{ label: 'Crédit', value: '75 %', ratio: 75 }]" />
    <ely-data-table title="Top commerciaux">
      <table class="ely-table">
        <thead><tr><th>Commercial</th><th class="ely-num">Montant</th></tr></thead>
        <tbody><tr><td>COM005</td><td class="ely-num">1 200 000 F</td></tr></tbody>
      </table>
    </ely-data-table>
    <ely-empty-state title="Aucune donnée" />
  `,
})
class KitHostComponent {
  period = 'MONTH';
  readonly periods = [
    { value: 'DAY', label: 'Aujourd’hui' },
    { value: 'MONTH', label: 'Mois' },
  ];
  readonly attentionItems: ElyAttentionItem[] = [
    { id: 'info-1', severity: 'info', title: 'Info', detail: 'Info detail', route: '/credit/list' },
    { id: 'late-1', severity: 'late', title: 'Retards', detail: '12 dossiers en retard', count: 12, route: '/credit/late' },
    { id: 'warn-1', severity: 'warn', title: 'Alerte', detail: 'Stock bas', count: 3 },
  ];
}

describe('shared/ui kit', () => {
  it('renders all components, sorts attention items by urgency, and supports full custom brand rebranding (#7a1f2b)', () => {
    TestBed.configureTestingModule({
      imports: [KitHostComponent],
      providers: [provideRouter([])],
    });

    const customVars = buildBrandCssVariables({ primaryColor: '#7a1f2b' });
    for (const [k, v] of Object.entries(customVars)) {
      document.documentElement.style.setProperty(k, v);
    }

    const fixture = TestBed.createComponent(KitHostComponent);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;

    expect(el.querySelector('.ely-page-header__title')?.textContent?.trim()).toBe('Ventes & Recouvrement');
    expect(el.querySelector('.ely-kpi-card__value')?.textContent?.trim()).toBe('48 600 000 F');

    // Attention items must be sorted: late -> warn -> info
    const titles = Array.from(el.querySelectorAll('.ely-attention__item-title')).map((n) =>
      n.textContent?.trim(),
    );
    expect(titles).toEqual(['Retards', 'Alerte', 'Info']);

    // Custom brand token is active and not legacy navy
    expect(document.documentElement.style.getPropertyValue('--ely-color-primary')).toBe('#7a1f2b');

    // Segmented button emits change
    const buttons = el.querySelectorAll<HTMLButtonElement>('.ely-segmented__btn');
    buttons[0].click();
    fixture.detectChanges();
    expect(fixture.componentInstance.period).toBe('DAY');

    document.documentElement.removeAttribute('style');
  });
});
