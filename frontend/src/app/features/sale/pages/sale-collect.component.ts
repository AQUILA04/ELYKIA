import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NgxPermissionsService } from 'ngx-permissions';
import {
  ElyDataTableComponent,
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
} from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { ClientService } from '../../client/service/client.service';
import { CollectionEntryService, CollectionUnit, CreditToCollect } from '../collection-entry.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

export const ENTRY_FOR_OTHERS = 'ROLE_RECOVERY_ENTRY_FOR_OTHERS';

export interface CollectionLine {
  credit: CreditToCollect;
  amount: number;
  /** `pending` : à envoyer ; `unknown` : envoi sans réponse ; `failed` : refusé ; `done` : encaissé. */
  state: 'pending' | 'unknown' | 'failed' | 'done';
  recoveryId?: string;
  error?: string;
}

/**
 * Saisie des encaissements d'un commercial : montant libre par vente, envoi en un lot,
 * résultat ligne par ligne. Le billetage et la fermeture de caisse restent dans Finance.
 */
@Component({
  selector: 'app-sales-collect',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule, FormsModule, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent,
    ElyPaginatorComponent,
  ],
  template: `
    <div class="sale-page">
      <ely-page-header surtitle="VENTES" title="Saisir des encaissements" subtitle="Montants reçus des clients sur les ventes à crédit en cours." icon="payments" />

      <div class="sale-card sale-form">
        @if (canChooseCommercial()) {
          <label>Commercial
            <select class="sale-input" data-testid="e2e-collect-commercial" [ngModel]="collector()" (ngModelChange)="chooseCommercial($event)">
              <option value="">Choisir…</option>
              @for (c of commercials(); track c.username) {
                <option [value]="c.username">{{ c.label }}</option>
              }
            </select>
          </label>
        }
        <label>Rechercher
          <input class="sale-input" data-testid="e2e-collect-search" placeholder="Client, quartier ou référence" [(ngModel)]="search" (change)="load(0)" />
        </label>
      </div>

      <ely-data-table title="Ventes à encaisser">
        @if (page().content.length === 0) {
          <ely-empty-state icon="payments" title="Aucune vente à encaisser" [subtitle]="collector() ? 'Aucun crédit en cours ne correspond.' : 'Choisissez un commercial.'" />
        } @else {
          <table class="ely-table">
            <thead>
              <tr><th>Client</th><th>Quartier</th><th>Vente</th><th class="sale-num">Mise</th><th class="sale-num">Reste</th><th class="sale-num">Reliquat</th><th>Montant reçu</th><th>Résultat</th></tr>
            </thead>
            <tbody>
              @for (row of page().content; track row.creditId) {
                <tr>
                  <td>{{ row.clientName }}</td>
                  <td>{{ row.quarter || '—' }}</td>
                  <td class="sale-code">{{ row.reference }}</td>
                  <td class="sale-num">{{ row.dailyStake | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.remaining | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ row.reliquat | number: '1.0-0' }}</td>
                  <td>
                    <div class="sale-actions">
                      <input class="sale-input collect-amount" type="number" min="0" step="1" [attr.aria-label]="'Montant reçu de ' + row.clientName"
                        [ngModel]="lines().get(row.creditId)?.amount ?? null" (ngModelChange)="setAmount(row, $event)" [disabled]="isLocked(row.creditId)" />
                      <button type="button" class="sale-btn" (click)="setDailyStake(row)" [disabled]="isLocked(row.creditId)">Mise du jour</button>
                    </div>
                  </td>
                  <td>
                    @if (lines().get(row.creditId); as line) {
                      @switch (line.state) {
                        @case ('done') { <span class="collect-ok">Encaissé</span> }
                        @case ('failed') { <span class="collect-ko">Refusé : {{ line.error }}</span> }
                        @case ('unknown') { <span class="collect-ko">Sans réponse : renvoyez</span> }
                        @default {
                          @if (line.amount > row.remaining) { <span class="collect-ko">Dépasse le reste à payer</span> }
                        }
                      }
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
        <ely-paginator elyTableFooter [pageIndex]="page().page.number" [pageSize]="page().page.size"
          [totalElements]="page().page.totalElements" [totalPages]="page().page.totalPages" (pageChange)="onPage($event)" />
      </ely-data-table>

      @if (failedLines().length) {
        <div class="sale-card" role="alert">
          <strong>{{ failedLines().length }} encaissement(s) non enregistré(s)</strong>
          @for (line of failedLines(); track line.credit.creditId) {
            <div class="sale-row">
              <span>{{ line.credit.clientName }} · {{ line.credit.reference }} · {{ line.error || 'sans réponse du serveur' }}</span>
              <strong class="sale-num">{{ line.amount | number: '1.0-0' }} F</strong>
            </div>
          }
        </div>
      }

      <div class="sale-card sale-row">
        <span>{{ toSend().length }} montant(s) à envoyer · <strong>{{ total() | number: '1.0-0' }} F</strong></span>
        <button type="button" class="sale-btn sale-btn--primary" data-testid="e2e-collect-send" (click)="send()" [disabled]="sending() || toSend().length === 0">
          {{ sending() ? 'Envoi…' : 'Enregistrer les encaissements' }}
        </button>
      </div>
    </div>
  `,
  styles: [
    SALE_PAGE_STYLES,
    `
      .collect-amount { width: 110px; }
      .collect-ok { color: var(--ely-color-success, #1b7f3b); font-weight: 600; }
      .collect-ko { color: var(--ely-color-danger, #b3261e); font-weight: 600; }
    `,
  ],
})
export class SalesCollectComponent implements OnInit {
  private readonly api = inject(CollectionEntryService);
  private readonly clients = inject(ClientService);
  private readonly tokens = inject(TokenStorageService);
  private readonly permissions = inject(NgxPermissionsService);
  private readonly alert = inject(AlertService);

