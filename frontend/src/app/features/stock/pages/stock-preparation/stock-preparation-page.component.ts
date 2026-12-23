import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { AuthService } from '@features/auth/service/auth.service';
import {
  GapDecision,
  PreparationLine,
  PreparationView,
  PrepareLineInput,
  StockPreparationService,
} from '../../services/stock-preparation.service';
import { STOCK_V2_PAGE_STYLES } from '../../utils/stock-v2-page.styles';

interface PickLine extends PreparationLine {
  picked: number;
  decision: GapDecision | null;
  note: string;
}

/** Lignes à envoyer et première ligne en écart sans décision (bloquante). */
export function preparePayload(lines: Pick<PickLine, 'itemId' | 'picked' | 'quantityReserved' | 'decision' | 'note' | 'articleName'>[]): {
  lines: PrepareLineInput[];
  missingDecision: string | null;
} {
  const missing = lines.find((l) => l.picked < l.quantityReserved && !l.decision);
  return {
    missingDecision: missing ? missing.articleName : null,
    lines: lines.map((l) => ({
      itemId: l.itemId,
      quantityPrepared: l.picked,
      gapDecision: l.picked < l.quantityReserved ? l.decision : null,
      note: l.note?.trim() || null,
    })),
  };
}

@Component({
  selector: 'app-stock-preparation-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ElyPillComponent],
  template: `
    <div class="stock-v2-page">
      @if (view(); as v) {
        <ely-page-header
          [surtitle]="'DEMANDE ' + v.header.reference + ' · ' + (v.header.activityType === 'TONTINE' ? 'TONTINE' : 'CRÉDIT')"
          [title]="'Préparation pour ' + v.header.commercialUsername"
          subtitle="Prélever ligne par ligne dans l'ordre des rayons ; rien ne sort du stock avant la remise."
          icon="inventory"
        >
          <div elyHeaderActions class="stock-v2-actions">
            <a class="ely-btn" routerLink="/stock/demandes" [queryParams]="{ stage: v.header.stage }">Retour aux demandes</a>
            <button type="button" class="ely-btn" (click)="downloadPdf()">Bon de préparation</button>
            @if (canPrepare()) {
              <button type="button" class="ely-btn ely-btn--primary" [disabled]="busy()" (click)="prepare()">Marquer préparée</button>
            }
          </div>
        </ely-page-header>

        <div class="stock-v2-filters" aria-label="Étapes de la demande">
          <span class="stock-v2-filter stock-v2-filter--active">1 · Créée</span>
          <span class="stock-v2-filter" [class.stock-v2-filter--active]="v.header.stage !== 'TO_VALIDATE'">2 · Validée · stock réservé</span>
          <span class="stock-v2-filter" [class.stock-v2-filter--active]="v.header.stage === 'READY' || v.header.stage === 'DELIVERED'">3 · Préparée</span>
          <span class="stock-v2-filter" [class.stock-v2-filter--active]="v.header.stage === 'DELIVERED'">4 · Remise au commercial</span>
        </div>

        <ely-data-table title="Lignes à prélever" subtitle="Triées par rayon · lots proposés en FIFO">
          <table class="ely-table">
            <thead>
              <tr><th>Rayon</th><th>Article</th><th>Lot proposé</th><th class="ely-num">Demandé</th><th class="ely-num">Réservé</th><th class="ely-num">Prélevé</th><th>Écart</th></tr>
            </thead>
            <tbody>
              @for (l of lines(); track l.itemId; let i = $index) {
                <tr>
                  <td><code>{{ l.binLocation || '—' }}</code></td>
                  <td>{{ l.articleName }}</td>
                  <td class="stock-v2-muted">
                    @for (lot of l.lots; track lot.lotId) { <div>{{ lot.lotCode || 'Lot #' + lot.lotId }} × {{ lot.quantityToPick }}</div> }
                    @if (!l.lots.length) { — }
                  </td>
                  <td class="ely-num">{{ l.quantityRequested }}</td>
                  <td class="ely-num">{{ l.quantityReserved }}</td>
                  <td class="ely-num">
                    @if (canPrepare()) {
                      <input class="stock-v2-qty" type="number" min="0" [max]="l.quantityReserved" [ngModel]="l.picked"
                        (ngModelChange)="setPicked(i, $event)" [attr.aria-label]="'Prélevé ' + l.articleName" />
                    } @else { {{ l.quantityPrepared ?? '—' }} }
                  </td>
                  <td>
                    @if (l.picked < l.quantityReserved) {
                      @if (canPrepare()) {
                        <select class="stock-v2-select" [ngModel]="l.decision" (ngModelChange)="setDecision(i, $event)" [attr.aria-label]="'Décision ' + l.articleName">
                          <option [ngValue]="null">{{ l.quantityReserved - l.picked }} de moins : choisir…</option>
                          <option ngValue="BACKORDER">Reliquat pour le commercial</option>
                          <option ngValue="TARGETED_COUNT">Écart de stock (comptage ciblé)</option>
                        </select>
                      } @else {
                        <ely-pill tone="warn">{{ l.decision === 'TARGETED_COUNT' ? 'Comptage ciblé' : 'Reliquat' }}</ely-pill>
                      }
                    } @else if (l.quantityShortage > 0) {
                      <ely-pill tone="late">{{ l.quantityShortage }} en reliquat</ely-pill>
                    } @else {
                      <ely-pill tone="ok">Complet</ely-pill>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </ely-data-table>

        <section class="stock-v2-card" aria-label="Remise">
          <h3>Remise</h3>
          @if (v.header.stage === 'READY' && canHandOver()) {
            <p class="stock-v2-muted">
              Préparée par {{ v.header.preparedBy || '—' }}. À la remise, le magasinier indique qui reçoit la marchandise et le commercial signe le bon.
              Seule la quantité préparée sort du stock.
            </p>
            <div class="stock-v2-form">
              <label>Reçu par
                <input class="stock-v2-input" type="text" [ngModel]="receivedBy()" (ngModelChange)="receivedBy.set($event)" placeholder="Nom de la personne qui reçoit" />
              </label>
            </div>
            <div class="stock-v2-footer">
              <button type="button" class="ely-btn ely-btn--primary" [disabled]="busy() || !receivedBy().trim()" (click)="handOver()">Remettre</button>
            </div>
          } @else if (v.header.stage === 'DELIVERED') {
            <p>Remise le {{ (v.header.handedOverAt || v.header.deliveryDate) | date: 'dd/MM/yyyy HH:mm' }}@if (v.header.handedOverTo) {, reçue par <strong>{{ v.header.handedOverTo }}</strong>}.</p>
          } @else if (v.header.stage === 'READY') {
            <p class="stock-v2-muted">Demande préparée.</p>
          } @else {
            <p class="stock-v2-muted">La remise sera possible une fois la demande préparée.</p>
          }
        </section>
      }
    </div>
  `,
  styles: [STOCK_V2_PAGE_STYLES],
})
export class StockPreparationPageComponent implements OnInit {
  private readonly api = inject(StockPreparationService);
  private readonly alert = inject(AlertService);
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly view = signal<PreparationView | null>(null);
  readonly lines = signal<PickLine[]>([]);
  readonly receivedBy = signal('');
  readonly busy = signal(false);
  readonly canPrepare = computed(() => {
    const stage = this.view()?.header.stage;
    return stage === 'TO_PREPARE' || stage === 'READY';
  });
  readonly canHandOver = computed(() => this.auth.hasRole('ROLE_HAND_OVER_COMMERCIAL_STOCK'));

