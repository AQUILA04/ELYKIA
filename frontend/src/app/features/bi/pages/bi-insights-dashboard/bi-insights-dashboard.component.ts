import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { Observable, catchError, of } from 'rxjs';
import { ElyPageHeaderComponent } from '@shared/ui';
import {
  AgentProfitability,
  ClientStatusInsights,
  ContractDeadline,
  PackDashboardSummary,
  PayrollLedgerSummary,
  PayrollOutstandingSummary,
  PilotageInsightsApiService,
} from '../../services/pilotage-insights.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

export type InsightsSection =
  | 'clients'
  | 'packs'
  | 'contracts'
  | 'ledger'
  | 'outstanding'
  | 'profitability';

export type InsightsFailure = 'forbidden' | 'error';

@Component({
  selector: 'app-bi-insights-dashboard',
  standalone: true,
  imports: [StatusFrPipe, 
    CommonModule,
    FormsModule,
    RouterModule,
    MatIconModule,
    MatProgressSpinnerModule,
    ElyPageHeaderComponent,
  ],
  templateUrl: './bi-insights-dashboard.component.html',
  styleUrls: ['./bi-insights-dashboard.component.scss'],
})
export class BiInsightsDashboardComponent implements OnInit {
  private readonly api = inject(PilotageInsightsApiService);

  readonly loading = signal(false);
  readonly activeTab = signal<'clients' | 'packs' | 'payroll' | 'profitability'>('clients');

  readonly clientsInsights = signal<ClientStatusInsights | null>(null);
  readonly packSummary = signal<PackDashboardSummary | null>(null);
  readonly contracts = signal<ContractDeadline[]>([]);
  readonly payrollLedger = signal<PayrollLedgerSummary | null>(null);
  readonly payrollOutstanding = signal<PayrollOutstandingSummary | null>(null);
  readonly profitability = signal<AgentProfitability[]>([]);

  readonly failures = signal<Partial<Record<InsightsSection, InsightsFailure>>>({});

  selectedMonth = new Date().toISOString().slice(0, 7);
  startDate = `${new Date().toISOString().slice(0, 7)}-01`;
  endDate = new Date().toISOString().slice(0, 10);
  horizonDays = 90;

  ngOnInit(): void {
    this.loadAll();
  }

  selectTab(tab: 'clients' | 'packs' | 'payroll' | 'profitability'): void {
    this.activeTab.set(tab);
  }

  failureMessage(failure: InsightsFailure, label: string): string {
    return failure === 'forbidden'
      ? `Accès restreint : votre profil ne permet pas de consulter ${label}.`
      : `Impossible de charger ${label}. Vérifiez votre saisie puis cliquez sur « Actualiser ».`;
  }

  loadAll(): void {
    this.loading.set(true);
    this.load('clients', this.api.getClientStatusInsights(), null, (data) => {
      this.clientsInsights.set(data);
      this.loading.set(false);
    });
    this.load('packs', this.api.getPackSummary(), null, (data) => this.packSummary.set(data));
    this.loadStaffAndPayroll();
    this.loadProfitability();
  }

  loadStaffAndPayroll(): void {
    this.load('contracts', this.api.getContractSchedule(this.horizonDays), [], (rows) =>
      this.contracts.set(rows),
    );
    this.load('ledger', this.api.getPayrollLedger(this.selectedMonth), null, (data) =>
      this.payrollLedger.set(data),
    );
    this.load('outstanding', this.api.getPayrollOutstanding(), null, (data) =>
      this.payrollOutstanding.set(data),
    );
  }

  loadProfitability(): void {
    this.load(
      'profitability',
      this.api.getAgentProfitability(this.startDate, this.endDate),
      [],
      (rows) => this.profitability.set(rows),
    );
  }

  /** Charge une section et retient la nature de l'échec, pour ne pas l'afficher comme « aucune donnée ». */
  private load<T, F>(
    section: InsightsSection,
    source: Observable<T>,
    fallback: F,
    apply: (value: T | F) => void,
  ): void {
    this.setFailure(section, undefined);
    source
      .pipe(
        catchError((err) => {
          this.setFailure(section, err?.status === 403 ? 'forbidden' : 'error');
          return of(fallback);
        }),
      )
      .subscribe(apply);
  }

  private setFailure(section: InsightsSection, failure: InsightsFailure | undefined): void {
    this.failures.update((current) => ({ ...current, [section]: failure }));
  }
}
