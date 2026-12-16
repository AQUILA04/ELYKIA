import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatNativeDateModule } from '@angular/material/core';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatTooltipModule } from '@angular/material/tooltip';
import { CashPeriodRemittanceTabComponent } from '../../components/cash-period-remittance-tab/cash-period-remittance-tab.component';
import { RecoveryManagerReportTabComponent } from '../../components/recovery-manager-report-tab/recovery-manager-report-tab.component';
import { Component, OnInit } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { CashSalesRegisterSummaryDto, DailyReportService } from '../../service/daily-report.service';
import { DailyCommercialReport, creditToDeposit, tontineToDeposit, newBalanceToDeposit, remainingCredit, remainingTontine, remainingNewBalance, totalRemainingToDeposit } from '../../models/daily-commercial-report.model';
import { SurplusReallocation } from '../../models/surplus-reallocation.model';
import { CommercialYearlySummary } from '../../models/commercial-yearly-summary.model';
import { CommercialTontineYearlySummary } from '../../models/commercial-tontine-yearly-summary.model';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { ClientService } from '@features/client/service/client.service';
import { DatePipe } from '@angular/common';
import { MatDialog } from '@angular/material/dialog';
import { CashDepositModalComponent } from '../../components/cash-deposit-modal/cash-deposit-modal.component';
import { RemainingAtClientsDialogComponent } from '../../components/remaining-at-clients-dialog/remaining-at-clients-dialog.component';
import { SurplusReallocationDialogComponent } from '../../components/surplus-reallocation-dialog/surplus-reallocation-dialog.component';
import { DailyOperationLog } from '../../models/daily-operation-log.model';
import { DailyOperationService } from '../../service/daily-operation.service';
import { CashDepositService } from '../../service/cash-deposit.service';
import { UserService } from "@features/user/service/user.service";
import { UserProfile } from "@shared/models/user-profile.enum";
import { AlertService } from '@shared/service/alert.service';
import { AuthService } from '@features/auth/service/auth.service';
import { KpiFinancierPermissions } from '@shared/constants/kpi-financier-permission.constant';
import { DebtService } from '@features/debt/services/debt.service';
import { ExpenseService } from '@features/expense/services/expense.service';
import { Expense } from '@features/expense/models/expense.model';
import {
    cashDeskBalance,
    CashDueBreakdown,
    cashDueBreakdown,
    CashEncaisseBreakdown,
    cashEncaisseBreakdown,
    CatchupCashAdjustment,
    EMPTY_CATCHUP_CASH_ADJUSTMENT,
    sumExpenseAmounts
} from '../../models/cash-synthesis';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';

@Component({
    selector: 'app-daily-report',
    templateUrl: './daily-report.component.html',
    styleUrls: ['./daily-report.component.scss'],
    providers: [DatePipe],
    standalone: true,
    imports: [CommonModule, FormsModule, ReactiveFormsModule, RouterModule, NgxPermissionsModule, MatButtonModule, MatCardModule, MatDatepickerModule, MatNativeDateModule, MatExpansionModule, MatFormFieldModule, MatIconModule, MatInputModule, MatPaginatorModule, MatProgressSpinnerModule, MatTooltipModule, CashPeriodRemittanceTabComponent, RecoveryManagerReportTabComponent],
})
export class DailyReportComponent implements OnInit {
    reports: DailyCommercialReport[] = [];
    filteredReports: DailyCommercialReport[] = []; // For display if we needed client-side filtering, but backend does it.

    // Filters
    range = new FormGroup({
        start: new FormControl<Date | null>(new Date()),
        end: new FormControl<Date | null>(new Date())
    });

    selectedFilter: 'today' | 'week' | 'month' | 'custom' = 'today';

    // Commercial Selector
    agents: any[] = [];
    selectedAgent: string | null = null;

    // UI State
    isLoading = false;
    isPromoter = false;
    isRecoveryManager = false;
    isManager = false;
    isSecretary = false;
    isAdmin = false;
    isCashier = false;
    canViewFinancialKpis = false;
    showMargins = false; // Toggle for margin visibility
    isDownloading = false;
    activeTab: 'overview' | 'journal' | 'recovery' | 'deposits' | 'remittance' | 'cashRegister' = 'overview';
    cashRegisterSummary: CashSalesRegisterSummaryDto | null = null;
    cashRegisterOpeningFloat = 0;
    cashRegisterCountedClosing: number | null = null;
    cashRegisterClosingNotes = '';
    cashRegisterBusy = false;

