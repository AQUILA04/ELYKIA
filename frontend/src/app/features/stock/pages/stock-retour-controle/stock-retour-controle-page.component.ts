import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyKpiCardComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  InspectLineInput,
  ReturnDetail,
  ReturnLine,
  ReturnStats,
  StockReturnControlService,
} from '../../services/stock-return-control.service';
import { switchMap } from 'rxjs';
import { STOCK_V2_PAGE_STYLES } from '../../utils/stock-v2-page.styles';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

export interface ControlLine extends ReturnLine {
  good: number;
  damaged: number;
  expired: number;
  missing: number;
  note: string;
}

type Field = 'good' | 'damaged' | 'expired' | 'missing';

/** Ligne dont la ventilation ne tombe pas juste (bon + abîmé + périmé + manquant ≠ déclaré). */
export function unbalancedLine(lines: Pick<ControlLine, Field | 'quantity' | 'articleName'>[]): string | null {
  const bad = lines.find((l) => l.good + l.damaged + l.expired + l.missing !== l.quantity);
  return bad ? bad.articleName : null;
}

/** Totaux et effet attendu de la validation (encadré « Effet à la validation » de la maquette 08). */
export function controlTotals(lines: Pick<ControlLine, Field | 'quantity' | 'unitPurchaseCost'>[]) {
  return lines.reduce(
    (t, l) => ({
      declared: t.declared + l.quantity,
      good: t.good + l.good,
      damaged: t.damaged + l.damaged,
      expired: t.expired + l.expired,
      missing: t.missing + l.missing,
      missingValue: t.missingValue + l.missing * (l.unitPurchaseCost || 0),
    }),
    { declared: 0, good: 0, damaged: 0, expired: 0, missing: 0, missingValue: 0 },
  );
}

export function inspectPayload(lines: Pick<ControlLine, Field | 'itemId' | 'note'>[]): InspectLineInput[] {
  return lines.map((l) => ({
    itemId: l.itemId,
    good: l.good,
    damaged: l.damaged,
    expired: l.expired,
    missing: l.missing,
    note: l.note?.trim() || null,
  }));
}

