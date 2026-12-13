import { Component, OnInit, OnDestroy } from '@angular/core';
import { Store } from '@ngrx/store';
import { Observable, Subject, combineLatest, BehaviorSubject } from 'rxjs';
import { takeUntil, map, startWith, tap, take, filter, switchMap, debounceTime, distinctUntilChanged } from 'rxjs/operators';
import { TontineService } from 'src/app/core/services/tontine.service';
import { selectTontineSession, selectPaginatedTontineMembers, selectTontineMemberPaginationLoading, selectTontineMemberPaginationHasMore } from 'src/app/store/tontine/tontine.selectors';
import { loadTontineSession, loadFirstPageTontineMembers, loadNextPageTontineMembers } from 'src/app/store/tontine/tontine.actions';
import { ActionSheetController, NavController } from '@ionic/angular';
import { selectAuthUser } from 'src/app/store/auth/auth.selectors';
import * as KpiActions from 'src/app/store/kpi/kpi.actions';
import * as KpiSelectors from 'src/app/store/kpi/kpi.selectors';
import { TontineMemberView } from 'src/app/models/tontine.model';
import { TontineMemberRepositoryExtensions, TONTINE_QUARTER_OTHER } from 'src/app/core/repositories/tontine-member.repository.extensions';
import {
    buildDashboardMemberFilters,
    coerceDashboardStatus,
    isClosedTontineSession,
    NO_PLANNED_DELIVERY_FILTER,
    PLANNED_DELIVERY_OPTIONS,
    PlannedDeliveryMode,
    PlannedDeliverySelection
} from './tontine-dashboard-filters';
import { formatPlannedDate } from 'src/app/core/utils/tontine-planned-date.util';
import { TontineRouteSheetService } from './tontine-route-sheet.service';
import { FeedbackService } from 'src/app/core/services/feedback.service';

@Component({
    selector: 'app-tontine-dashboard',
    templateUrl: './tontine-dashboard.page.html',
    styleUrls: ['./tontine-dashboard.page.scss'],
    standalone: false
})
export class TontineDashboardPage implements OnInit, OnDestroy {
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

    // Filters (Local State for API calls)
    searchTerm$ = new BehaviorSubject<string>('');
    /** Session ouverte : « todo » = pas encore cotisé aujourd'hui. Session clôturée : bascule vers « unordered ». */
    statusFilter$ = new BehaviorSubject<string>('todo');
    /** Chaîne vide = toutes les localités. */
    quarterFilter$ = new BehaviorSubject<string>('');
    readonly otherQuarter = TONTINE_QUARTER_OTHER;
    /** Filtre « Livraison prévue », appliqué à la pastille « Commandés » seulement. */
    plannedFilter$ = new BehaviorSubject<PlannedDeliverySelection>(NO_PLANNED_DELIVERY_FILTER);
    readonly plannedOptions = PLANNED_DELIVERY_OPTIONS;
    readonly formatPlannedDate = formatPlannedDate;
    printing = false;

    quarters: string[] = [];
    hasUnsetQuarter = false;

    private destroy$ = new Subject<void>();
    private sessionId: string | null = null;
    private sessionStatus: string | null = null;
    private commercialUsername = '';
    private quartersRequestId = 0;