    // Operations Log
    operations: DailyOperationLog[] = [];
    operationsTotal = 0;
    operationsPage = 0;
    operationsPageSize = 20;
    selectedOperationType: string | null = null;
    readonly operationTypes: { value: string; label: string }[] = [
        { value: 'CREDIT_COLLECTION', label: 'CREDIT_COLLECTION' },
        { value: 'CREDIT_COLLECTION_CANCEL', label: 'CREDIT_COLLECTION_CANCEL' },
        { value: 'TONTINE_COLLECTION', label: 'TONTINE_COLLECTION' },
        { value: 'TONTINE_COLLECTION_CANCEL', label: 'TONTINE_COLLECTION_CANCEL' },
        { value: 'ORDER', label: 'ORDER' },
        { value: 'NEW_ACCOUNT', label: 'NEW_ACCOUNT' },
        { value: 'ADHESION_PERSONAL', label: 'Adhésion personnelle' },
        { value: 'ADHESION_BUSINESS', label: 'Adhésion business' },
        { value: 'ADHESION_EVENT', label: 'Adhésion événement' },
        { value: 'ADHESION_TOP_UP', label: 'Recharge d\'adhésion' },
        { value: 'CASH_DEPOSIT', label: 'CASH_DEPOSIT' },
        { value: 'CASH_DEPOSIT_CANCEL', label: 'CASH_DEPOSIT_CANCEL' },
        { value: 'SURPLUS_REALLOCATION', label: 'Équilibrage surplus' },
        { value: 'STOCK_RETURN', label: 'STOCK_RETURN' },
        { value: 'STOCK_REQUEST', label: 'STOCK_REQUEST' },
        { value: 'STOCK_TONTINE_REQUEST', label: 'STOCK_TONTINE_REQUEST' },
        { value: 'STOCK_TONTINE_RETURN', label: 'STOCK_TONTINE_RETURN' },
        { value: 'TONTINE_DELIVERY', label: 'TONTINE_DELIVERY' },
        { value: 'CREDIT_SALES', label: 'CREDIT_SALES' },
        { value: 'NEW_CLIENT', label: 'NEW_CLIENT' },
        { value: 'TONTINE_MEMBER_ENROLLMENT', label: 'TONTINE_MEMBER_ENROLLMENT' },
    ];

    today = new Date(); // Added for datepicker max date

    // Deposits History
    deposits: any[] = [];
    depositsTotal = 0;
    depositsPage = 0;
    depositsPageSize = 20;

    aggregatedReportData: any = null;
    periodExpenses: Expense[] = [];
    allPeriodReports: DailyCommercialReport[] = [];
    catchupCashAdjustment: CatchupCashAdjustment = { ...EMPTY_CATCHUP_CASH_ADJUSTMENT, byCommercial: [] };
    cashSynthesisLoading = false;
    private cashSynthesisRequest = 0;
    surplusReallocations: SurplusReallocation[] = [];
    yearlySummary: CommercialYearlySummary | null = null;
    yearlySummaryLoading = false;
    yearlyTontineSummary: CommercialTontineYearlySummary | null = null;
    yearlyTontineSummaryLoading = false;
    summaryYear = new Date().getFullYear();

    constructor(
        private dailyReportService: DailyReportService,
        private tokenStorage: TokenStorageService,
        private clientService: ClientService,
        private datePipe: DatePipe,
        private dialog: MatDialog,
        private dailyOperationService: DailyOperationService,
        private cashDepositService: CashDepositService,
        private userService: UserService,
        private alertService: AlertService,
        private authService: AuthService,
        private route: ActivatedRoute,
        private router: Router,
        private debtService: DebtService,
        private expenseService: ExpenseService
    ) { }

    ngOnInit(): void {
        // Check if profil is object with name or just string, handling both just in case
        this.isPromoter = this.userService.hasProfile(UserProfile.PROMOTER);
        this.isManager = this.userService.hasProfile(UserProfile.GESTIONNAIRE);
        this.isSecretary = this.userService.hasProfile(UserProfile.SECRETARY);
        this.isAdmin = this.userService.hasProfile(UserProfile.ADMIN)
            || this.userService.hasProfile(UserProfile.SUPER_ADMIN);
        this.isRecoveryManager = this.userService.hasProfile(UserProfile.RECOVERY_MANAGER);
        this.isCashier = this.userService.hasProfile(UserProfile.CASHIER);

        const roles = this.tokenStorage.getUser()?.roles;
        this.canViewFinancialKpis = Array.isArray(roles)
            && roles.includes(KpiFinancierPermissions.RapportJournalier);

        if (this.isRecoveryManager || !this.canViewFinancialKpis) {
            if (this.isRecoveryManager || this.isManager) {
                this.activeTab = 'recovery';
            }
        }

        if (!this.isPromoter) {
            this.loadAgents();
        }

        const qp = this.route.snapshot.queryParamMap;
        // Lien « Recouvrement terrain » du nouveau cockpit.
        if (qp.get('tab') === 'recovery' && (this.isRecoveryManager || this.isManager)) {
            this.activeTab = 'recovery';
        }
        // Lien « Ancienne présentation » de la remise au gestionnaire.
        if (qp.get('tab') === 'remittance' && this.canViewFinancialKpis && (this.isManager || this.isSecretary)) {
            this.activeTab = 'remittance';
        }
        const collector = qp.get('collector');
        const startDate = qp.get('startDate');
        const endDate = qp.get('endDate');
        if (collector || startDate || endDate) {
            this.applyDeepLink(collector, startDate, endDate);
        } else {
            this.setFilter('today');
        }
        this.loadYearlySummary();
    }

    private applyDeepLink(collector: string | null, startDate: string | null, endDate: string | null): void {
        this.selectedFilter = 'custom';
        if (collector) {
            this.selectedAgent = collector;
        }
        const start = startDate ? this.parseIsoDate(startDate) : new Date();
        const end = endDate ? this.parseIsoDate(endDate) : start;
        this.range.patchValue({ start, end });
        this.loadReports();
        void this.router.navigate([], {
            relativeTo: this.route,
            queryParams: {},
            replaceUrl: true
        });
    }

