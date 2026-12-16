import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { catchError, of } from 'rxjs';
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

@Component({
  selector: 'app-bi-insights-dashboard',
  standalone: true,
  imports: [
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

  readonly payrollForbidden = signal(false);
  readonly staffForbidden = signal(false);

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

  loadAll(): void {
    this.loading.set(true);
    this.api
      .getClientStatusInsights()
      .pipe(catchError(() => of(null)))
      .subscribe((data) => {
        this.clientsInsights.set(data);
        this.loading.set(false);
      });

    this.api
      .getPackSummary()
      .pipe(catchError(() => of(null)))
      .subscribe((data) => this.packSummary.set(data));

    this.loadStaffAndPayroll();
    this.loadProfitability();
  }

  loadStaffAndPayroll(): void {
    this.staffForbidden.set(false);
    this.payrollForbidden.set(false);

    this.api
      .getContractSchedule(this.horizonDays)
      .pipe(
        catchError((err) => {
          if (err?.status === 403) {
            this.staffForbidden.set(true);
          }
          return of([]);
        }),
      )
      .subscribe((rows) => this.contracts.set(rows));

    this.api
      .getPayrollLedger(this.selectedMonth)
      .pipe(
        catchError((err) => {
          if (err?.status === 403) {
            this.payrollForbidden.set(true);
          }
          return of(null);
        }),
      )
      .subscribe((data) => this.payrollLedger.set(data));

    this.api
      .getPayrollOutstanding()
      .pipe(catchError(() => of(null)))
      .subscribe((data) => this.payrollOutstanding.set(data));
  }

  loadProfitability(): void {
    this.api
      .getAgentProfitability(this.startDate, this.endDate)
      .pipe(
        catchError((err) => {
          if (err?.status === 403) {
            this.payrollForbidden.set(true);
          }
          return of([]);
        }),
      )
      .subscribe((rows) => this.profitability.set(rows));
  }
}
