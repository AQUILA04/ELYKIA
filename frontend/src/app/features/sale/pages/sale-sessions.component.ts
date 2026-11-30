import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ElyDataTableComponent, ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { CashSession, SalesService, ZReport } from '../sales.service';
import { SALE_PAGE_STYLES } from '../sale-page.styles';

@Component({
  selector: 'app-sales-sessions',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, RouterLink, ElyPageHeaderComponent, ElyDataTableComponent, ElyEmptyStateComponent],
  template: `
    <div class="sale-page">
      <ely-page-header
        surtitle="CAISSE"
        title="Sessions de caisse"
        subtitle="Ouverture, clôture et ticket Z. Seules les espèces entrent dans le tiroir."
        icon="account_balance_wallet"
      >
        <a elyHeaderActions class="sale-btn" routerLink="/sales/pos">Point de vente</a>
      </ely-page-header>

      <section class="sale-card">
        @if (current(); as session) {
          <p>Session ouverte le {{ session.sessionDate }} · fond {{ session.openingFloat | number: '1.0-0' }} F · attendu {{ session.expectedClosing | number: '1.0-0' }} F</p>
          <div class="sale-form">
            <label>
              Comptage (F)
              <input class="sale-input" type="number" min="0" [(ngModel)]="counted" />
            </label>
            <label>
              Motif si écart
              <input class="sale-input" [(ngModel)]="notes" />
            </label>
          </div>
          <div class="sale-actions">
            <button type="button" class="sale-btn sale-btn--primary" (click)="close(session)">Clôturer</button>
            <button type="button" class="sale-btn" (click)="showZ(session.id)">Ticket Z</button>
          </div>
        } @else {
          <label class="sale-field">
            Fond de caisse (F)
            <input class="sale-input" type="number" min="0" [(ngModel)]="openingFloat" />
          </label>
          <button type="button" class="sale-btn sale-btn--primary" (click)="open()">Ouvrir la session</button>
        }
      </section>

      @if (z(); as report) {
        <section class="sale-card">
          <strong>Ticket Z · {{ report.sessionDate }} · {{ report.cashier }}</strong>
          <p class="sale-muted">Espèces {{ report.cashAmount | number: '1.0-0' }} F · Flooz {{ report.floozAmount | number: '1.0-0' }} F · Mixx by Yas {{ report.mixxByYasAmount | number: '1.0-0' }} F · Annulations {{ report.reversals | number: '1.0-0' }} F</p>
          <p class="sale-muted">Ventes nettes de remise · dont remises {{ report.discountAmount | number: '1.0-0' }} F</p>
          <p>Attendu tiroir {{ report.expectedClosing | number: '1.0-0' }} F</p>
          <button type="button" class="sale-btn" (click)="download(report.sessionId)">Télécharger le PDF</button>
        </section>
      }

      <ely-data-table title="Sessions de la journée">
        @if (sessions().length === 0) {
          <ely-empty-state icon="account_balance_wallet" title="Aucune session aujourd'hui" />
        } @else {
          <table class="ely-table">
            <thead>
              <tr>
                <th>Caissier</th>
                <th>Statut</th>
                <th class="sale-num">Encaissé</th>
                <th class="sale-num">Attendu</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              @for (session of sessions(); track session.id) {
                <tr>
                  <td>{{ session.cashierUsername }}</td>
                  <td>{{ session.status === 'OPEN' ? 'Ouverte' : 'Clôturée' }}</td>
                  <td class="sale-num">{{ session.totalReceipts | number: '1.0-0' }}</td>
                  <td class="sale-num">{{ session.expectedClosing | number: '1.0-0' }}</td>
                  <td><button type="button" class="sale-btn" (click)="showZ(session.id)">Z</button></td>
                </tr>
              }
            </tbody>
          </table>
        }
      </ely-data-table>
    </div>
  `,
  styles: [SALE_PAGE_STYLES],
})
export class SalesSessionsComponent implements OnInit {
  private readonly sales = inject(SalesService);
  private readonly alerts = inject(AlertService);

  openingFloat = 0;
  counted = 0;
  notes = '';
  readonly current = signal<CashSession | null>(null);
  readonly sessions = signal<CashSession[]>([]);
  readonly z = signal<ZReport | null>(null);

  ngOnInit(): void {
    this.refresh();
  }

  open(): void {
    this.sales.openSession(Number(this.openingFloat) || 0).subscribe({
      next: () => this.refresh(),
      error: (err) => this.fail(err),
    });
  }

  close(session: CashSession): void {
    this.sales.closeSession(session.id, Number(this.counted) || 0, this.notes).subscribe({
      next: () => this.refresh(),
      error: (err) => this.fail(err),
    });
  }

  showZ(sessionId: number): void {
    this.sales.zReport(sessionId).subscribe({
      next: (report) => this.z.set(report),
      error: (err) => this.fail(err),
    });
  }

  download(sessionId: number): void {
    this.sales.zPdf(sessionId).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        window.open(url, '_blank');
      },
      error: (err) => this.fail(err),
    });
  }

  private refresh(): void {
    this.sales.currentSession().subscribe({
      next: (session) => this.current.set(session),
      error: () => this.current.set(null),
    });
    const today = new Date().toISOString().slice(0, 10);
    this.sales.report(today, today).subscribe({
      next: (report) => this.sessions.set(report.sessions ?? []),
      error: () => this.sessions.set([]),
    });
  }

  private fail(err: { error?: { message?: string } }): void {
    this.alerts.showError(err?.error?.message || 'Opération de caisse refusée.');
  }
}
