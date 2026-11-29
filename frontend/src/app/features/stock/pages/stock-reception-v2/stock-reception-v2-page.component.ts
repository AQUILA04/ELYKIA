import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { switchMap } from 'rxjs';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
  ElyPillTone,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  ReceptionDetail,
  ReceptionLine,
  ReceptionStage,
  ReceptionSummary,
  StockReceptionV2Service,
  ValidationPreview,
} from '../../services/stock-reception-v2.service';
import { PositionRow, PurchaseOrder, StockV2Service, Supplier } from '../../services/stock-v2.service';
import { readIntParam, writeListState } from '../../utils/stock-url-state';
import { STOCK_V2_PAGE_STYLES } from '../../utils/stock-v2-page.styles';

export const RECEPTION_STAGE_LABELS: Record<ReceptionStage, string> = {
  DRAFT: 'Brouillon',
  TO_VALIDATE: 'À valider',
  VALIDATED: 'Validée · en stock',
  REFUSED: 'Refusée',
  CANCELLED: 'Annulée',
};

const STAGE_TONES: Record<ReceptionStage, ElyPillTone> = {
  DRAFT: 'neutral',
  TO_VALIDATE: 'warn',
  VALIDATED: 'ok',
  REFUSED: 'late',
  CANCELLED: 'neutral',
};

/** Contrôle d'une ligne, comme sur la maquette : refus, écart au bon, prix hors tolérance, ou conforme. */
export function lineControl(l: Pick<ReceptionLine, 'quantityRejected' | 'orderGap' | 'priceOutOfTolerance' | 'priceGapPercent'>): {
  label: string;
  tone: ElyPillTone;
} {
  if (l.quantityRejected > 0) {
    return { label: 'Non conforme', tone: 'late' };
  }
  if (l.priceOutOfTolerance) {
    const gap = l.priceGapPercent ?? 0;
    return { label: `Prix ${gap > 0 ? '+' : ''}${Math.round(gap)} %`, tone: 'warn' };
  }
  if (l.orderGap !== null && l.orderGap !== 0) {
    return { label: `${l.orderGap > 0 ? '+' : '−'}${Math.abs(l.orderGap)} vs bon`, tone: 'warn' };
  }
  return { label: 'Conforme', tone: 'ok' };
}

interface DraftFreeLine {
  articleId: number;
  articleName: string;
  quantityReceived: number;
  unitPrice: number | null;
}

