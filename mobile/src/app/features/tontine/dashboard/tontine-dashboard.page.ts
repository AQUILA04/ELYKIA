import { tontineFrequencyLabel } from '../../../models/tontine.model';
import { Component, OnInit, OnDestroy } from '@angular/core';
import { Store } from '@ngrx/store';
import { Observable, Subject, combineLatest, BehaviorSubject } from 'rxjs';
import { takeUntil, map, startWith, tap, take, filter, switchMap, debounceTime, distinctUntilChanged } from 'rxjs/operators';
import { TontineService } from 'src/app/core/services/tontine.service';
import { selectTontineSession, selectPaginatedTontineMembers, selectTontineMemberPaginationLoading, selectTontineMemberPaginationHasMore } from 'src/app/store/tontine/tontine.selectors';
import { loadTontineSession, loadTontineSessionSuccess, loadFirstPageTontineMembers, loadNextPageTontineMembers } from 'src/app/store/tontine/tontine.actions';
import { ActionSheetController, NavController } from '@ionic/angular';
import { selectAuthUser } from 'src/app/store/auth/auth.selectors';
import * as KpiActions from 'src/app/store/kpi/kpi.actions';
import * as KpiSelectors from 'src/app/store/kpi/kpi.selectors';
import { TontineMemberView } from 'src/app/models/tontine.model';
import { TontineMemberRepositoryExtensions } from 'src/app/core/repositories/tontine-member.repository.extensions';
import {
    NO_PLANNED_DELIVERY_FILTER,
    PLANNED_DELIVERY_OPTIONS,
    PlannedDeliverySelection,
    buildDashboardMemberFilters,
    coerceDashboardStatus,
    isClosedTontineSession
} from './tontine-dashboard-filters';
import { TontineRouteSheetService } from './tontine-route-sheet.service';

@Component({
    selector: 'app-tontine-dashboard',
    templateUrl: './tontine-dashboard.page.html',
    styleUrls: ['./tontine-dashboard.page.scss'],
    standalone: false
})
export class TontineDashboardPage implements OnInit, OnDestroy {
    readonly frequencyLabel = tontineFrequencyLabel;
    session$: Observable<any>;
    members$: Observable<TontineMemberView[]>;
    loading$: Observable<boolean>;
    hasMore$: Observable<boolean>;

    // Derived streams for UI
    groupedMembers$: Observable<{ quarter: string, members: TontineMemberView[] }[]>;
    isGroupedView$: Observable<boolean>;

    // Stats
    totalMembers$: Observable<number>;
    totalCollected$: Observable<number>;
    pendingDeliveries$: Observable<number>;
    currentYear$: Observable<number>;
    sessionLabel$: Observable<string>;

    // Filters (Local State for API calls)
    searchTerm$ = new BehaviorSubject<string>('');
    statusFilter$ = new BehaviorSubject<string>('todo'); // Default to 'todo' as it is the most useful view
    quarterFilter$ = new BehaviorSubject<string>('');
    plannedFilter$ = new BehaviorSubject<PlannedDeliverySelection>(NO_PLANNED_DELIVERY_FILTER);
    quarters: string[] = [];
    readonly plannedOptions = PLANNED_DELIVERY_OPTIONS;
    sessionClosed = false;

    private destroy$ = new Subject<void>();
    private sessionId: string | null = null;
    private commercialUsername: string | null = null;

    constructor(
        private store: Store,
        private navCtrl: NavController,
        private actionSheetCtrl: ActionSheetController,
        private tontineService: TontineService,
        private memberFilters: TontineMemberRepositoryExtensions,
        private routeSheet: TontineRouteSheetService,
    ) {
        this.session$ = this.store.select(selectTontineSession);
        this.members$ = this.store.select(selectPaginatedTontineMembers);
        this.loading$ = this.store.select(selectTontineMemberPaginationLoading);
        this.hasMore$ = this.store.select(selectTontineMemberPaginationHasMore);

        this.isGroupedView$ = this.statusFilter$.pipe(
            map(status => status === 'todo' || status === 'unordered')
        );

        this.currentYear$ = this.session$.pipe(
            map(session => session ? session.year : new Date().getFullYear())
        );
        this.sessionLabel$ = this.session$.pipe(
            map(session => session?.name || (session?.year ? `Session ${session.year}` : 'Session'))
        );

        // KPI Selectors from KpiStore
        this.totalMembers$ = this.store.select(KpiSelectors.selectTontineKpiTotalMembersBySession);
        this.totalCollected$ = this.store.select(KpiSelectors.selectTontineKpiTotalCollected);
        this.pendingDeliveries$ = this.store.select(KpiSelectors.selectTontineKpiPendingDeliveries);

        // Grouping logic (Local, based on current page of members)
        // When status is 'todo', the backend sorts by Quarter, so grouping should be consistent.
        this.groupedMembers$ = combineLatest([
            this.members$,
            this.statusFilter$
        ]).pipe(
            map(([members, status]) => {
                if (status !== 'todo' && status !== 'unordered') return [];

                const groups: { [key: string]: TontineMemberView[] } = {};
                members.forEach(m => {
                    const quarter = (m.clientQuarter || '').trim() || 'Autre';
                    if (!groups[quarter]) {
                        groups[quarter] = [];
                    }
                    groups[quarter].push(m);
                });

                return Object.keys(groups).sort().map(quarter => ({
                    quarter,
                    members: groups[quarter]
                }));
            })
        );
    }

