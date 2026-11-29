import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
  ElyPillTone,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  TransferDirection,
  TransferKpis,
  WarehouseStockService,
  WarehouseStockTransfer,
  WarehouseTransferStatus,
} from '../../services/warehouse-stock.service';
import { PositionRow, StockAgency, StockV2Service } from '../../services/stock-v2.service';
import { readIntParam, writeListState } from '../../utils/stock-url-state';
import { STOCK_V2_PAGE_STYLES } from '../../utils/stock-v2-page.styles';

interface CountLine {
  itemId: number;
  articleName: string;
  shipped: number;
  received: number;
  reason: string;
}

interface DraftLine {
  articleId: number;
  articleName: string;
  available: number;
  quantity: number;
}

export const TRANSFER_STATUS_LABELS: Record<WarehouseTransferStatus, string> = {
  CREATED: 'Créé',
  VALIDATED: 'Validé',
  SHIPPED: 'En transit',
  RECEIVED: 'Reçu',
  RECEIVED_WITH_DISCREPANCY: 'Reçu avec écart',
  CANCELLED: 'Annulé',
};

/** Lignes comptées à envoyer : seules celles qui diffèrent de l'expédié ; motif obligatoire sur un écart. */
export function receiptLines(lines: CountLine[]): { itemId: number; quantityReceived: number; reason: string | null }[] {
  return lines
    .filter((l) => l.received !== l.shipped)
    .map((l) => ({ itemId: l.itemId, quantityReceived: l.received, reason: l.reason?.trim() || null }));
}

export function missingReason(lines: CountLine[]): CountLine | undefined {
  return lines.find((l) => l.received < l.shipped && !l.reason?.trim());
}