@Component({
  selector: 'app-stock-reception-v2-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyDataTableComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElyEmptyStateComponent,
  ],
  template: `
    <div class="stock-v2-page">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE · RÉCEPTION"
        title="Réception fournisseur"
        subtitle="Saisir ce qui est livré, puis ce qui est refusé : seule la quantité acceptée entre en stock, après validation du responsable."
        icon="move_to_inbox"
      >
        <div elyHeaderActions class="stock-v2-actions">
          <a class="ely-btn" routerLink="/stock/receptions/classic">Anciennes réceptions</a>
          <button type="button" class="ely-btn" (click)="toggleCreate()">{{ showCreate() ? 'Fermer' : 'Nouvelle réception' }}</button>
          <button type="button" class="ely-btn ely-btn--primary" (click)="load()">Actualiser</button>
        </div>
      </ely-page-header>

      @if (showCreate()) {
        <section class="stock-v2-card" aria-label="Nouvelle réception">
          <h3>Nouvelle réception</h3>
          <div class="stock-v2-filters">
            <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="createMode() === 'po'" (click)="createMode.set('po')">
              Depuis un bon de commande
            </button>
            <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="createMode() === 'free'" (click)="createMode.set('free')">
              Sans bon de commande
            </button>
          </div>
          @if (createMode() === 'po') {
            <div class="stock-v2-form">
              <label>Bon de commande attendu
                <select class="stock-v2-select" [ngModel]="poId()" (ngModelChange)="poId.set($event)">
                  <option [ngValue]="null">Choisir…</option>
                  @for (po of receivableOrders(); track po.id) {
                    <option [ngValue]="po.id">{{ po.reference }} · {{ po.supplier.name }}</option>
                  }
                </select>
              </label>
            </div>
            <p class="stock-v2-muted">Les lignes sont préremplies avec le reliquat de chaque article ; corrigez ensuite ce qui est réellement livré.</p>
          } @else {
            <div class="stock-v2-form">
              <label>Fournisseur
                <select class="stock-v2-select" [ngModel]="supplierId()" (ngModelChange)="supplierId.set($event)">
                  <option [ngValue]="null">Choisir…</option>
                  @for (s of suppliers(); track s.id) { <option [ngValue]="s.id">{{ s.name }}</option> }
                </select>
              </label>
              <label>Rechercher un article
                <input class="stock-v2-input" type="search" [ngModel]="articleQuery()" (ngModelChange)="searchArticles($event)" placeholder="Nom, marque, modèle…" />
              </label>
            </div>
            @if (articleHits().length) {
              <div class="stock-v2-row-actions">
                @for (p of articleHits(); track p.articleId) {
                  <button type="button" class="ely-btn ely-btn--sm" (click)="addFreeLine(p)">{{ p.articleName }}</button>
                }
              </div>
            }
            @if (freeLines().length) {
              <table class="ely-table">
                <thead><tr><th>Article</th><th class="ely-num">Reçu</th><th class="ely-num">Prix facturé</th><th></th></tr></thead>
                <tbody>
                  @for (l of freeLines(); track l.articleId; let i = $index) {
                    <tr>
                      <td>{{ l.articleName }}</td>
                      <td class="ely-num"><input class="stock-v2-qty" type="number" min="0" [ngModel]="l.quantityReceived" (ngModelChange)="setFree(i, 'quantityReceived', $event)" [attr.aria-label]="'Reçu ' + l.articleName" /></td>
                      <td class="ely-num"><input class="stock-v2-qty" type="number" min="0" [ngModel]="l.unitPrice" (ngModelChange)="setFree(i, 'unitPrice', $event)" [attr.aria-label]="'Prix ' + l.articleName" /></td>
                      <td><button type="button" class="ely-btn ely-btn--sm" (click)="removeFree(i)">Retirer</button></td>
                    </tr>
                  }
                </tbody>
              </table>
            }
          }
          <div class="stock-v2-footer">
            <button type="button" class="ely-btn ely-btn--primary" [disabled]="!canCreate() || saving()" (click)="create()">Créer la réception</button>
          </div>
        </section>
      }

      @if (detail(); as d) {
        <section class="stock-v2-card" aria-label="Réception sélectionnée">
          <div class="stock-v2-actions" style="justify-content: space-between">
            <h3>{{ d.header.reference }} · {{ d.header.supplierName || 'Fournisseur non renseigné' }}
              @if (d.header.purchaseOrderReference) { · bon {{ d.header.purchaseOrderReference }} }
            </h3>
            <ely-pill [tone]="stageTone(d.header.stage)">{{ stageLabel(d.header.stage) }}</ely-pill>
          </div>
          <div class="stock-v2-form">
            <label>N° bon de livraison
              <input class="stock-v2-input" type="text" [ngModel]="deliveryNote()" (ngModelChange)="deliveryNote.set($event)" [disabled]="!editable()" />
            </label>
            <label>N° facture
              <input class="stock-v2-input" type="text" [ngModel]="invoice()" (ngModelChange)="invoice.set($event)" [disabled]="!editable()" />
            </label>
            <label>Reçu par <span class="stock-v2-input">{{ d.header.receivedBy || '—' }}</span></label>
            <label>Date <span class="stock-v2-input">{{ d.header.receptionDate | date: 'dd/MM/yyyy' }}</span></label>
          </div>

          <table class="ely-table">
            <thead>
              <tr>
                <th>Article</th><th class="ely-num">Commandé</th><th class="ely-num">Reçu</th><th class="ely-num">Refusé</th>
                <th>Motif du refus</th><th class="ely-num">Accepté</th>
                @if (d.pricesVisible) { <th class="ely-num">Prix bon</th><th class="ely-num">Prix facturé</th> }
                <th>Contrôle</th>
              </tr>
            </thead>
            <tbody>
              @for (l of lines(); track l.itemId; let i = $index) {
                <tr>
                  <td>{{ l.articleName }}</td>
                  <td class="ely-num">{{ l.quantityOrdered ?? '—' }}</td>
                  <td class="ely-num">
                    @if (editable()) {
                      <input class="stock-v2-qty" type="number" min="0" [ngModel]="l.quantityReceived" (ngModelChange)="setLine(i, 'quantityReceived', $event)" [attr.aria-label]="'Reçu ' + l.articleName" />
                    } @else { {{ l.quantityReceived }} }
                  </td>
                  <td class="ely-num">
                    @if (editable()) {
                      <input class="stock-v2-qty" type="number" min="0" [max]="l.quantityReceived" [ngModel]="l.quantityRejected" (ngModelChange)="setLine(i, 'quantityRejected', $event)" [attr.aria-label]="'Refusé ' + l.articleName" />
                    } @else { {{ l.quantityRejected }} }
                  </td>
                  <td>
                    @if (editable()) {
                      <input class="stock-v2-text" type="text" [ngModel]="l.rejectionReason" (ngModelChange)="setLine(i, 'rejectionReason', $event)" [disabled]="!l.quantityRejected" placeholder="Casse, non conforme…" />
                    } @else { {{ l.rejectionReason || '—' }} }
                  </td>
                  <td class="ely-num"><strong>{{ l.quantityAccepted }}</strong></td>
                  @if (d.pricesVisible) {
                    <td class="ely-num">{{ l.lastPurchasePrice | number: '1.0-0' }}</td>
                    <td class="ely-num">
                      @if (editable()) {
                        <input class="stock-v2-qty" type="number" min="0" [ngModel]="l.unitPrice" (ngModelChange)="setLine(i, 'unitPrice', $event)" [attr.aria-label]="'Prix facturé ' + l.articleName" />
                      } @else { {{ l.unitPrice | number: '1.0-0' }} }
                    </td>
                  }
                  <td>
                    <ely-pill [tone]="control(l).tone">{{ control(l).label }}</ely-pill>
                    @if (l.priceOutOfTolerance) {
                      @if (editable()) {
                        <input class="stock-v2-text" type="text" [ngModel]="l.priceComment" (ngModelChange)="setLine(i, 'priceComment', $event)" placeholder="Commentaire obligatoire" [attr.aria-label]="'Commentaire prix ' + l.articleName" />
                      } @else if (l.priceComment) { <div class="stock-v2-muted">{{ l.priceComment }}</div> }
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>

          @for (w of d.warnings; track w) { <p class="stock-v2-muted">⚠ {{ w }}</p> }
          @for (b of d.blockers; track b) { <p class="stock-v2-gap">{{ b }}</p> }

          @if (preview(); as p) {
            <section class="stock-v2-card" aria-label="À la validation">
              <h3>À la validation</h3>
              <ul class="stock-v2-muted">
                <li>{{ p.acceptedUnits }} unité(s) entrent en stock en {{ p.lots.length }} lot(s) FIFO au prix facturé.</li>
                @if (p.backorderUnitsServed > 0) { <li>Les reliquats en attente sont servis d'abord : {{ p.backorderUnitsServed }} unité(s).</li> }
                @if (p.expenseAmount !== null) { <li>Dépense d'approvisionnement de {{ p.expenseAmount | number: '1.0-0' }} F liée à {{ d.header.reference }}.</li> }
                @if (p.rejectedUnits > 0) { <li>{{ p.rejectedUnits }} unité(s) refusée(s) restent hors stock (retour fournisseur).</li> }
              </ul>
            </section>
          }

          @if (d.header.stage === 'TO_VALIDATE') {
            <label class="stock-v2-muted">Motif en cas de refus
              <input class="stock-v2-text" type="text" [ngModel]="refuseReason()" (ngModelChange)="refuseReason.set($event)" />
            </label>
          }
          <div class="stock-v2-footer">
            <button type="button" class="ely-btn" (click)="closeDetail()">Fermer</button>
            <button type="button" class="ely-btn" (click)="downloadPdf(d.header)">Bon PDF</button>
            @if (d.header.stage === 'DRAFT') {
              <button type="button" class="ely-btn" [disabled]="saving()" (click)="act('cancel')">Annuler la réception</button>
              <button type="button" class="ely-btn" [disabled]="saving()" (click)="save()">Enregistrer le brouillon</button>
              <button type="button" class="ely-btn ely-btn--primary" [disabled]="saving()" (click)="submit()">Soumettre au responsable</button>
            }
            @if (d.header.stage === 'TO_VALIDATE') {
              <button type="button" class="ely-btn" [disabled]="saving() || !refuseReason().trim()" (click)="act('refuse', { reason: refuseReason() })">Refuser</button>
              <button type="button" class="ely-btn ely-btn--primary" [disabled]="saving() || d.blockers.length > 0" (click)="act('validate')">Valider l'entrée en stock</button>
            }
            @if (d.header.stage === 'VALIDATED') {
              <button type="button" class="ely-btn" [disabled]="saving()" (click)="act('cancel')">Annuler (administrateur)</button>
            }
          </div>
        </section>
      }

      <div class="stock-v2-filters" role="tablist" aria-label="Étapes de réception">
        <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="stage() === ''" (click)="setStage('')">Toutes</button>
        @for (s of stages; track s) {
          <button type="button" class="stock-v2-filter" [class.stock-v2-filter--active]="stage() === s" (click)="setStage(s)">
            {{ stageLabel(s) }}<span class="stock-v2-count">{{ counters()[s] ?? 0 }}</span>
          </button>
        }
        <input class="stock-v2-input" type="search" [ngModel]="q()" (ngModelChange)="onSearch($event)" placeholder="Référence, BL, facture…" aria-label="Rechercher une réception" />
      </div>

      <ely-data-table title="Réceptions" [subtitle]="totalElements() + ' réception(s)'">
        @if (rows().length === 0) {
          <ely-empty-state icon="move_to_inbox" title="Aucune réception" subtitle="Créez une réception depuis un bon de commande envoyé au fournisseur." />
        } @else {
          <table class="ely-table">
            <thead>
              <tr><th>Référence</th><th>Fournisseur · bon</th><th>BL</th><th class="ely-num">Lignes</th><th class="ely-num">Reçu</th><th class="ely-num">Refusé</th><th class="ely-num">Montant</th><th>Étape</th><th>Actions</th></tr>
            </thead>
            <tbody>
              @for (r of rows(); track r.id) {
                <tr>
                  <td><code>{{ r.reference }}</code><div class="stock-v2-muted">{{ r.receptionDate | date: 'dd/MM/yyyy' }}</div></td>
                  <td>{{ r.supplierName || '—' }}@if (r.purchaseOrderReference) { <div class="stock-v2-muted">{{ r.purchaseOrderReference }}</div> }</td>
                  <td>{{ r.deliveryNoteNumber || '—' }}</td>
                  <td class="ely-num">{{ r.lineCount }}</td>
                  <td class="ely-num">{{ r.quantityReceived }}</td>
                  <td class="ely-num" [class.stock-v2-gap]="r.quantityRejected > 0">{{ r.quantityRejected }}</td>
                  <td class="ely-num">{{ r.totalAmount === null ? '—' : (r.totalAmount | number: '1.0-0') }}</td>
                  <td><ely-pill [tone]="stageTone(r.stage)">{{ stageLabel(r.stage) }}</ely-pill></td>
                  <td class="stock-v2-row-actions">
                    @if (r.supplierId) {
                      <button type="button" class="ely-btn ely-btn--sm ely-btn--primary" (click)="open(r.id)">Ouvrir</button>
                    } @else {
                      <a class="ely-btn ely-btn--sm" [routerLink]="['/stock/receptions', r.id]">Ouvrir (ancien écran)</a>
                    }
                    <button type="button" class="ely-btn ely-btn--sm" (click)="downloadPdf(r)">PDF</button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="pageIndex()" [pageSize]="pageSize()" [totalElements]="totalElements()" [totalPages]="totalPages()" (pageChange)="onPage($event)" />
      </ely-data-table>
    </div>
  `,
  styles: [STOCK_V2_PAGE_STYLES],
})
export class StockReceptionV2PageComponent implements OnInit {
  private readonly api = inject(StockReceptionV2Service);
  private readonly stockApi = inject(StockV2Service);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly stages = Object.keys(RECEPTION_STAGE_LABELS) as ReceptionStage[];
  readonly rows = signal<ReceptionSummary[]>([]);
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly pageIndex = signal(0);
  readonly pageSize = signal(20);
  readonly stage = signal<ReceptionStage | ''>('');
  readonly q = signal('');
  readonly counters = signal<Partial<Record<ReceptionStage, number>>>({});
  readonly saving = signal(false);