  ngOnInit(): void {
    this.reload();
  }

  private get id(): number {
    return Number(this.route.snapshot.paramMap.get('id'));
  }

  reload(): void {
    this.api.preparation(this.id).subscribe({
      next: (v) => this.show(v),
      error: () => this.alert.showError('La demande n’a pas pu être chargée.'),
    });
  }

  private show(v: PreparationView): void {
    this.view.set(v);
    this.lines.set(
      v.lines.map((l) => ({
        ...l,
        picked: l.quantityPrepared ?? l.quantityReserved,
        decision: l.gapDecision,
        note: l.preparationNote ?? '',
      })),
    );
  }

  setPicked(index: number, value: number): void {
    this.lines.update((lines) =>
      lines.map((l, i) => (i === index ? { ...l, picked: Math.max(0, Math.min(l.quantityReserved, Number(value) || 0)) } : l)),
    );
  }

  setDecision(index: number, value: GapDecision | null): void {
    this.lines.update((lines) => lines.map((l, i) => (i === index ? { ...l, decision: value } : l)));
  }

  prepare(): void {
    const payload = preparePayload(this.lines());
    if (payload.missingDecision) {
      this.alert.showError(`Choisissez la décision sur l’écart de « ${payload.missingDecision} ».`);
      return;
    }
    this.busy.set(true);
    this.api.prepare(this.id, payload.lines).subscribe({
      next: (v) => {
        this.busy.set(false);
        this.alert.showSuccess('Demande préparée : elle est prête à remettre.');
        this.show(v);
      },
      error: (err) => {
        this.busy.set(false);
        this.alert.showError(err?.error?.message || 'Préparation refusée.');
      },
    });
  }

  handOver(): void {
    this.busy.set(true);
    this.api.handOver(this.id, this.receivedBy()).subscribe({
      next: (row) => {
        this.busy.set(false);
        this.alert.showSuccess(`Demande ${row.reference} remise : la quantité préparée est sortie du stock.`);
        this.router.navigate(['/stock/demandes'], { queryParams: { stage: 'DELIVERED' } });
      },
      error: (err) => {
        this.busy.set(false);
        this.alert.showError(err?.error?.message || 'Remise refusée.');
      },
    });
  }

  downloadPdf(): void {
    const v = this.view();
    if (!v) {
      return;
    }
    this.api.downloadPickingList(v.header.id, v.header.reference).subscribe({
      error: () => this.alert.showError('Le bon de préparation n’a pas pu être téléchargé.'),
    });
  }
}