@Component({
  selector: 'app-warehouse-transfer-list',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="stock-v2-page">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE · TRANSFERTS"
        title="Transferts entre agences"
        subtitle="Créé → validé (réservé à l'origine) → expédié (en transit) → reçu à destination, avec comptage et écarts."
        icon="local_shipping"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <button type="button" class="ely-btn" (click)="toggleCreate()">
            {{ showCreate() ? 'Fermer' : 'Nouveau transfert' }}
          </button>
          <button type="button" class="ely-btn ely-btn--primary" (click)="load()">Actualiser</button>
        </div>
      </ely-page-header>

      <section class="stock-v2-kpis">
        <ely-kpi-card label="En transit" [value]="'' + (kpis()?.inTransitCount ?? 0)"
          [subtext]="(kpis()?.inTransitUnits ?? 0) + ' unité(s)'" tone="accent" />
        <ely-kpi-card label="Valeur en transit" [value]="((kpis()?.inTransitValue ?? 0) | number: '1.0-0') + ' F'" tone="primary" />
        <ely-kpi-card label="Écarts sur 30 jours" [value]="'' + (kpis()?.discrepancyCount30d ?? 0)"
          [subtext]="(kpis()?.discrepancyUnits30d ?? 0) + ' unité(s) en litige'" tone="warn" />
        <ely-kpi-card label="Valeur des écarts (30 j)" [value]="((kpis()?.discrepancyValue30d ?? 0) | number: '1.0-0') + ' F'" tone="late" />
      </section>

      @if (showCreate()) {
        <section class="stock-v2-card" aria-label="Nouveau transfert">
          <h3>Nouveau transfert</h3>
          <div class="stock-v2-form">
            <label>Agence d'origine
              <select class="stock-v2-select" [ngModel]="sourceId()" (ngModelChange)="onSourceChange($event)">
                <option [ngValue]="null">Choisir…</option>
                @for (a of agencies(); track a.id) { <option [ngValue]="a.id">{{ a.name }}</option> }
              </select>
            </label>
            <label>Agence de destination
              <select class="stock-v2-select" [ngModel]="targetId()" (ngModelChange)="targetId.set($event)">
                <option [ngValue]="null">Choisir…</option>
                @for (a of agencies(); track a.id) {
                  @if (a.id !== sourceId()) { <option [ngValue]="a.id">{{ a.name }}</option> }
                }
              </select>
            </label>
            <label>Rechercher un article disponible à l'origine
              <input class="stock-v2-input" type="search" [ngModel]="articleQuery()" (ngModelChange)="searchArticles($event)"
                [disabled]="!sourceId()" placeholder="Nom, marque, modèle…" />
            </label>
            <label>Motif
              <input class="stock-v2-input" type="text" [ngModel]="note()" (ngModelChange)="note.set($event)"
                placeholder="Ex. rééquilibrage avant la saison" />
            </label>
          </div>
          @if (articleHits().length) {
            <div class="stock-v2-row-actions">
              @for (p of articleHits(); track p.articleId) {
                <button type="button" class="ely-btn ely-btn--sm" [disabled]="p.available <= 0" (click)="addLine(p)">
                  {{ p.articleName }} · {{ p.available }} dispo
                </button>
              }
            </div>
          }
          @if (draft().length) {
            <table class="ely-table">
              <thead><tr><th>Article</th><th class="ely-num">Disponible</th><th class="ely-num">À transférer</th><th></th></tr></thead>
              <tbody>
                @for (l of draft(); track l.articleId; let i = $index) {
                  <tr>
                    <td>{{ l.articleName }}</td>
                    <td class="ely-num">{{ l.available }}</td>
                    <td class="ely-num">
                      <input class="stock-v2-qty" type="number" min="1" [max]="l.available" [ngModel]="l.quantity"
                        (ngModelChange)="setDraftQty(i, $event)" [attr.aria-label]="'Quantité ' + l.articleName" />
                    </td>
                    <td><button type="button" class="ely-btn ely-btn--sm" (click)="removeLine(i)">Retirer</button></td>
                  </tr>
                }
              </tbody>
            </table>
          }
          <div class="stock-v2-footer">
            <button type="button" class="ely-btn ely-btn--primary" [disabled]="!canCreate()" (click)="create()">
              Enregistrer le transfert
            </button>
          </div>
        </section>
      }

      <div class="stock-v2-filters" role="tablist" aria-label="Sens des transferts">
        @for (d of directions; track d.key) {
          <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="direction() === d.key" (click)="setDirection(d.key)">
            {{ d.label }}
          </button>
        }
        <select class="stock-v2-select" [ngModel]="status()" (ngModelChange)="setStatus($event)" aria-label="Filtrer par étape">
          <option value="">Toutes les étapes</option>
          @for (s of statusOptions; track s) { <option [value]="s">{{ statusLabel(s) }}</option> }
        </select>
      </div>

      <ely-data-table title="Transferts" [subtitle]="totalElements() + ' transfert(s)'">
        @if (transfers().length === 0) {
          <ely-empty-state icon="local_shipping" title="Aucun transfert" subtitle="Créez un transfert pour déplacer du stock d'une agence à l'autre." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Référence</th>
                <th>Origine → destination</th>
                <th>Articles</th>
                <th>Étape</th>
                <th>Créé</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (t of transfers(); track t.id) {
                <tr>
                  <td><code>{{ t.reference }}</code></td>
                  <td>{{ agencyName(t.sourceAgencyName, t.sourceAgencyId) }} → {{ agencyName(t.targetAgencyName, t.targetAgencyId) }}</td>
                  <td>
                    @for (i of t.items; track i.id) {
                      <div>{{ i.articleName }} · {{ i.quantityShipped || i.quantityRequested }}
                        @if (i.discrepancyQuantity) { <span class="stock-v2-gap">(−{{ i.discrepancyQuantity }})</span> }
                      </div>
                    }
                  </td>
                  <td><ely-pill [tone]="statusTone(t.status)">{{ statusLabel(t.status) }}</ely-pill></td>
                  <td class="stock-v2-muted">{{ t.createdBy }} · {{ t.createdAt | date: 'dd/MM/yyyy HH:mm' }}</td>
                  <td class="stock-v2-row-actions">
                    @if (t.status === 'CREATED') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="act(t, 'validate')">Valider</button>
                    }
                    @if (t.status === 'VALIDATED') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="act(t, 'ship')">Expédier</button>
                    }
                    @if (t.status === 'CREATED' || t.status === 'VALIDATED') {
                      <button type="button" class="ely-btn ely-btn--sm" (click)="act(t, 'cancel')">Annuler</button>
                    }
                    @if (t.status === 'SHIPPED') {
                      <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" (click)="openCount(t)">Compter l'arrivée</button>
                    }
                    @if (t.status !== 'CANCELLED') {
                      <button type="button" class="ely-btn ely-btn--sm" [disabled]="downloadingId() === t.id" (click)="downloadPdf(t)">
                        {{ downloadingId() === t.id ? 'PDF…' : 'Bon PDF' }}
                      </button>
                    }
                  </td>
                </tr>
                @if (counting()?.id === t.id) {
                  <tr>
                    <td colspan="6">
                      <section class="stock-v2-card" aria-label="Compter ce qui est arrivé">
                        <h3>Compter ce qui est arrivé · {{ t.reference }}</h3>
                        <p class="stock-v2-muted">
                          Saisissez la quantité réellement reçue. Un manque reste en litige et part en ajustement soumis à approbation.
                        </p>
                        <table class="ely-table">
                          <thead><tr><th>Article</th><th class="ely-num">Expédié</th><th class="ely-num">Reçu</th><th class="ely-num">Écart</th><th>Motif</th></tr></thead>
                          <tbody>
                            @for (l of countLines(); track l.itemId; let i = $index) {
                              <tr>
                                <td>{{ l.articleName }}</td>
                                <td class="ely-num">{{ l.shipped }}</td>
                                <td class="ely-num">
                                  <input class="stock-v2-qty" type="number" min="0" [max]="l.shipped" [ngModel]="l.received"
                                    (ngModelChange)="setReceived(i, $event)" [attr.aria-label]="'Reçu ' + l.articleName" />
                                </td>
                                <td class="ely-num" [class.stock-v2-gap]="l.received < l.shipped">{{ l.received - l.shipped }}</td>
                                <td>
                                  <input class="stock-v2-text" type="text" [ngModel]="l.reason" (ngModelChange)="setReason(i, $event)"
                                    [disabled]="l.received >= l.shipped" placeholder="Carton abîmé, manquant…" />
                                </td>
                              </tr>
                            }
                          </tbody>
                        </table>
                        <div class="stock-v2-footer">
                          <button type="button" class="ely-btn" (click)="counting.set(null)">Annuler</button>
                          <button type="button" class="ely-btn ely-btn--primary" [disabled]="saving()" (click)="confirmReceipt()">
                            Valider la réception
                          </button>
                        </div>
                      </section>
                    </td>
                  </tr>
                }
              }
            </tbody>
          </table>
        }
        <ely-paginator
          elyTableFooter
          [pageIndex]="pageIndex()"
          [pageSize]="pageSize()"
          [totalElements]="totalElements()"
          [totalPages]="totalPages()"
          (pageChange)="onPage($event)"
        />
      </ely-data-table>
    </div>
  `,
  styles: [STOCK_V2_PAGE_STYLES],
})
export class WarehouseTransferListComponent implements OnInit {
  private readonly transfersApi = inject(WarehouseStockService);
  private readonly stockApi = inject(StockV2Service);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly directions: { key: TransferDirection; label: string }[] = [
    { key: 'ALL', label: 'Tous' },
    { key: 'IN', label: 'Entrants' },
    { key: 'OUT', label: 'Sortants' },
  ];
  readonly statusOptions = Object.keys(TRANSFER_STATUS_LABELS) as WarehouseTransferStatus[];

  readonly transfers = signal<WarehouseStockTransfer[]>([]);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly pageIndex = signal(0);
  readonly pageSize = signal(20);
  readonly direction = signal<TransferDirection>('ALL');
  readonly status = signal<WarehouseTransferStatus | ''>('');
  readonly kpis = signal<TransferKpis | null>(null);
  readonly downloadingId = signal<number | null>(null);
  readonly saving = signal(false);

  readonly counting = signal<WarehouseStockTransfer | null>(null);
  readonly countLines = signal<CountLine[]>([]);

  readonly showCreate = signal(false);
  readonly agencies = signal<StockAgency[]>([]);
  readonly sourceId = signal<number | null>(null);
  readonly targetId = signal<number | null>(null);
  readonly note = signal('');
  readonly articleQuery = signal('');
  readonly articleHits = signal<PositionRow[]>([]);
  readonly draft = signal<DraftLine[]>([]);
  readonly canCreate = computed(
    () =>
      !!this.sourceId() &&
      !!this.targetId() &&
      this.sourceId() !== this.targetId() &&
      this.draft().length > 0 &&
      this.draft().every((l) => l.quantity > 0 && l.quantity <= l.available)
  );

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    const dir = qp.get('direction') as TransferDirection | null;
    if (dir && ['ALL', 'IN', 'OUT'].includes(dir)) {
      this.direction.set(dir);
    }
    this.status.set((qp.get('status') as WarehouseTransferStatus | null) ?? '');
    this.pageIndex.set(readIntParam(this.route, 'page', 0));
    this.pageSize.set(readIntParam(this.route, 'size', 20) || 20);
    this.load();
  }

  load(): void {
    writeListState(this.router, this.route, {
      direction: this.direction() !== 'ALL' ? this.direction() : null,
      status: this.status() || null,
      page: this.pageIndex() || null,
      size: this.pageSize() !== 20 ? this.pageSize() : null,
    });
    this.transfersApi
      .searchTransfers(null, this.status(), this.pageIndex(), this.pageSize(), this.direction())
      .subscribe({
        next: (res) => {
          this.transfers.set(res.content);
          this.totalElements.set(res.totalElements);
          this.totalPages.set(res.totalPages);
        },
        error: () => this.alert.showError('Les transferts n’ont pas pu être chargés.'),
      });
    this.transfersApi.getTransferKpis().subscribe({ next: (k) => this.kpis.set(k), error: () => this.kpis.set(null) });
  }

  setDirection(d: TransferDirection): void {
    this.direction.set(d);
    this.pageIndex.set(0);
    this.load();
  }

  setStatus(s: WarehouseTransferStatus | ''): void {
    this.status.set(s);
    this.pageIndex.set(0);
    this.load();
  }

  onPage(ev: ElyPageChangeEvent): void {
    this.pageIndex.set(ev.page);
    this.pageSize.set(ev.size);
    this.load();
  }

  statusLabel(s: WarehouseTransferStatus): string {
    return TRANSFER_STATUS_LABELS[s] ?? s;
  }

  statusTone(s: WarehouseTransferStatus): ElyPillTone {
    switch (s) {
      case 'RECEIVED':
        return 'ok';
      case 'RECEIVED_WITH_DISCREPANCY':
        return 'warn';
      case 'SHIPPED':
        return 'accent';
      case 'CANCELLED':
        return 'neutral';
      default:
        return 'info';
    }
  }

  agencyName(name: string | null | undefined, id: number): string {
    return name || `Agence ${id}`;
  }

  act(t: WarehouseStockTransfer, action: 'validate' | 'ship' | 'cancel'): void {
    const call =
      action === 'validate'
        ? this.transfersApi.validateTransfer(t.id)
        : action === 'ship'
          ? this.transfersApi.shipTransfer(t.id)
          : this.transfersApi.cancelTransfer(t.id);
    const done = { validate: 'validé', ship: 'expédié', cancel: 'annulé' }[action];
    call.subscribe({
      next: () => {
        this.alert.showSuccess(`Transfert ${t.reference} ${done}.`);
        this.load();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Opération refusée.'),
    });
  }

  openCount(t: WarehouseStockTransfer): void {
    this.counting.set(t);
    this.countLines.set(
      t.items.map((i) => {
        const shipped = i.quantityShipped || i.quantityRequested;
        return { itemId: i.id, articleName: i.articleName, shipped, received: shipped, reason: '' };
      })
    );
  }

  setReceived(index: number, value: number): void {
    this.countLines.update((lines) =>
      lines.map((l, i) => (i === index ? { ...l, received: Math.max(0, Math.min(l.shipped, Number(value) || 0)) } : l))
    );
  }

  setReason(index: number, value: string): void {
    this.countLines.update((lines) => lines.map((l, i) => (i === index ? { ...l, reason: value } : l)));
  }

  confirmReceipt(): void {
    const t = this.counting();
    if (!t) {
      return;
    }
    const missing = missingReason(this.countLines());
    if (missing) {
      this.alert.showError(`Indiquez le motif de l’écart sur « ${missing.articleName} ».`);
      return;
    }
    this.saving.set(true);
    this.transfersApi.receiveTransfer(t.id, receiptLines(this.countLines())).subscribe({
      next: (updated) => {
        this.saving.set(false);
        this.counting.set(null);
        this.alert.showSuccess(
          updated.status === 'RECEIVED_WITH_DISCREPANCY'
            ? `Transfert ${t.reference} reçu avec écart : l’ajustement est soumis à approbation.`
            : `Transfert ${t.reference} reçu.`
        );
        this.load();
      },
      error: (err) => {
        this.saving.set(false);
        this.alert.showError(err?.error?.message || 'Réception refusée.');
      },
    });
  }

  downloadPdf(t: WarehouseStockTransfer): void {
    this.downloadingId.set(t.id);
    this.transfersApi.downloadTransferPdf(t.id, t.reference).subscribe({
      next: () => this.downloadingId.set(null),
      error: () => {
        this.downloadingId.set(null);
        this.alert.showError('Le bon de transfert n’a pas pu être téléchargé.');
      },
    });
  }

  toggleCreate(): void {
    this.showCreate.update((v) => !v);
    if (this.showCreate() && this.agencies().length === 0) {
      this.stockApi.getAgencies().subscribe((a) => this.agencies.set(a));
    }
  }

  onSourceChange(id: number | null): void {
    this.sourceId.set(id);
    this.draft.set([]);
    this.articleHits.set([]);
    if (this.targetId() === id) {
      this.targetId.set(null);
    }
  }

  searchArticles(q: string): void {
    this.articleQuery.set(q);
    const source = this.sourceId();
    if (!source || q.trim().length < 2) {
      this.articleHits.set([]);
      return;
    }
    this.stockApi.getPositions({ agencyId: source, q: q.trim(), page: 0, size: 8 }).subscribe((page) => {
      this.articleHits.set(page.content);
    });
  }

  addLine(p: PositionRow): void {
    if (this.draft().some((l) => l.articleId === p.articleId)) {
      return;
    }
    this.draft.update((d) => [...d, { articleId: p.articleId, articleName: p.articleName, available: p.available, quantity: 1 }]);
  }

  setDraftQty(index: number, value: number): void {
    this.draft.update((d) => d.map((l, i) => (i === index ? { ...l, quantity: Number(value) || 0 } : l)));
  }

  removeLine(index: number): void {
    this.draft.update((d) => d.filter((_, i) => i !== index));
  }

  create(): void {
    if (!this.canCreate()) {
      return;
    }
    this.transfersApi
      .createTransfer({
        sourceAgencyId: this.sourceId()!,
        targetAgencyId: this.targetId()!,
        note: this.note() || undefined,
        items: this.draft().map((l) => ({ articleId: l.articleId, quantity: l.quantity })),
      })
      .subscribe({
        next: (t) => {
          this.alert.showSuccess(`Transfert ${t.reference} créé.`);
          this.draft.set([]);
          this.note.set('');
          this.articleQuery.set('');
          this.showCreate.set(false);
          this.load();
        },
        error: (err) => this.alert.showError(err?.error?.message || 'Création refusée.'),
      });
  }
}