    ngOnInit() {
        // Load Tontine Session
        this.store.dispatch(loadTontineSession());

        // Handle Session & User Loading -> Trigger Initial Load
        combineLatest([
            this.session$.pipe(filter(s => !!s && !!s.id)),
            this.store.select(selectAuthUser).pipe(filter(u => !!u))
        ]).pipe(
            takeUntil(this.destroy$),
            tap(([session, user]) => {
                this.sessionId = session.id;
                this.sessionClosed = isClosedTontineSession(session.status);
                const coerced = coerceDashboardStatus(session.status, this.statusFilter$.value);
                if (coerced !== this.statusFilter$.value) {
                    this.statusFilter$.next(coerced);
                }
                const commercialUsername = user.username;
                this.commercialUsername = commercialUsername;
                void this.refreshQuarters();

                if (this.sessionId) {
                    // Load KPIs
                    this.store.dispatch(KpiActions.loadTontineKpi({
                        sessionId: this.sessionId,
                        commercialUsername,
                        dateFilter: { startDate: new Date().toISOString(), endDate: new Date().toISOString() }
                    }));
                }
            })
        ).subscribe();

        // Handle Filter Changes -> Trigger Pagination Load
        combineLatest([
            this.session$.pipe(filter(s => !!s && !!s.id)),
            this.searchTerm$.pipe(debounceTime(300), distinctUntilChanged()),
            this.statusFilter$.pipe(distinctUntilChanged()),
            this.quarterFilter$.pipe(distinctUntilChanged()),
            this.plannedFilter$.pipe(distinctUntilChanged((a, b) => a.mode === b.mode && a.date === b.date))
        ]).pipe(
            takeUntil(this.destroy$),
            tap(([session, search, status]) => {
                this.loadFirstPage(session.id, search, status);
            })
        ).subscribe();
    }

    ionViewWillEnter() {
        // Refresh logic if needed, but Reactive streams likely handle it if state is preserved.
        // If we want to force refresh on enter:
        if (this.sessionId) {
            const search = this.searchTerm$.value;
            const status = this.statusFilter$.value;
            this.loadFirstPage(this.sessionId, search, status);
        }
    }

    ngOnDestroy() {
        this.destroy$.next();
        this.destroy$.complete();
    }

    async chooseSession(): Promise<void> {
        const sessions = await this.tontineService.listLocalSessions();
        if (!sessions.length) {
            return;
        }
        const sheet = await this.actionSheetCtrl.create({
            header: 'Choisir une session',
            buttons: [
                ...sessions.map(session => ({
                    text: session.name || `Session ${session.year}`,
                    handler: () => {
                        this.tontineService.selectSession(session);
                        this.store.dispatch(loadTontineSessionSuccess({ session }));
                    }
                })),
                { text: 'Annuler', role: 'cancel' }
            ]
        });
        await sheet.present();
    }

    loadFirstPage(sessionId: string, search: string, status: string) {
        console.log('Dashboard: Loading First Page', { sessionId, search, status });

        this.store.dispatch(loadFirstPageTontineMembers({
            sessionId,
            filters: this.buildFilters(search, status)
        }));
    }

    private async refreshQuarters(): Promise<void> {
        if (!this.sessionId || !this.commercialUsername) {
            return;
        }
        this.quarters = await this.memberFilters.findDistinctQuarters(this.sessionId, this.commercialUsername);
        const selected = this.quarterFilter$.value.trim();
        if (selected && !this.quarters.includes(selected)) {
            this.quarterFilter$.next('');
        }
    }

    /**
     * UI : 'all', 'active', 'todo' (pas encore cotisé aujourd'hui) excluent les membres déjà livrés ;
     * 'delivered' n'affiche que les livrés, le dernier livré en tête (filtre appliqué aussi côté serveur).
     */
    private buildFilters(search: string, status: string): any {
        return buildDashboardMemberFilters(
            search,
            status,
            this.quarterFilter$.value,
            this.sessionClosed ? 'CLOSED' : 'ACTIVE',
            this.plannedFilter$.value
        );
    }