@Component({
  selector: 'app-stock-retour-controle-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ElyKpiCardComponent, ElyPillComponent],
  template: `
    <div class="stock-v2-page">
      @if (detail(); as d) {
        <ely-page-header
          [surtitle]="'RETOUR ' + d.header.reference + ' · ' + (d.header.activityType === 'TONTINE' ? 'TONTINE' : 'CRÉDIT')"
          [title]="'Retour de ' + d.header.commercialUsername"
          [subtitle]="'Déclaré le ' + (d.header.returnDate | date: 'dd/MM/yyyy') + ' · ' + d.header.quantityDeclared + ' unité(s)'"
          icon="assignment_return"
        >
          <div elyHeaderActions class="stock-v2-actions">
            <a class="ely-btn" routerLink="/stock/retours" [queryParams]="{ stage: d.header.stage }">Retour à la liste</a>
            @if (editable()) {
              <button type="button" class="ely-btn" [disabled]="busy()" (click)="refusing.set(!refusing())">Refuser</button>
              <button type="button" class="ely-btn" [class.ely-btn--primary]="d.header.stage === 'TO_INSPECT'" [disabled]="busy()" (click)="inspect()">
                {{ d.header.stage === 'TO_INSPECT' ? 'Terminer le contrôle' : 'Enregistrer le contrôle' }}
              </button>
            }
            @if (d.header.stage === 'TO_VALIDATE') {
              <button type="button" class="ely-btn ely-btn--primary" [disabled]="busy()" (click)="validate()">Valider le retour</button>
            }
          </div>
        </ely-page-header>

        <div class="stock-v2-filters" aria-label="Étapes du retour">
          <span class="stock-v2-filter stock-v2-filter--active">1 · Déclaré</span>
          <span class="stock-v2-filter" [class.stock-v2-filter--active]="d.header.stage === 'TO_VALIDATE' || d.header.stage === 'VALIDATED'">2 · Contrôlé au magasin</span>
          <span class="stock-v2-filter" [class.stock-v2-filter--active]="d.header.stage === 'VALIDATED'">3 · Validé</span>
          @if (d.header.stage === 'REFUSED') { <ely-pill tone="neutral">Refusé : {{ d.header.refusalReason || '—' }}</ely-pill> }
        </div>

        @if (refusing()) {
          <section class="stock-v2-card" aria-label="Refus du retour">
            <h3>Refuser le retour</h3>
            <div class="stock-v2-form">
              <label>Motif
                <input class="stock-v2-input" type="text" [ngModel]="refusalReason()" (ngModelChange)="refusalReason.set($event)" placeholder="Motif obligatoire" />
              </label>
            </div>
            <div class="stock-v2-footer">
              <button type="button" class="ely-btn ely-btn--primary" [disabled]="busy() || !refusalReason().trim()" (click)="refuse()">Confirmer le refus</button>
            </div>
          </section>
        }

        <ely-data-table title="Contrôle ligne par ligne" subtitle="Bon = remis au stock · abîmé / périmé = quarantaine puis rebut · manquant = imputé au commercial">
          <table class="ely-table">
            <thead>
              <tr>
                <th>Article</th><th class="ely-num">Déclaré</th><th class="ely-num">Bon</th><th class="ely-num">Abîmé</th>
                <th class="ely-num">Périmé</th><th class="ely-num">Manquant</th><th>Note</th>
              </tr>
            </thead>
            <tbody>
              @for (l of lines(); track l.itemId; let i = $index) {
                <tr [class.stock-v2-gap]="l.good + l.damaged + l.expired + l.missing !== l.quantity">
                  <td>{{ l.articleName }}</td>
                  <td class="ely-num">{{ l.quantity }}</td>
                  @for (f of fields; track f) {
                    <td class="ely-num">
                      @if (editable()) {
                        <input class="stock-v2-qty" type="number" min="0" [max]="l.quantity" [ngModel]="l[f]"
                          (ngModelChange)="setQty(i, f, $event)" [attr.aria-label]="fieldLabel(f) + ' ' + l.articleName" />
                      } @else { {{ l[f] }} }
                    </td>
                  }
                  <td>
                    @if (editable()) {
                      <input class="stock-v2-text" type="text" [ngModel]="l.note" (ngModelChange)="setNote(i, $event)" [attr.aria-label]="'Note ' + l.articleName" />
                    } @else { {{ l.inspectionNote || '' }} }
                  </td>
                </tr>
              }
              <tr>
                <td><strong>{{ lines().length }} ligne(s)</strong></td>
                <td class="ely-num"><strong>{{ totals().declared }}</strong></td>
                <td class="ely-num"><strong>{{ totals().good }}</strong></td>
                <td class="ely-num"><strong>{{ totals().damaged }}</strong></td>
                <td class="ely-num"><strong>{{ totals().expired }}</strong></td>
                <td class="ely-num"><strong>{{ totals().missing }}</strong></td>
                <td></td>
              </tr>
            </tbody>
          </table>
        </ely-data-table>

        <section class="stock-v2-card" aria-label="Effet à la validation">
          <h3>{{ d.header.stage === 'VALIDATED' ? 'Effet de la validation' : 'Effet à la validation' }}</h3>
          <ul>
            <li>{{ totals().good }} unité(s) remise(s) au stock disponible.</li>
            @if (totals().damaged + totals().expired > 0) {
              <li>
                {{ totals().damaged + totals().expired }} unité(s) en quarantaine ({{ totals().damaged }} abîmée(s), {{ totals().expired }} périmée(s)) :
                mise au rebut soumise au chef magasinier
                @if (d.scrapAdjustment; as a) { · <code>{{ a.reference }}</code> {{ a.status | statusFr }} }.
              </li>
            }
            @if (totals().missing > 0) {
              <li>
                {{ totals().missing }} manquant(s) imputé(s) à {{ d.header.commercialUsername }} · {{ totals().missingValue | number: '1.0-0' }} F au coût d'achat, soumis à approbation
                @if (d.missingAdjustment; as a) { · <code>{{ a.reference }}</code> {{ a.status | statusFr }} }.
              </li>
            }
            <li>Stock confié à {{ d.header.commercialUsername }} diminué de {{ totals().declared }} unité(s).</li>
          </ul>
          @if (d.header.inspectedBy) {
            <p class="stock-v2-muted">Contrôlé par {{ d.header.inspectedBy }} le {{ d.header.inspectedAt | date: 'dd/MM/yyyy HH:mm' }}@if (d.header.receivedBy && d.header.stage === 'VALIDATED') {, validé par {{ d.header.receivedBy }}}.</p>
          }
        </section>

        @if (stats(); as s) {
          <section class="stock-v2-card" aria-label="Retours du commercial">
            <h3>Retours de {{ s.commercialUsername }} · {{ s.days }} jours</h3>
            <div class="stock-v2-kpis">
              <ely-kpi-card label="Retours validés" [value]="'' + s.returns" [subtext]="s.declared + ' unité(s) déclarée(s)'" tone="primary" />
              <ely-kpi-card label="Revenu en bon état" [value]="(s.goodRate | number: '1.0-1') + ' %'" tone="ok" />
              <ely-kpi-card label="Abîmé ou périmé" [value]="'' + (s.damaged + s.expired)" tone="warn" />
              <ely-kpi-card label="Manquants" [value]="'' + s.missing" tone="late" />
            </div>
          </section>
        }
      }
    </div>
  `,
  styles: [STOCK_V2_PAGE_STYLES],
})
export class StockRetourControlePageComponent implements OnInit {
  private readonly api = inject(StockReturnControlService);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly fields: Field[] = ['good', 'damaged', 'expired', 'missing'];
  readonly detail = signal<ReturnDetail | null>(null);
  readonly lines = signal<ControlLine[]>([]);
  readonly stats = signal<ReturnStats | null>(null);
  readonly busy = signal(false);
  readonly refusing = signal(false);
  readonly refusalReason = signal('');
  readonly totals = computed(() => controlTotals(this.lines()));
  readonly editable = computed(() => {
    const stage = this.detail()?.header.stage;
    return stage === 'TO_INSPECT' || stage === 'TO_VALIDATE';
  });