    private parseIsoDate(value: string): Date {
        const [y, m, d] = value.split('-').map(Number);
        if (!y || !m || !d) {
            return new Date();
        }
        return new Date(y, m - 1, d);
    }

    loadAgents(): void {
        this.clientService.getAgents().subscribe({
            next: (data) => {
                this.agents = data;
            },
            error: (err) => console.error('Error loading agents', err)
        });
    }

    onAgentChange(agent: string | { username: string } | null) {
        if (agent == null) {
            this.selectedAgent = null;
        } else if (typeof agent === 'string') {
            this.selectedAgent = agent;
        } else {
            this.selectedAgent = agent.username ?? null;
        }
        this.loadReports();
        this.loadYearlySummary();
    }

    searchAgent = (term: string, item: any) => {
        return item.username.toLowerCase().includes(term.toLowerCase());
    }
    setFilter(filter: 'today' | 'week' | 'month' | 'custom') {
        this.selectedFilter = filter;
        const today = new Date();
        let start = new Date();
        let end = new Date();

        switch (filter) {
            case 'today':
                // Start and End are today
                break;
            case 'week':
                const day = today.getDay();
                const diff = today.getDate() - day + (day === 0 ? -6 : 1); // adjust when day is sunday
                start = new Date(today.setDate(diff));
                end = new Date(); // To current moment or end of week? Usually "This week so far"
                break;
            case 'month':
                start = new Date(today.getFullYear(), today.getMonth(), 1);
                end = new Date();
                break;
            case 'custom':
                // Don't fetch yet, wait for user to apply
                return;
        }

        this.range.setValue({ start, end });
        this.loadReports();
    }

    applyCustomFilter() {
        if (this.range.value.start && this.range.value.end) {
            if (this.range.value.start > this.range.value.end) {
                // Invalid range
                return;
            }
            this.loadReports();
        }
    }

    loadReports() {
        void this.authService.hasPermission(KpiFinancierPermissions.RapportJournalier).then((allowed) => {
            if (!allowed) {
                this.isLoading = false;
                return;
            }
            this.fetchReports();
        });
    }