  readonly selectedId = signal<number | null>(null);
  readonly detail = signal<ReceptionDetail | null>(null);
  readonly preview = signal<ValidationPreview | null>(null);
  readonly lines = signal<ReceptionLine[]>([]);
  readonly deliveryNote = signal('');
  readonly invoice = signal('');
  readonly refuseReason = signal('');
  readonly editable = computed(() => this.detail()?.header.stage === 'DRAFT');

  readonly showCreate = signal(false);
  readonly createMode = signal<'po' | 'free'>('po');
  readonly receivableOrders = signal<PurchaseOrder[]>([]);
  readonly poId = signal<number | null>(null);
  readonly suppliers = signal<Supplier[]>([]);
  readonly supplierId = signal<number | null>(null);
  readonly articleQuery = signal('');
  readonly articleHits = signal<PositionRow[]>([]);
  readonly freeLines = signal<DraftFreeLine[]>([]);
  readonly canCreate = computed(() =>
    this.createMode() === 'po'
      ? !!this.poId()
      : !!this.supplierId() && this.freeLines().length > 0 && this.freeLines().every((l) => l.quantityReceived > 0),
  );

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    const st = qp.get('stage') as ReceptionStage | null;
    if (st && st in RECEPTION_STAGE_LABELS) {
      this.stage.set(st);
    }
    this.q.set(qp.get('q') ?? '');
    this.pageIndex.set(readIntParam(this.route, 'page', 0));
    this.pageSize.set(readIntParam(this.route, 'size', 20) || 20);
    const fromPo = Number(qp.get('fromPo'));
    if (fromPo > 0) {
      this.toggleCreate();
      this.poId.set(fromPo);
    }
    const id = Number(qp.get('id'));
    if (id > 0) {
      this.open(id);
    }
    this.load();
  }

  load(): void {
    writeListState(this.router, this.route, {
      stage: this.stage() || null,
      q: this.q() || null,
      page: this.pageIndex() || null,
      size: this.pageSize() !== 20 ? this.pageSize() : null,
      id: this.selectedId(),
      fromPo: null,
    });
    this.api.search({ stage: this.stage(), q: this.q(), page: this.pageIndex(), size: this.pageSize() }).subscribe({
      next: (page) => {
        this.rows.set(page.content);
        this.totalElements.set(page.page.totalElements);
        this.totalPages.set(page.page.totalPages);
      },
      error: () => this.alert.showError('Les réceptions n’ont pas pu être chargées.'),
    });
    this.api.counters().subscribe({ next: (c) => this.counters.set(c), error: () => this.counters.set({}) });
  }

  setStage(s: ReceptionStage | ''): void {
    this.stage.set(s);
    this.pageIndex.set(0);
    this.load();
  }

  onSearch(value: string): void {
    this.q.set(value);
    this.pageIndex.set(0);
    this.load();
  }

  onPage(ev: ElyPageChangeEvent): void {
    this.pageIndex.set(ev.page);
    this.pageSize.set(ev.size);
    this.load();
  }

  stageLabel(s: ReceptionStage): string {
    return RECEPTION_STAGE_LABELS[s] ?? s;
  }

  stageTone(s: ReceptionStage): ElyPillTone {
    return STAGE_TONES[s] ?? 'info';
  }

  control(l: ReceptionLine): { label: string; tone: ElyPillTone } {
    return lineControl(l);
  }

  open(id: number): void {
    this.selectedId.set(id);
    this.api.get(id).subscribe({
      next: (d) => this.show(d),
      error: () => this.alert.showError('La réception n’a pas pu être ouverte.'),
    });
  }

  closeDetail(): void {
    this.selectedId.set(null);
    this.detail.set(null);
    this.preview.set(null);
    this.load();
  }

  private show(d: ReceptionDetail): void {
    this.selectedId.set(d.header.id);
    this.detail.set(d);
    this.lines.set(d.lines.map((l) => ({ ...l })));
    this.deliveryNote.set(d.header.deliveryNoteNumber ?? '');
    this.invoice.set(d.header.invoiceNumber ?? '');
    this.refuseReason.set('');
    this.preview.set(null);
    if (d.header.stage === 'DRAFT' || d.header.stage === 'TO_VALIDATE') {
      this.api.preview(d.header.id).subscribe({ next: (p) => this.preview.set(p), error: () => this.preview.set(null) });
    }
    this.load();
  }

  setLine(index: number, field: keyof ReceptionLine, value: unknown): void {
    this.lines.update((lines) =>
      lines.map((l, i) => {
        if (i !== index) {
          return l;
        }
        const next = { ...l, [field]: typeof l[field] === 'number' || field === 'unitPrice' ? Number(value) || 0 : value };
        next.quantityAccepted = Math.max(0, next.quantityReceived - next.quantityRejected);
        return next;
      }),
    );
  }

  private payload() {
    return {
      deliveryNoteNumber: this.deliveryNote(),
      invoiceNumber: this.invoice(),
      lines: this.lines().map((l) => ({
        itemId: l.itemId,
        quantityReceived: l.quantityReceived,
        quantityRejected: l.quantityRejected,
        rejectionReason: l.rejectionReason ?? '',
        unitPrice: this.detail()?.pricesVisible ? l.unitPrice : null,
        priceComment: l.priceComment ?? '',
      })),
    };
  }

  save(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.saving.set(true);
    this.api.update(id, this.payload()).subscribe({
      next: (d) => {
        this.saving.set(false);
        this.alert.showSuccess('Brouillon enregistré.');
        this.show(d);
      },
      error: (err) => this.fail(err, 'Enregistrement refusé.'),
    });
  }

  submit(): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.saving.set(true);
    this.api
      .update(id, this.payload())
      .pipe(switchMap(() => this.api.action(id, 'submit')))
      .subscribe({
        next: (d) => {
          this.saving.set(false);
          this.alert.showSuccess('Réception soumise au responsable.');
          this.show(d);
        },
        error: (err) => this.fail(err, 'Soumission refusée.'),
      });
  }

  act(action: 'validate' | 'refuse' | 'cancel', body: Record<string, unknown> = {}): void {
    const id = this.selectedId();
    if (!id) {
      return;
    }
    this.saving.set(true);
    this.api.action(id, action, body).subscribe({
      next: (d) => {
        this.saving.set(false);
        const done = { validate: 'validée : la quantité acceptée est en stock', refuse: 'refusée', cancel: 'annulée' }[action];
        this.alert.showSuccess(`Réception ${d.header.reference} ${done}.`);
        this.show(d);
      },
      error: (err) => this.fail(err, 'Opération refusée.'),
    });
  }

  downloadPdf(r: ReceptionSummary): void {
    this.api.downloadPdf(r.id, r.reference).subscribe({
      error: () => this.alert.showError('Le bon de réception n’a pas pu être téléchargé.'),
    });
  }

  toggleCreate(): void {
    this.showCreate.update((v) => !v);
    if (!this.showCreate()) {
      return;
    }
    if (this.receivableOrders().length === 0) {
      this.stockApi.getPurchaseOrders({ page: 0, size: 100 }).subscribe((page) =>
        this.receivableOrders.set(
          page.content.filter((po) => ['APPROVED', 'SENT', 'PARTIALLY_RECEIVED'].includes(po.status)),
        ),
      );
    }
    if (this.suppliers().length === 0) {
      this.stockApi.getSuppliers('', 0, 100).subscribe((page) => this.suppliers.set(page.content));
    }
  }

  searchArticles(q: string): void {
    this.articleQuery.set(q);
    if (q.trim().length < 2) {
      this.articleHits.set([]);
      return;
    }
    this.stockApi.getPositions({ q: q.trim(), page: 0, size: 8 }).subscribe((page) => this.articleHits.set(page.content));
  }

  addFreeLine(p: PositionRow): void {
    if (this.freeLines().some((l) => l.articleId === p.articleId)) {
      return;
    }
    this.freeLines.update((l) => [...l, { articleId: p.articleId, articleName: p.articleName, quantityReceived: 1, unitPrice: null }]);
  }

  setFree(index: number, field: 'quantityReceived' | 'unitPrice', value: number): void {
    this.freeLines.update((lines) => lines.map((l, i) => (i === index ? { ...l, [field]: Number(value) || 0 } : l)));
  }

  removeFree(index: number): void {
    this.freeLines.update((lines) => lines.filter((_, i) => i !== index));
  }

  create(): void {
    if (!this.canCreate()) {
      return;
    }
    this.saving.set(true);
    const payload =
      this.createMode() === 'po'
        ? { purchaseOrderId: this.poId() }
        : {
            supplierId: this.supplierId(),
            lines: this.freeLines().map((l) => ({ articleId: l.articleId, quantityReceived: l.quantityReceived, unitPrice: l.unitPrice })),
          };
    this.api.create(payload).subscribe({
      next: (d) => {
        this.saving.set(false);
        this.showCreate.set(false);
        this.freeLines.set([]);
        this.poId.set(null);
        this.alert.showSuccess(`Réception ${d.header.reference} créée : saisissez ce qui est réellement livré.`);
        this.show(d);
      },
      error: (err) => this.fail(err, 'Création refusée.'),
    });
  }

  private fail(err: { error?: { message?: string } }, fallback: string): void {
    this.saving.set(false);
    this.alert.showError(err?.error?.message || fallback);
  }
}