  ngOnInit(): void {
    this.api.detail(this.id).subscribe({
      next: (d) => {
        this.show(d);
        this.api.stats(d.header.commercialUsername).subscribe({ next: (s) => this.stats.set(s), error: () => this.stats.set(null) });
      },
      error: () => this.alert.showError('Le retour n’a pas pu être chargé.'),
    });
  }

  private get id(): number {
    return Number(this.route.snapshot.paramMap.get('id'));
  }

  private show(d: ReturnDetail): void {
    this.detail.set(d);
    this.lines.set(
      d.lines.map((l) => ({
        ...l,
        good: l.quantityGood ?? l.quantity,
        damaged: l.quantityDamaged ?? 0,
        expired: l.quantityExpired ?? 0,
        missing: l.quantityMissing ?? 0,
        note: l.inspectionNote ?? '',
      })),
    );
  }

  fieldLabel(f: Field): string {
    return { good: 'Bon', damaged: 'Abîmé', expired: 'Périmé', missing: 'Manquant' }[f];
  }

  /** Saisir abîmé, périmé ou manquant retire d'abord du bon, pour garder la ligne juste. */
  setQty(index: number, field: Field, value: number): void {
    this.lines.update((lines) =>
      lines.map((l, i) => {
        if (i !== index) {
          return l;
        }
        const qty = Math.max(0, Math.min(l.quantity, Number(value) || 0));
        const next = { ...l, [field]: qty };
        if (field !== 'good') {
          next.good = Math.max(0, l.quantity - next.damaged - next.expired - next.missing);
        }
        return next;
      }),
    );
  }

  setNote(index: number, value: string): void {
    this.lines.update((lines) => lines.map((l, i) => (i === index ? { ...l, note: value } : l)));
  }

  inspect(): void {
    const bad = unbalancedLine(this.lines());
    if (bad) {
      this.alert.showError(`« ${bad} » : bon + abîmé + périmé + manquant doit égaler le déclaré.`);
      return;
    }
    this.busy.set(true);
    this.api.inspect(this.id, inspectPayload(this.lines())).subscribe({
      next: (d) => {
        this.busy.set(false);
        this.alert.showSuccess('Contrôle enregistré : le retour est prêt à valider.');
        this.show(d);
      },
      error: (err) => {
        this.busy.set(false);
        this.alert.showError(err?.error?.message || 'Contrôle refusé.');
      },
    });
  }

  /** Le contrôle affiché (éventuellement retouché) est enregistré avant la validation. */
  validate(): void {
    const bad = unbalancedLine(this.lines());
    if (bad) {
      this.alert.showError(`« ${bad} » : bon + abîmé + périmé + manquant doit égaler le déclaré.`);
      return;
    }
    this.busy.set(true);
    this.api.inspect(this.id, inspectPayload(this.lines())).pipe(switchMap(() => this.api.validate(this.id))).subscribe({
      next: (d) => {
        this.busy.set(false);
        this.alert.showSuccess(`Retour ${d.header.reference} validé.`);
        this.show(d);
      },
      error: (err) => {
        this.busy.set(false);
        this.alert.showError(err?.error?.message || 'Validation refusée.');
      },
    });
  }

  refuse(): void {
    this.busy.set(true);
    this.api.refuse(this.id, this.refusalReason()).subscribe({
      next: (d) => {
        this.busy.set(false);
        this.alert.showSuccess(`Retour ${d.header.reference} refusé.`);
        this.router.navigate(['/stock/retours'], { queryParams: { stage: 'REFUSED' } });
      },
      error: (err) => {
        this.busy.set(false);
        this.alert.showError(err?.error?.message || 'Refus impossible.');
      },
    });
  }
}