    loadCashRegisterSummary(startStr?: string, endStr?: string): void {
        const s = startStr ?? (this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd') || '');
        const e = endStr ?? (this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd') || '');
        if (!s || !e) return;
        this.dailyReportService.getCashRegisterSummary(s, e).pipe(catchError(() => of(null))).subscribe(summary => {
            this.cashRegisterSummary = summary;
        });
    }

    openCashRegister(): void {
        if (this.cashRegisterBusy) return;
        this.cashRegisterBusy = true;
        this.dailyReportService.openCashRegisterSession(Number(this.cashRegisterOpeningFloat || 0)).subscribe({
            next: () => {
                this.cashRegisterBusy = false;
                this.alertService.toastSuccess('Session de caisse ventes comptant ouverte', 'Caisse');
                this.loadCashRegisterSummary();
            },
            error: () => { this.cashRegisterBusy = false; this.alertService.toastError('Impossible d\'ouvrir la caisse', 'Caisse'); }
        });
    }

    closeCashRegister(): void {
        if (this.cashRegisterBusy) return;
        this.cashRegisterBusy = true;
        const counted = this.cashRegisterCountedClosing != null ? Number(this.cashRegisterCountedClosing) : undefined;
        this.dailyReportService.closeCashRegisterSession(counted, this.cashRegisterClosingNotes || undefined).subscribe({
            next: () => {
                this.cashRegisterBusy = false;
                this.alertService.toastSuccess('Session de caisse ventes comptant clôturée', 'Caisse');
                this.loadCashRegisterSummary();
            },
            error: () => { this.cashRegisterBusy = false; this.alertService.toastError('Impossible de clôturer la caisse', 'Caisse'); }
        });
    }

    private fetchReports() {
        this.isLoading = true;
        const startStr = this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd') || '';
        const endStr = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd') || '';
        const collector = this.selectedAgent || undefined;
        this.loadCashSynthesis(startStr, endStr);
        this.loadCashRegisterSummary(startStr, endStr);

        this.dailyReportService.getReports(startStr, endStr, collector).subscribe({
            next: (data) => {
                this.reports = this.selectedAgent
                    ? data.filter(r => r.commercialUsername === this.selectedAgent)
                    : data;
                this.calculateAggregatedReport();
                this.isLoading = false;
                this.loadSurplusReallocations();
                this.loadOperations();
            },
            error: (err) => {
                console.error(err);
                this.isLoading = false;
            }
        });
    }

    private loadSurplusReallocations(): void {
        const commercial = this.activeCommercialUsername;
        const start = this.periodStart;
        const end = this.periodEnd;
        if (!commercial || !start || !end) {
            this.surplusReallocations = [];
            return;
        }
        this.cashDepositService.getSurplusReallocations(commercial, start, end).subscribe({
            next: (rows) => {
                this.surplusReallocations = rows || [];
            },
            error: (err) => {
                console.error('Error loading surplus reallocations', err);
                this.surplusReallocations = [];
            }
        });
    }

    loadYearlySummary(): void {
        void this.authService.hasPermission(KpiFinancierPermissions.RapportJournalier).then((allowed) => {
            if (!allowed) {
                this.yearlySummary = null;
                this.yearlyTontineSummary = null;
                return;
            }
            this.fetchYearlySummary();
        });
    }

    private fetchYearlySummary(): void {
        const collector = this.isPromoter
            ? this.tokenStorage.getUser().username
            : this.selectedAgent;

        if (!collector) {
            this.yearlySummary = null;
            this.yearlyTontineSummary = null;
            return;
        }

        this.loadYearlyTontineSummary(collector);
        this.yearlySummaryLoading = true;
        this.dailyReportService.getYearlySummary(this.summaryYear, collector).subscribe({
            next: (data) => {
                this.yearlySummary = data ?? this.buildEmptyYearlySummary(collector);
                this.yearlySummaryLoading = false;
            },
            error: (err) => {
                console.error('Error loading yearly summary', err);
                this.yearlySummary = this.buildEmptyYearlySummary(collector);
                this.yearlySummaryLoading = false;
            }
        });
    }

    private loadYearlyTontineSummary(collector: string): void {
        this.yearlyTontineSummaryLoading = true;
        this.dailyReportService.getYearlyTontineSummary(this.summaryYear, collector).subscribe({
            next: (data) => {
                this.yearlyTontineSummary = data ?? this.buildEmptyYearlyTontineSummary(collector);
                this.yearlyTontineSummaryLoading = false;
            },
            error: (err) => {
                console.error('Error loading yearly tontine summary', err);
                this.yearlyTontineSummary = this.buildEmptyYearlyTontineSummary(collector);
                this.yearlyTontineSummaryLoading = false;
            }
        });
    }

    get yearlySummaryView(): CommercialYearlySummary {
        const collector = this.activeCommercialUsername ?? '';
        return this.yearlySummary ?? this.buildEmptyYearlySummary(collector);
    }

    private buildEmptyYearlySummary(collector: string): CommercialYearlySummary {
        return {
            year: this.summaryYear,
            commercialUsername: collector,
            totalCreditSalesAmount: 0,
            totalCreditSalesCount: 0,
            totalCreditDepositedAmount: 0,
            totalCreditPaidOnCreditsAmount: 0,
            openingStockAmount: 0,
            creditsReceivedAmount: 0,
            creditsCededAmount: 0,
            entrustedPortfolioAmount: 0,
            remainingAtCommercialAmount: 0,
            remainingAtClientAmount: 0,
            merchandiseDebtGlobalAmount: 0,
            merchandiseDebtSettledAmount: 0,
            controlledNotebookAmount: 0,
            pendingNotebookAboveSystemAmount: 0
        };
    }

    get yearlyTontineSummaryView(): CommercialTontineYearlySummary {
        const collector = this.activeCommercialUsername ?? '';
        return this.yearlyTontineSummary ?? this.buildEmptyYearlyTontineSummary(collector);
    }

    private buildEmptyYearlyTontineSummary(collector: string): CommercialTontineYearlySummary {
        return {
            year: this.summaryYear,
            commercialUsername: collector,
            totalTontineCollectionsAmount: 0,
            totalTontineCollectionsCount: 0,
            totalTontineDepositedAmount: 0,
            remainingAtCommercialAmount: 0,
            controlledNotebookAmount: 0,
            pendingNotebookAboveSystemAmount: 0
        };
    }

    get activeCommercialUsername(): string | null {
        if (this.isPromoter) {
            return this.tokenStorage.getUser()?.username ?? null;
        }
        return this.selectedAgent;
    }

    private loadCashSynthesis(startStr: string, endStr: string): void {
        const requestId = ++this.cashSynthesisRequest;
        if (this.isPromoter || !startStr || !endStr) {
            this.periodExpenses = [];
            this.allPeriodReports = [];
            this.catchupCashAdjustment = { ...EMPTY_CATCHUP_CASH_ADJUSTMENT, byCommercial: [] };
            this.cashSynthesisLoading = false;
            return;
        }

        this.cashSynthesisLoading = true;
        const expenses$ = this.expenseService.getExpensesByPeriod(startStr, endStr).pipe(
            catchError((err) => {
                console.error('Error loading period expenses', err);
                return of([] as Expense[]);
            })
        );
        const reports$ = this.selectedAgent
            ? this.dailyReportService.getReports(startStr, endStr).pipe(
                catchError((err) => {
                    console.error('Error loading cash synthesis reports', err);
                    return of([] as DailyCommercialReport[]);
                })
            )
            : of([] as DailyCommercialReport[]);
        const catchupAdjustment$ = this.cashDepositService.getCatchupCashAdjustment(startStr, endStr).pipe(
            catchError((err) => {
                console.error('Error loading catchup cash adjustment', err);
                return of({ ...EMPTY_CATCHUP_CASH_ADJUSTMENT, byCommercial: [] } as CatchupCashAdjustment);
            })
        );

        forkJoin({ expenses: expenses$, reports: reports$, catchupAdjustment: catchupAdjustment$ }).subscribe({
            next: ({ expenses, reports, catchupAdjustment }) => {
                if (requestId !== this.cashSynthesisRequest) {
                    return;
                }
                this.periodExpenses = expenses || [];
                this.allPeriodReports = reports || [];
                this.catchupCashAdjustment = catchupAdjustment
                    || { ...EMPTY_CATCHUP_CASH_ADJUSTMENT, byCommercial: [] };
                this.cashSynthesisLoading = false;
            },
            error: () => {
                if (requestId !== this.cashSynthesisRequest) {
                    return;
                }
                this.periodExpenses = [];
                this.allPeriodReports = [];
                this.catchupCashAdjustment = { ...EMPTY_CATCHUP_CASH_ADJUSTMENT, byCommercial: [] };
                this.cashSynthesisLoading = false;
            }
        });
    }

    get totalExpensesWithApprovisionnement(): number {
        return sumExpenseAmounts(this.periodExpenses);
    }

    get totalExpensesWithoutApprovisionnement(): number {
        return sumExpenseAmounts(this.periodExpenses, { excludeSupply: true });
    }

    /** Total encaissé (toutes caisses) ventilé : opérations de la période / rattrapages. */
    get cashSynthesisBreakdown(): CashEncaisseBreakdown {
        const source = this.selectedAgent ? this.allPeriodReports : this.reports;
        const reportTotal = source.reduce((sum, report) => sum + (report.totalAmountDeposited || 0), 0);
        return cashEncaisseBreakdown(
            reportTotal,
            this.catchupCashAdjustment.catchupReceivedAmount,
            this.catchupCashAdjustment.deferredAmount);
    }

    get periodTotalDepositedAll(): number {
        return this.cashSynthesisBreakdown.total;
    }

    /** Total encaissé d'un commercial sur la période, avec le détail des rattrapages. */
    getCashBreakdown(report: DailyCommercialReport): CashEncaisseBreakdown {
        return this.cashBreakdownFor(report.commercialUsername, report.totalAmountDeposited || 0);
    }

    /** Dû à la caisse d'un commercial : A Verser de la période + rattrapages saisis hors période. */
    getCashDueBreakdown(report: DailyCommercialReport): CashDueBreakdown {
        const line = this.catchupCashAdjustment.byCommercial
            .find(item => item.commercialUsername === report.commercialUsername);
        return cashDueBreakdown(report.totalAmountToDeposit || 0, line?.catchupEnteredAmount || 0);
    }

    /**
     * Part du commercial sélectionné dans le total de la synthèse caisse.
     * Null si aucun commercial n'est sélectionné. Un commercial qui n'a que des rattrapages
     * sur la période n'a pas de rapport : ses opérations valent alors zéro.
     */
    get selectedAgentCashBreakdown(): CashEncaisseBreakdown | null {
        if (!this.selectedAgent) {
            return null;
        }
        const own = this.allPeriodReports
            .filter(report => report.commercialUsername === this.selectedAgent)
            .reduce((sum, report) => sum + (report.totalAmountDeposited || 0), 0);
        return this.cashBreakdownFor(this.selectedAgent, own);
    }

    private cashBreakdownFor(commercialUsername: string, reportTotal: number): CashEncaisseBreakdown {
        const line = this.catchupCashAdjustment.byCommercial
            .find(item => item.commercialUsername === commercialUsername);
        return cashEncaisseBreakdown(
            reportTotal,
            line?.catchupReceivedAmount || 0,
            line?.deferredAmount || 0);
    }

    get cashBalance(): number {
        return cashDeskBalance(this.periodTotalDepositedAll, this.totalExpensesWithoutApprovisionnement);
    }

    calculateAggregatedReport() {
        const uniqueCommercials = new Set(this.reports.map(r => r.commercialUsername)).size;

        if (uniqueCommercials <= 1) {
            this.aggregatedReportData = null;
            return;
        }
        this.aggregatedReportData = {
            creditSalesAmount: this.reports.reduce((sum, r) => sum + (r.creditSalesAmount || 0), 0),
            collectionsAmount: this.reports.reduce((sum, r) => sum + (r.collectionsAmount || 0), 0),
            totalStockRequestAmount: this.reports.reduce((sum, r) => sum + (r.totalStockRequestAmount || 0), 0),
            creditSalesCount: this.reports.reduce((sum, r) => sum + (r.creditSalesCount || 0), 0),
            newClientsCount: this.reports.reduce((sum, r) => sum + (r.newClientsCount || 0), 0),
            newAccountsBalance: this.reports.reduce((sum, r) => sum + (r.newAccountsBalance || 0), 0),
            collectionsCount: this.reports.reduce((sum, r) => sum + (r.collectionsCount || 0), 0),
            ordersCount: this.reports.reduce((sum, r) => sum + (r.ordersCount || 0), 0),
            ordersAmount: this.reports.reduce((sum, r) => sum + (r.ordersAmount || 0), 0),
            tontineMembersCount: this.reports.reduce((sum, r) => sum + (r.tontineMembersCount || 0), 0),
            tontineCollectionsCount: this.reports.reduce((sum, r) => sum + (r.tontineCollectionsCount || 0), 0),
            tontineCollectionsAmount: this.reports.reduce((sum, r) => sum + (r.tontineCollectionsAmount || 0), 0),
            tontineCatchupCount: this.reports.reduce((sum, r) => sum + (r.tontineCatchupCount || 0), 0),
            tontineCatchupAmount: this.reports.reduce((sum, r) => sum + (r.tontineCatchupAmount || 0), 0),
            tontineDeliveriesCount: this.reports.reduce((sum, r) => sum + (r.tontineDeliveriesCount || 0), 0),
            tontineDeliveriesAmount: this.reports.reduce((sum, r) => sum + (r.tontineDeliveriesAmount || 0), 0),
            totalAmountToDeposit: this.reports.reduce((sum, r) => sum + (r.totalAmountToDeposit || 0), 0),
            totalAmountDeposited: this.reports.reduce((sum, r) => sum + (r.totalAmountDeposited || 0), 0),
            totalSurplusAmountDeposited: this.reports.reduce((sum, r) => sum + (r.totalSurplusAmountDeposited || 0), 0),
            creditSalesMargin: this.reports.reduce((sum, r) => sum + (r.creditSalesMargin || 0), 0),
            stockRequestMargin: this.reports.reduce((sum, r) => sum + (r.stockRequestMargin || 0), 0),
            totalAdvancesAmount: this.reports.reduce((sum, r) => sum + (r.totalAdvancesAmount || 0), 0),
            totalReliquatGeneratedAmount: this.reports.reduce((sum, r) => sum + (r.totalReliquatGeneratedAmount || 0), 0),
            totalReliquatUsedAmount: this.reports.reduce((sum, r) => sum + (r.totalReliquatUsedAmount || 0), 0),
        };
    }

    loadOperations() {
        const start = this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd') || '';
        const end = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd') || '';
        const collector = this.selectedAgent || (this.isPromoter ? this.tokenStorage.getUser().username : undefined);

        this.dailyOperationService.getOperations(
            start,
            end,
            collector,
            this.operationsPage,
            this.operationsPageSize,
            this.selectedOperationType
        ).subscribe({
            next: (res) => {
                this.operations = res.content;
                this.operationsTotal = res.page.totalElements;
            },
            error: (err) => console.error('Error loading operations', err)
        });
        this.loadDeposits(start, end, collector);
    }

    onOperationTypeFilterChange(): void {
        this.operationsPage = 0;
        this.loadOperations();
    }

    loadDeposits(start: string, end: string, collector?: string) {
        this.cashDepositService.getDeposits(start, end, collector, this.depositsPage, this.depositsPageSize).subscribe({
            next: (res) => {
                this.deposits = res.content;
                this.depositsTotal = res.page.totalElements;
            },
            error: (err) => console.error('Error loading deposits', err)
        });
    }

    onPageChange(event: any) {
        this.operationsPage = event.pageIndex;
        this.operationsPageSize = event.pageSize;
        this.loadOperations();
    }

    onDepositsPageChange(event: any) {
        this.depositsPage = event.pageIndex;
        this.depositsPageSize = event.pageSize;
        // Reload checks current selection
        this.loadOperations();
    }

    resetFilters() {
        this.selectedAgent = null;
        this.selectedOperationType = null;
        this.operationsPage = 0;
        this.setFilter('today');
        this.loadYearlySummary();
    }

    toggleMargins() {
        this.showMargins = !this.showMargins;
    }

    // --- Cash Management ---

    get totalAmountToDeposit(): number {
        return this.reports.reduce((sum, r) => sum + (r.totalAmountToDeposit || 0), 0);
    }

    get totalAmountDeposited(): number {
        return this.reports.reduce((sum, r) => sum + (r.totalAmountDeposited || 0), 0);
    }

    get remainingAmount(): number {
        return this.totalAmountToDeposit - this.totalAmountDeposited;
    }

    get periodStart(): string {
        return this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd') || '';
    }

    get periodEnd(): string {
        return this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd') || '';
    }

    get isSingleDay(): boolean {
        if (this.selectedFilter === 'today') {
            return true;
        }
        if (this.selectedFilter === 'custom' && this.range.value.start && this.range.value.end) {
            const start = this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd');
            const end = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd');
            return start === end;
        }
        return false;
    }

    openRemainingAtClientsModal(): void {
        const commercialUsername = this.activeCommercialUsername;
        if (!commercialUsername) {
            return;
        }
        this.dialog.open(RemainingAtClientsDialogComponent, {
            width: '960px',
            maxWidth: '96vw',
            panelClass: 'remaining-at-clients-dialog-panel',
            data: {
                year: this.summaryYear,
                commercialUsername,
                remainingAtCommercialAmount: this.yearlySummaryView.remainingAtCommercialAmount,
                remainingAtClientAmount: this.yearlySummaryView.remainingAtClientAmount,
                entrustedPortfolioAmount: this.yearlySummaryView.entrustedPortfolioAmount
            }
        });
    }

    canCreateCashDebtForReport(report: DailyCommercialReport): boolean {
        if (!report?.commercialUsername || !this.isSingleDay) {
            return false;
        }
        const day = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd');
        if (!day) {
            return false;
        }
        const today = this.datePipe.transform(new Date(), 'yyyy-MM-dd');
        if (!today || day >= today) {
            return false;
        }
        const gap = Math.abs((report.totalAmountToDeposit || 0) - (report.totalAmountDeposited || 0));
        return gap >= 1;
    }

    createCashDebtForReport(report: DailyCommercialReport): void {
        const day = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd');
        if (!day || !report?.commercialUsername) {
            return;
        }
        this.alertService.showConfirmation(
            'Confirmation',
            `Constituer l'écart de caisse de ${report.commercialUsername} pour le ${day} ?`,
            'Oui',
            'Annuler'
        ).then((confirmed) => {
            if (!confirmed) {
                return;
            }
            this.isLoading = true;
            this.debtService.createCash({
                commercialUsername: report.commercialUsername,
                periodGrain: 'DAY',
                day
            }).subscribe({
                next: (debt) => {
                    this.isLoading = false;
                    this.alertService.showSuccess(`Dette ${debt.reference} créée (${debt.debtType}).`);
                    this.router.navigate(['/debts', debt.id]);
                },
                error: (err) => {
                    this.isLoading = false;
                    this.alertService.showError(err?.error?.message || 'Création de dette caisse impossible.');
                }
            });
        });
    }

    openDepositModal(report?: DailyCommercialReport) {
        const commercialToUse = report?.commercialUsername || this.selectedAgent;

        if (!commercialToUse) {
            return;
        }

        const targetReport = report || this.reports.find(r => r.commercialUsername === commercialToUse);
        if (!targetReport) {
            return;
        }

        const remaining = totalRemainingToDeposit(targetReport);

        let depositDate: string | null = null;
        if (this.isSingleDay) {
            depositDate = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd');
        }

        const dialogRef = this.dialog.open(CashDepositModalComponent, {
            width: '920px',
            maxWidth: '96vw',
            panelClass: 'cash-deposit-dialog-panel',
            data: {
                commercialUsername: commercialToUse,
                remainingAmount: remaining,
                remainingCredit: remainingCredit(targetReport),
                remainingTontine: remainingTontine(targetReport),
                remainingNewBalance: remainingNewBalance(targetReport),
                date: depositDate
            },
            disableClose: true
        });

        dialogRef.afterClosed().subscribe(result => {
            if (result) {
                this.loadReports();
                this.loadYearlySummary();
                const start = this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd') || '';
                const end = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd') || '';
                const collector = this.selectedAgent || (this.isPromoter ? this.tokenStorage.getUser().username : undefined);
                this.loadDeposits(start, end, collector);
            }
        });
    }

    getCreditToDeposit(report: DailyCommercialReport): number {
        return creditToDeposit(report);
    }

    getTontineToDeposit(report: DailyCommercialReport): number {
        return tontineToDeposit(report);
    }

    getNewBalanceToDeposit(report: DailyCommercialReport): number {
        return newBalanceToDeposit(report);
    }

    getRemainingCredit(report: DailyCommercialReport): number {
        return remainingCredit(report);
    }

    getRemainingTontine(report: DailyCommercialReport): number {
        return remainingTontine(report);
    }

    getRemainingNewBalance(report: DailyCommercialReport): number {
        return remainingNewBalance(report);
    }

    getTotalRemaining(report: DailyCommercialReport): number {
        return totalRemainingToDeposit(report);
    }

    getSurplusDeposited(report: DailyCommercialReport): number {
        return report.totalSurplusAmountDeposited || 0;
    }

    canReallocateSurplus(report: DailyCommercialReport): boolean {
        if (!(this.isManager || this.isSecretary || this.isAdmin) || !report) {
            return false;
        }
        const pastGap = report.historicalRemaining || 0;
        return this.getSurplusDeposited(report) > 0
            && (this.getTotalRemaining(report) > 0 || pastGap > 0);
    }

    confirmReallocateSurplus(report: DailyCommercialReport): void {
        if (!this.canReallocateSurplus(report)) {
            return;
        }
        const start = this.periodStart;
        const end = this.periodEnd;
        if (!report?.commercialUsername || !start || !end) {
            return;
        }
        const dialogRef = this.dialog.open(SurplusReallocationDialogComponent, {
            width: '980px',
            maxWidth: '96vw',
            panelClass: 'surplus-reallocation-dialog-panel',
            data: {
                commercialUsername: report.commercialUsername,
                startDate: start,
                endDate: end
            }
        });
        dialogRef.afterClosed().subscribe((result) => {
            if (!result) {
                return;
            }
            const amount = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 })
                .format(result.totalReallocated || 0);
            this.alertService.showSuccess(`Surplus équilibré : ${amount} FCFA réaffectés.`);
            this.loadReports();
            this.loadYearlySummary();
        });
    }