  readonly canChooseCommercial = signal(false);
  readonly commercials = signal<{ username: string; label: string }[]>([]);
  readonly collector = signal('');
  readonly page = signal<ElyPage<CreditToCollect>>(emptyElyPage<CreditToCollect>(25));
  /** Saisies conservées d'une page et d'une recherche à l'autre. */
  readonly lines = signal(new Map<number, CollectionLine>());
  readonly sending = signal(false);

  readonly toSend = computed(() =>
    [...this.lines().values()].filter((l) => l.state !== 'done' && l.amount > 0 && l.amount <= l.credit.remaining),
  );
  readonly total = computed(() => this.toSend().reduce((sum, l) => sum + l.amount, 0));
  readonly failedLines = computed(() =>
    [...this.lines().values()].filter((l) => l.state === 'failed' || l.state === 'unknown'),
  );

  search = '';

  ngOnInit(): void {
    this.permissions.hasPermission(ENTRY_FOR_OTHERS).then((allowed) => {
      this.canChooseCommercial.set(allowed);
      if (allowed) {
        this.loadCommercials();
      } else {
        this.chooseCommercial(this.tokens.getUser()?.username ?? '');
      }
    });
  }

  chooseCommercial(username: string): void {
    this.collector.set(username);
    this.lines.set(new Map());
    this.load(0);
  }

  load(index: number): void {
    const collector = this.collector();
    if (!collector) {
      this.page.set(emptyElyPage<CreditToCollect>(this.page().page.size));
      return;
    }
    this.api.toCollect(collector, this.search.trim(), index, this.page().page.size).subscribe({
      next: (page) => this.page.set(page),
      error: (err) => this.alert.showError(err?.error?.message || 'Impossible de charger les ventes à encaisser.'),
    });
  }

  onPage(event: ElyPageChangeEvent): void {
    this.page.update((p) => ({ ...p, page: { ...p.page, size: event.size } }));
    this.load(event.page);
  }

  isLocked(creditId: number): boolean {
    const state = this.lines().get(creditId)?.state;
    // Sans réponse du serveur, le montant est figé : le renvoi garde la même référence, donc pas de doublon.
    return this.sending() || state === 'done' || state === 'unknown';
  }

  setAmount(credit: CreditToCollect, value: number | null): void {
    const lines = new Map(this.lines());
    if (value === null || !(value > 0)) {
      lines.delete(credit.creditId);
    } else {
      lines.set(credit.creditId, { credit, amount: value, state: 'pending' });
    }
    this.lines.set(lines);
  }

  setDailyStake(credit: CreditToCollect): void {
    this.setAmount(credit, Math.min(credit.dailyStake, credit.remaining));
  }

  send(): void {
    const batch = this.toSend();
    if (this.sending() || batch.length === 0) {
      return;
    }
    const stamp = Date.now();
    const units: CollectionUnit[] = batch.map((line) => ({
      creditId: line.credit.creditId,
      clientId: line.credit.clientId,
      amount: line.amount,
      recoveryId: line.recoveryId ?? `TFJ-${line.credit.creditId}-${stamp}`,
    }));
    this.sending.set(true);
    this.api.send(this.collector(), units).subscribe({
      next: (result) => {
        const errors = new Map(result.failedRecoveries.map((f) => [f.recoveryId, f.errorMessage]));
        const done = new Set(result.successRecoveryIds);
        this.mark(units, (unit) =>
          done.has(unit.recoveryId)
            ? { state: 'done', recoveryId: unit.recoveryId }
            : // Refus définitif : la ligne pourra être corrigée puis renvoyée.
              { state: 'failed', error: errors.get(unit.recoveryId) ?? 'refusé par le serveur' },
        );
        this.sending.set(false);
        if (errors.size === 0) {
          this.alert.showDefaultSucces(`${done.size} encaissement(s) enregistré(s).`);
        } else {
          this.alert.showError(`${done.size} enregistré(s), ${errors.size} refusé(s). Voyez le détail sous la liste.`);
        }
        this.load(this.page().page.number);
      },
      error: (err) => {
        const refused = err?.status >= 400 && err?.status < 500;
        const message = err?.error?.message;
        this.mark(units, (unit) =>
          refused ? { state: 'failed', error: message } : { state: 'unknown', recoveryId: unit.recoveryId },
        );
        this.sending.set(false);
        this.alert.showError(message || 'Envoi sans réponse du serveur. Renvoyez : rien ne sera compté deux fois.');
      },
    });
  }

  private mark(units: CollectionUnit[], outcome: (unit: CollectionUnit) => Partial<CollectionLine>): void {
    const lines = new Map(this.lines());
    for (const unit of units) {
      const line = lines.get(unit.creditId);
      if (line) {
        lines.set(unit.creditId, { credit: line.credit, amount: line.amount, state: 'pending', ...outcome(unit) });
      }
    }
    this.lines.set(lines);
  }

  private loadCommercials(): void {
    this.clients.getAgents().subscribe({
      next: (rows: any[]) => {
        this.commercials.set(
          (rows ?? []).map((r) => ({
            username: r.username,
            label: [r.firstname, r.lastname].filter(Boolean).join(' ') || r.username,
          })),
        );
      },
      error: () => this.alert.showError('Impossible de charger la liste des commerciaux.'),
    });
  }
}