    constructor(
        private store: Store,
        private navCtrl: NavController,
        private actionSheetCtrl: ActionSheetController,
        private memberRepository: TontineMemberRepositoryExtensions,
        private routeSheetService: TontineRouteSheetService,
        private feedback: FeedbackService,
    ) {
        this.session$ = this.store.select(selectTontineSession);
        this.members$ = this.store.select(selectPaginatedTontineMembers);
        this.loading$ = this.store.select(selectTontineMemberPaginationLoading);
        this.hasMore$ = this.store.select(selectTontineMemberPaginationHasMore);

        this.isGroupedView$ = combineLatest([
            this.statusFilter$,
            this.quarterFilter$,
            this.session$
        ]).pipe(
            map(([status, quarter, session]) =>
                status === 'todo' && !quarter && !isClosedTontineSession(session?.status)
            )
        );

        this.currentYear$ = this.session$.pipe(
            map(session => session ? session.year : new Date().getFullYear())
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
                if (status !== 'todo') return [];

                const groups: { [key: string]: TontineMemberView[] } = {};
                members.forEach(m => {
                    const quarter = m.clientQuarter || 'Autre';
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
                this.sessionStatus = session.status ?? null;
                this.commercialUsername = user.username;

                if (this.sessionId) {
                    void this.refreshQuarters();
                    // Load KPIs
                    this.store.dispatch(KpiActions.loadTontineKpi({
                        sessionId: this.sessionId,
                        commercialUsername: this.commercialUsername,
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
            this.plannedFilter$.pipe(distinctUntilChanged())
        ]).pipe(
            takeUntil(this.destroy$),
            tap(([session, search, status, quarter, planned]) => {
                this.sessionId = session.id;
                this.sessionStatus = session.status ?? null;
                const effective = coerceDashboardStatus(session.status, status);
                if (effective !== status) {
                    this.statusFilter$.next(effective);
                    return;
                }
                this.loadFirstPage(session.id, search, effective, quarter, planned);
            })
        ).subscribe();
    }

    ionViewWillEnter() {
        // Refresh logic if needed, but Reactive streams likely handle it if state is preserved.
        // If we want to force refresh on enter:
        if (this.sessionId) {
            void this.refreshQuarters();
            this.loadFirstPage(
                this.sessionId,
                this.searchTerm$.value,
                this.statusFilter$.value,
                this.quarterFilter$.value,
                this.plannedFilter$.value
            );
        }
    }

    ngOnDestroy() {
        this.destroy$.next();
        this.destroy$.complete();
    }

    loadFirstPage(sessionId: string, search: string, status: string, quarter: string, planned: PlannedDeliverySelection) {
        const filters = buildDashboardMemberFilters(search, status, quarter, this.sessionStatus, planned);
        this.store.dispatch(loadFirstPageTontineMembers({
            sessionId,
            filters
        }));
    }

    loadMoreMembers(event: any) {
        if (this.sessionId) {
            this.store.dispatch(loadNextPageTontineMembers({
                sessionId: this.sessionId,
                filters: buildDashboardMemberFilters(
                    this.searchTerm$.value,
                    this.statusFilter$.value,
                    this.quarterFilter$.value,
                    this.sessionStatus,
                    this.plannedFilter$.value
                )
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
        this.statusFilter$.next(status);
    }

    isSessionClosed(session: { status?: string } | null | undefined): boolean {
        return isClosedTontineSession(session?.status);
    }

    filterByQuarter(event: CustomEvent<{ value?: string | null }>) {
        const raw = event?.detail?.value;
        const value = raw == null || raw === '__ALL__' ? '' : String(raw);
        if (value === this.quarterFilter$.value) {
            return;
        }
        this.quarterFilter$.next(value);
    }

    filterByPlannedMode(event: CustomEvent<{ value?: PlannedDeliveryMode | null }>) {
        const mode = event?.detail?.value ?? 'all';
        const current = this.plannedFilter$.value;
        if (mode !== current.mode) {
            this.plannedFilter$.next({ mode, date: current.date });
        }
    }

    filterByPlannedDate(date: string | null) {
        this.plannedFilter$.next({ mode: 'date', date });
    }

    /** Feuille de tournée des commandes correspondant aux filtres affichés, toutes pages confondues. */
    async printRouteSheet() {
        if (this.printing || !this.sessionId || !this.commercialUsername) {
            return;
        }
        this.printing = true;
        try {
            const printed = await this.routeSheetService.print(this.sessionId, this.commercialUsername, {
                search: this.searchTerm$.value,
                quarter: this.quarterFilter$.value,
                planned: this.plannedFilter$.value
            });
            if (!printed) {
                await this.feedback.warning('Aucune commande à imprimer avec ces filtres.', { title: 'Feuille de tournée' });
            }
        } catch (error) {
            console.error('Feuille de tournée non imprimée', error);
            await this.feedback.error(error, {
                title: 'Impression impossible',
                fallback: 'La feuille de tournée n\'a pas pu être imprimée.'
            });
        } finally {
            this.printing = false;
        }
    }

    private async refreshQuarters() {
        if (!this.sessionId || !this.commercialUsername) {
            return;
        }
        const requestId = ++this.quartersRequestId;
        try {
            const result = await this.memberRepository.findDistinctQuarters(this.sessionId, this.commercialUsername);
            if (requestId !== this.quartersRequestId) {
                return; // réponse périmée
            }
            this.quarters = result.quarters;
            this.hasUnsetQuarter = result.hasUnset;
            this.resetUnknownQuarter();
        } catch (error) {
            console.error('Dashboard: localités indisponibles', error);
        }
    }

    /** Une localité choisie qui n'existe plus (autre session, données changées) est abandonnée. */
    private resetUnknownQuarter() {
        const current = this.quarterFilter$.value;
        if (!current) {
            return;
        }
        const known = current === TONTINE_QUARTER_OTHER
            ? this.hasUnsetQuarter
            : this.quarters.includes(current);
        if (!known) {
            this.quarterFilter$.next('');
        }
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
            'ACTIVE': 'status-active',
            'PENDING': 'status-pending',
            'VALIDATED': 'status-pending',
            'DELIVERED': 'status-delivered'
        };
        return classes[status] || '';
    }
}