    private formatIsoDate(value: string): string {
        const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value || '');
        return match ? `${match[3]}/${match[2]}/${match[1]}` : value;
    }

    formatReallocationSummary(item: SurplusReallocation): string {
        const when = item.performedAt
            ? new Date(item.performedAt).toLocaleString('fr-FR', {
                day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit'
            })
            : '';
        const amount = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 })
            .format(item.totalReallocated || 0);
        const parts = [
            item.creditAllocated > 0 ? `crédit ${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(item.creditAllocated)}` : null,
            item.tontineAllocated > 0 ? `tontine ${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(item.tontineAllocated)}` : null,
            item.newBalanceAllocated > 0 ? `solde ${new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 }).format(item.newBalanceAllocated)}` : null
        ].filter(Boolean).join(', ');
        const dates = (item.lines || [])
            .map(line => line.targetDate)
            .filter((date): date is string => !!date)
            .filter((date, index, all) => all.indexOf(date) === index)
            .map(date => this.formatIsoDate(date));
        const covered = dates.length > 0 ? ` — jours couverts : ${dates.join(', ')}` : '';
        return `Équilibré le ${when} par ${item.performedBy} — ${amount} FCFA réaffectés (${parts || '—'})${covered}`;
    }

    getDepositStatus(report: DailyCommercialReport): 'status-red' | 'status-green' | 'status-orange' {
        const toDeposit = (report.totalAmountToDeposit || 0);
        const deposited = (report.totalAmountDeposited || 0);
        const remaining = this.getTotalRemaining(report);

        if (remaining > 0) {
            return 'status-red';
        } else if (toDeposit === deposited) {
            return 'status-green';
        } else {
            return 'status-orange';
        }
    }

    get visibleDeposits(): any[] {
        const start = this.periodStart;
        const end = this.periodEnd;
        return this.deposits.filter(dep => {
            if (!dep.parentDepositId || !dep.captureDate || !start || !end) {
                return true;
            }
            return dep.captureDate < start || dep.captureDate > end;
        });
    }

    depositTotal(dep: any): number {
        return dep.physicalAmount != null ? dep.physicalAmount : (dep.amount || 0);
    }

    depositTontine(dep: any): number {
        const extra = (dep.catchupAllocations || [])
            .reduce((sum: number, slice: any) => sum + (slice.amount || 0), 0);
        return (dep.tontineAmount || 0) + extra;
    }

    showCaptureHint(dep: any): boolean {
        return !!dep.captureDate && dep.captureDate !== dep.date && !dep.catchupAllocations?.length;
    }

    canCancelDeposit(dep: any): boolean {
        if (!(this.isManager || this.isAdmin) || this.depositTotal(dep) <= 0) return false;

        // Ensure not already cancelled
        const origRef = dep.reference || dep.id;
        const isAlreadyCancelled = this.deposits.some((d: any) =>
            d.reference === `CANCEL-${origRef}` && this.depositTotal(d) <= 0);
        if (isAlreadyCancelled) return false;

        if (this.isAdmin) {
            return true;
        }

        const depDate = new Date(dep.captureDate || dep.date);
        const today = new Date();
        depDate.setHours(0, 0, 0, 0);
        today.setHours(0, 0, 0, 0);

        const diffTime = today.getTime() - depDate.getTime();
        const diffDays = Math.floor(diffTime / (1000 * 60 * 60 * 24));

        return diffDays <= 3;
    }

    confirmCancelDeposit(dep: any) {
        this.alertService.showConfirmation(
            'Annulation',
            'Êtes-vous sûr de vouloir annuler ce versement ?',
            'Oui, annuler'
        ).then((confirmed) => {
            if (confirmed) {
                this.cashDepositService.cancelDeposit(dep.id).subscribe({
                    next: () => {
                        this.alertService.showSuccess('Versement annulé avec succès.');
                        this.loadReports();
                        this.loadYearlySummary();
                    },
                    error: (err) => {
                        console.error('Erreur lors de l\'annulation', err);
                        this.alertService.showError(err.error?.message || 'Erreur lors de l\'annulation du versement');
                    }
                });
            }
        });
    }

    onExportJournal() {
        const start = this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd') || '';
        const end = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd') || '';
        const collector = this.selectedAgent || (this.isPromoter ? this.tokenStorage.getUser().username : undefined);

        this.dailyOperationService.exportPdf(start, end, collector, this.selectedOperationType).subscribe({
            next: (data: Blob) => {
                const blob = new Blob([data], { type: 'application/pdf' });
                const url = window.URL.createObjectURL(blob);
                const link = document.createElement('a');
                link.href = url;
                link.download = `journal_operations_${start}_${end}.pdf`;
                link.click();
                window.URL.revokeObjectURL(url);
            },
            error: (err) => console.error('Error downloading PDF', err)
        });
    }

    onDownloadReportPdf(report: DailyCommercialReport) {
        if (this.isDownloading) return;
        this.isDownloading = true;
        const start = this.datePipe.transform(this.range.value.start, 'yyyy-MM-dd') || '';
        const end = this.datePipe.transform(this.range.value.end, 'yyyy-MM-dd') || '';
        const commercialUsername = report.commercialUsername;

        this.dailyReportService.exportPdf(start, end, commercialUsername).subscribe({
            next: (data: Blob) => {
                const blob = new Blob([data], { type: 'application/pdf' });
                const url = window.URL.createObjectURL(blob);
                const link = document.createElement('a');
                link.href = url;
                link.download = `rapport_journalier_${commercialUsername}_${start}_${end}.pdf`;
                document.body.appendChild(link);
                link.click();
                document.body.removeChild(link);
                window.URL.revokeObjectURL(url);
                this.isDownloading = false;
            },
            error: (err) => {
                console.error('Error downloading PDF', err);
                this.isDownloading = false;
            }
        });
    }
}