    filterByQuarter(quarter: string): void {
        this.quarterFilter$.next(quarter);
    }

    filterByPlanned(mode: PlannedDeliverySelection['mode'], date: string | null = null): void {
        this.plannedFilter$.next({ mode, date });
    }

    async printRouteSheet(): Promise<void> {
        if (!this.sessionId || !this.commercialUsername) {
            return;
        }
        const filters = this.buildFilters(this.searchTerm$.value, 'ordered');
        await this.routeSheet.print(this.sessionId, this.commercialUsername, filters, [
            this.quarterFilter$.value ? `Quartier : ${this.quarterFilter$.value}` : 'Tous les quartiers'
        ]);
    }

    loadMoreMembers(event: any) {
        if (this.sessionId) {
            const search = this.searchTerm$.value;
            const status = this.statusFilter$.value;
            this.store.dispatch(loadNextPageTontineMembers({
                sessionId: this.sessionId,
                filters: this.buildFilters(search, status)
            }));
        }

        // Listen to loading state to complete the infinite scroll
        this.loading$.pipe(
            filter(loading => !loading),
            take(1)
        ).subscribe(() => {
            event.target.complete();
        });
    }

    filterByStatus(status: string) {
        this.statusFilter$.next(coerceDashboardStatus(this.sessionClosed ? 'CLOSED' : 'ACTIVE', status));
    }

    onSearch(event: any) {
        this.searchTerm$.next(event.detail?.value ?? event.target?.value ?? '');
    }

    viewMemberDetails(memberId: string) {
        this.navCtrl.navigateForward(['/tontine/member-detail', memberId]);
    }

    registerNewMember() {
        this.navCtrl.navigateForward(['/tontine/member-registration']);
    }

    goBack() {
        this.navCtrl.navigateBack('/tabs/dashboard');
    }

    async showMenu() {
        const actionSheet = await this.actionSheetCtrl.create({
            header: 'Options',
            buttons: [
                {
                    text: 'Démarrer une nouvelle session',
                    icon: 'play-circle-outline',
                    handler: () => {
                        this.startNewSession();
                    }
                },
                {
                    text: 'Voir les rapports',
                    icon: 'document-text-outline',
                    handler: () => {
                        this.viewReports();
                    }
                },
                {
                    text: 'Mes packs',
                    icon: 'cube-outline',
                    handler: () => {
                        this.navCtrl.navigateForward(['/tontine/my-packs']);
                    }
                },
                {
                    text: 'Prises en charge',
                    icon: 'person-add-outline',
                    handler: () => {
                        this.navCtrl.navigateForward(['/tontine/enrolments']);
                    }
                },
                {
                    text: 'Synchroniser',
                    icon: 'sync-outline',
                    handler: () => {
                        this.synchronize();
                    }
                },
                {
                    text: 'Annuler',
                    icon: 'close',
                    role: 'cancel'
                },
            ],
            cssClass: 'elyk-action-sheet'
        });
        await actionSheet.present();
    }

    startNewSession() {
        console.log('Start new session');
    }

    viewReports() {
        console.log('View reports');
    }

    synchronize() {
        console.log('Synchronize');
    }

    /**
     * À la clôture, le serveur passe tous les membres en PENDING.
     * « Commande » / « Validée » seulement si une livraison est enregistrée, sinon « À livrer ».
     */
    getStatusLabel(member: Pick<TontineMemberView, 'deliveryStatus' | 'hasOrder'>): string {
        const status = member.deliveryStatus;
        if ((status === 'PENDING' || status === 'VALIDATED') && !member.hasOrder) {
            return 'À livrer';
        }
        const labels: { [key: string]: string } = {
            'SESSION_INPROGRESS': 'En cours',
            'ACTIVE': 'ACTIF',
            'PENDING': 'Commande',
            'VALIDATED': 'Validée',
            'DELIVERED': 'Livré'
        };
        return labels[status] || status;
    }

    getStatusClass(member: Pick<TontineMemberView, 'deliveryStatus' | 'hasOrder'>): string {
        const status = member.deliveryStatus;
        if ((status === 'PENDING' || status === 'VALIDATED') && !member.hasOrder) {
            return '';
        }
        const classes: { [key: string]: string } = {
            'SESSION_INPROGRESS': 'status-active',
            'ACTIVE': 'status-active',
            'PENDING': 'status-pending',
            'VALIDATED': 'status-pending',
            'DELIVERED': 'status-delivered'
        };
        return classes[status] || '';
    }
}
