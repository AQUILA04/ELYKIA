import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
  ElySegmentedComponent,
  ElySegmentedOption,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineOrderRow, TontineV2Service, apiMessage, applyTontinePageChange, downloadTontineReceipt, fcfa } from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-handovers',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyEmptyStateComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
    ElySegmentedComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Commandes & remises · Stock commercial continu"
        title="Remises tontine"
        subtitle="La remise consomme le stock continu du commercial (FIFO), crée la vente tontine soldée et crédite le reliquat au compte client dans une seule transaction."
        icon="local_shipping"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/orders">Pipeline commandes</a>
        </div>
      </ely-page-header>

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <ely-segmented [options]="tabOptions" [value]="tab()" ariaLabel="Filtre remises" (valueChange)="onTabChange($event)" />
          <input class="tontine-input" [(ngModel)]="commercial" placeholder="Commercial" aria-label="Commercial" />
          <input class="tontine-input tontine-mono" type="date" [(ngModel)]="plannedDate" aria-label="Date prévue" />
          <button type="button" class="tontine-btn" (click)="applyFilters()">Filtrer</button>
        </div>

        @if (loading()) {
          <ely-empty-state title="Chargement des remises" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucune remise trouvée" icon="local_shipping" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th>Référence</th>
                  <th>Membre</th>
                  <th>Commercial</th>
                  <th>Date prévue</th>
                  <th class="tontine-num">Marchandise</th>
                  <th class="tontine-num">Reliquat → compte</th>
                  <th>Reçu</th>
                  <th>État</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                @for (h of pageData().content; track h.deliveryId) {
                  <tr>
                    <td class="tontine-mono">{{ h.reference || '#' + h.deliveryId }}</td>
                    <td>
                      @if (h.memberId) {
                        <a class="tontine-link" [routerLink]="['/tontine/members', h.memberId]">{{ h.clientName }}</a>
                      } @else {
                        {{ h.clientName }}
                      }
                    </td>
                    <td class="tontine-mono">{{ h.commercialUsername || '—' }}</td>
                    <td class="tontine-mono">{{ h.plannedDeliveryDate || '—' }}</td>
                    <td class="tontine-num">{{ money(h.totalAmount) }}</td>
                    <td class="tontine-num">{{ money(h.remainingBalance) }}</td>
                    <td class="tontine-mono">{{ h.authenticityCode || '—' }}</td>
                    <td><ely-pill [tone]="h.status === 'DELIVERED' ? 'ok' : h.status === 'READY' ? 'accent' : 'primary'">{{ labelStatus(h.status) }}</ely-pill></td>
                    <td>
                      <div class="tontine-actions">
                        @if (h.status === 'VALIDATED' || h.status === 'READY') {
                          <button type="button" class="tontine-btn tontine-btn--sm tontine-btn--primary" [disabled]="busy()" (click)="deliver(h.deliveryId)">
                            Remettre au client
                          </button>
                        }
                        <button type="button" class="tontine-btn tontine-btn--sm" (click)="downloadReceipt(h.deliveryId)">Reçu PDF</button>
                        @if (h.status === 'DELIVERED') {
                          <button type="button" class="tontine-btn tontine-btn--sm" [disabled]="busy()" (click)="cancelDelivered(h.deliveryId)">Annuler la livraison</button>
                        }
                      </div>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <ely-paginator
            [pageIndex]="pageData().page.number"
            [pageSize]="pageData().page.size"
            [totalElements]="pageData().page.totalElements"
            [totalPages]="pageData().page.totalPages"
            (pageChange)="onPageChange($event)"
          />
        }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineHandoversComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly alerts = inject(AlertService);

  readonly loading = signal(true);
  readonly busy = signal(false);
  readonly tab = signal<'READY' | 'VALIDATED' | 'DELIVERED'>('READY');
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineOrderRow>>(emptyElyPage());

  commercial = '';
  plannedDate = '';

  readonly tabOptions: readonly ElySegmentedOption<'READY' | 'VALIDATED' | 'DELIVERED'>[] = [
    { value: 'READY', label: 'Prêtes à remettre' },
    { value: 'VALIDATED', label: 'Validées' },
    { value: 'DELIVERED', label: 'Remises faites' },
  ];

  ngOnInit(): void {
    this.load();
  }

  onTabChange(next: 'READY' | 'VALIDATED' | 'DELIVERED'): void {
    this.tab.set(next);
    this.page.set(0);
    this.load();
  }

  applyFilters(): void {
    this.page.set(0);
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    applyTontinePageChange(this.page, this.size, ev, () => this.load());
  }

  load(): void {
    this.loading.set(true);
    this.api
      .handovers({
        commercial: this.commercial.trim() || undefined,
        plannedDate: this.plannedDate || undefined,
        status: this.tab(),
        page: this.page(),
        size: this.size(),
      })
      .subscribe({
        next: (data) => {
          this.pageData.set(data);
          this.loading.set(false);
        },
        error: (err) => {
          this.loading.set(false);
          this.alerts.showError(apiMessage(err, 'Impossible de charger les remises.'));
        },
      });
  }

  deliver(deliveryId: number): void {
    this.busy.set(true);
    this.api.deliverHandover(deliveryId).subscribe({
      next: () => {
        this.busy.set(false);
        this.alerts.showSuccess('Remise enregistrée : stock FIFO déduit et reliquat crédité au compte client.');
        this.load();
      },
      error: (err) => {
        this.busy.set(false);
        this.alerts.showError(apiMessage(err, 'Remise refusée.'));
      },
    });
  }

  cancelDelivered(deliveryId: number): void {
    void this.alerts.showConfirmation(
      'Annuler la livraison',
      'La vente, le stock du commercial et le reliquat seront défaits. Indiquez ensuite le motif.',
      'Continuer',
      'Retour',
    ).then((ok) => {
      if (!ok) return;
      void this.alerts.showPrompt({
        title: 'Motif d’annulation',
        message: 'Le motif est obligatoire. Il reste sur la livraison annulée.',
        inputLabel: 'Motif',
        confirmButtonText: 'Annuler la livraison',
        cancelButtonText: 'Retour',
        minLength: 3,
      }).then((reason) => {
        if (!reason) {
          return;
        }
        this.busy.set(true);
        this.api.cancelDelivered(deliveryId, reason).subscribe({
          next: () => {
            this.busy.set(false);
            this.alerts.showSuccess('Livraison annulée.');
            this.load();
          },
          error: (err) => {
            this.busy.set(false);
            this.alerts.showError(apiMessage(err, 'Annulation de la livraison refusée.'));
          },
        });
      });
    });
  }

  downloadReceipt(deliveryId: number): void {
    downloadTontineReceipt(
      this.api.orderReceiptPdf(deliveryId),
      `recu-remise-${deliveryId}.pdf`,
      (message) => this.alerts.showError(message),
    );
  }

  money(v: number): string {
    return fcfa(v);
  }

  labelStatus(s: string): string {
    if (s === 'READY') return 'Prête';
    if (s === 'VALIDATED') return 'Validée';
    if (s === 'DELIVERED') return 'Livrée';
    return s;
  }
}
