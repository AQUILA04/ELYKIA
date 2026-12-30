import { warehouseStockLabel } from 'src/app/core/utils/warehouse-stock.util';
import { LoggerService } from 'src/app/core/services/logger.service';
import { tontineLog, tontineLogError } from 'src/app/core/utils/tontine-flow-log';
import { Component, OnInit, OnDestroy, Optional, ViewChild } from '@angular/core';
import { TontineSocietyShareService, newSocietyShareReference } from 'src/app/core/services/tontine-society-share.service';
import { SocietyShareInput, regularContributionOf } from 'src/app/core/utils/tontine-society-share-prompt.util';
import { openSocietyShareForm } from 'src/app/shared/components/tontine-society-share-modal/tontine-society-share-modal.component';
import { reconcileWithServerBalance, societyShareIncreaseOf } from 'src/app/core/services/tontine-calculation.service';
import { FeedbackService } from 'src/app/core/services/feedback.service';
import { tontineCeilingExceededMessage } from 'src/app/core/utils/tontine-order-ceiling.util';
import { ActivatedRoute } from '@angular/router';
import { NavController, AlertController, LoadingController, IonInfiniteScroll, ModalController, ActionSheetController } from '@ionic/angular';
import { MemoizedSelector, Store } from '@ngrx/store';
import { Subject, Observable, firstValueFrom } from 'rxjs';
import { takeUntil, take } from 'rxjs/operators';

import { TontineMemberRepository } from 'src/app/core/repositories/tontine-member.repository';
import { TontineCollectionRepository } from 'src/app/core/repositories/tontine-collection.repository';
import { ClientRepository } from 'src/app/core/repositories/client.repository';
import { TontineStockRepository } from 'src/app/core/repositories/tontine-stock.repository';
import { TontineDeliveryRepository } from 'src/app/core/repositories/tontine-delivery.repository';
import { TontineWriteService } from 'src/app/core/services/tontine-write.service';
import { TontineService } from 'src/app/core/services/tontine.service';
import { HybridSyncUiService } from 'src/app/core/services/hybrid-sync-ui.service';
import { OnlineWriteError, WriteErrorKind } from 'src/app/core/services/online-first-write.types';
import { DatabaseService } from 'src/app/core/services/database.service';
import { ArticleService } from 'src/app/core/services/article.service';
import { ArticleRepository } from 'src/app/core/repositories/article.repository';
import { overlayServerPrices, saleOffersFromArticle } from 'src/app/core/utils/article-sale-offers';
import { TontineCalculationService } from 'src/app/core/services/tontine-calculation.service';
import { TontineArticlePriceRow, TontinePriceGridService, tontineGridPackPrice } from 'src/app/core/services/tontine-price-grid.service';

import { TontineMember, TontineSession, TontineDelivery, TontineDeliveryItem, TontineStock, TontineDeliveryCreationMode, societyShareModeOf } from 'src/app/models/tontine.model';
import { Article } from 'src/app/models/article.model';
import { Client } from 'src/app/models/client.model';
import {
    selectTontineSession,
    selectPaginatedTontineStocks,
    selectTontineStockPaginationLoading,
    selectTontineStockPaginationHasMore
} from 'src/app/store/tontine/tontine.selectors';
import * as TontineActions from 'src/app/store/tontine/tontine.actions';
import {
    selectCatalogueArticles,
    selectCatalogueLoading,
    selectCatalogueHasMore
} from 'src/app/store/article/article.selectors';
import * as ArticleActions from 'src/app/store/article/article.actions';
import { selectAuthUser } from 'src/app/store/auth/auth.selectors';
import { TontineDeliveryReceiptModalComponent } from 'src/app/shared/components/tontine-delivery-receipt-modal/tontine-delivery-receipt-modal.component';
import { PrintableTontineDelivery } from 'src/app/core/services/printing.service';
import { DailyConsentGuardService } from 'src/app/features/daily-consent/daily-consent-guard.service';
import { DailyConsentStateService } from 'src/app/core/daily-consent/daily-consent-state.service';
import { normalizePlannedDate } from 'src/app/core/utils/tontine-planned-date.util';
import {
    TontineOrderConfirmModalComponent,
    TontineOrderConfirmResult
} from 'src/app/shared/components/tontine-order-confirm-modal/tontine-order-confirm-modal.component';
import { generateTontineAuthenticityCode, generateTontineDeliveryReference } from 'src/app/core/utils/tontine-delivery-reference.util';
import { TontineOrderReceiptModalComponent } from 'src/app/shared/components/tontine-order-receipt-modal/tontine-order-receipt-modal.component';
import { PrintableTontineOrder } from 'src/app/core/services/printing.service';
import {
    canCreateTontineOrder,
    canPhysicallyDeliverTontine,
    normalizeTontineStatus,
    pickMemberTontineDelivery
} from 'src/app/core/utils/tontine-delivery-status.util';

interface DeliveryViewModel {
    member: TontineMember | null;
    client: Client | null;
    session: TontineSession | null;
    stocks: TontineStock[];
    totalBudget: number;
    societyShare: number;
    availableBudget: number;
    projectedBudget: number;
    usedBudget: number;
    remainingBudget: number;
    selectedCount: number;
    loading: boolean;
    allocationVersion: 'V1' | 'V2' | 'V3' | null;
    isOfflineEstimate: boolean;
    isExactBudget: boolean;
}

/** Plafond technique d'unités commandables depuis le catalogue (pas de stock tontine requis). */
const CATALOGUE_MAX_UNITS = 1000000;

interface CartLineDetails {
    price: number;
    name: string;
    maxQty: number;
    articleId: string;
    stockId?: string;
    salePackMode?: string;
    unitsPerPack?: number;
    packLabel?: string;
}

import { parseMemberPacks } from '../../member-packs';
import { PackHandover, packHandover, PackPriceRow, packReceiptLines } from '../../pack-handover';
@Component({
    selector: 'app-delivery-creation',
    templateUrl: './delivery-creation.page.html',
    styleUrls: ['./delivery-creation.page.scss'],
    standalone: false
})
export class DeliveryCreationPage implements OnInit, OnDestroy {
    @ViewChild(IonInfiniteScroll) infiniteScroll!: IonInfiniteScroll;

    vm: DeliveryViewModel = {
        member: null,
        client: null,
        session: null,
        stocks: [],
        totalBudget: 0,
        societyShare: 0,
        availableBudget: 0,
        projectedBudget: 0,
        usedBudget: 0,
        remainingBudget: 0,
        selectedCount: 0,
        loading: false,
        allocationVersion: null,
        isOfflineEstimate: false,
        isExactBudget: true
    };

    private destroy$ = new Subject<void>();
    private memberId: string | null = null;
    private commercialUsername: string | null = null;
    /** Part société saisie sur cet écran : envoyée avec la commande. */
    societyShareInput: SocietyShareInput | null = null;
    /** Total cotisé hors collectes de livraison (la part société ne peut pas le dépasser). */
    regularContribution = 0;
    /** Part calculée par le système (affichée dans le formulaire de réajustement). */
    systemSocietyShare = 0;
    /** Saisie de la fiche membre faite hors ligne, pas encore envoyée : l'étape obligatoire est faite. */
    private hasPendingSocietyShare = false;
    private readonly societyShareReference = newSocietyShareReference('SSA-CMD');
    /** Référence réservée avant l'enregistrement, pour rattacher un complément saisi hors ligne. */
    private pendingOrderReference: string | null = null;

    private currentSearchQuery = '';
    stocks$: Observable<TontineStock[]>;
    catalogue$: Observable<Article[]>;
    stockLoading$: Observable<boolean>;
    catalogueLoading$: Observable<boolean>;
    stockHasMore$: Observable<boolean>;
    catalogueHasMore$: Observable<boolean>;

    /** Cart key = articleId (catalogue) or stockId (stock tontine). */
    private cart = new Map<string, number>();
    private cartDetails = new Map<string, CartLineDetails>();
    offersByArticle = new Map<string, Array<{ mode: string; label: string; unitsPerPack: number; salePrice: number }>>();
    /** Offre (unité / pack) choisie par ligne de panier : `mode:unitsPerPack`. */
    private offerSelection = new Map<string, string>();
    /** Évite de vider le panier si on recharge la même source (ex. patch e2e du statut). */
    private lastCatalogueMode: boolean | null = null;

    constructor(
        private route: ActivatedRoute,
        private navCtrl: NavController,
        private alertCtrl: AlertController,
        private actionSheetCtrl: ActionSheetController,
        private loadingCtrl: LoadingController,
        private modalCtrl: ModalController,
        private store: Store,
        private memberRepo: TontineMemberRepository,
        private collectionRepo: TontineCollectionRepository,
        private clientRepo: ClientRepository,
        private stockRepo: TontineStockRepository,
        private deliveryRepo: TontineDeliveryRepository,
        private tontineWriteService: TontineWriteService,
        private tontineService: TontineService,
        private hybridSyncUiService: HybridSyncUiService,
        private dbService: DatabaseService,
        private articleService: ArticleService,
        private articleRepository: ArticleRepository,
        private tontineCalculationService: TontineCalculationService,
        private dailyConsentGuard: DailyConsentGuardService,
        private dailyConsentState: DailyConsentStateService,
        private feedback: FeedbackService,
        @Optional() private societyShareService?: TontineSocietyShareService,
        @Optional() private logger?: LoggerService,
        @Optional() private priceGrid?: TontinePriceGridService
    ) {
        this.stocks$ = this.store.select(selectPaginatedTontineStocks);
        this.catalogue$ = this.store.select(selectCatalogueArticles);
        this.stockLoading$ = this.store.select(selectTontineStockPaginationLoading);
        this.catalogueLoading$ = this.store.select(selectCatalogueLoading);
        this.stockHasMore$ = this.store.select(selectTontineStockPaginationHasMore);
        this.catalogueHasMore$ = this.store.select(selectCatalogueHasMore);
    }

    /**
     * Filtre rapide des articles : le stock tontine du commercial ou le catalogue général.
     * `null` : choix par défaut selon la session (ouverte → catalogue, clôturée → stock).
     * Une commande choisie dans le stock ne le touche pas ; seule la remise le débite.
     */
    articleSource: 'STOCK' | 'CATALOGUE' | null = null;

    get effectiveArticleSource(): 'STOCK' | 'CATALOGUE' {
        if (this.articleSource) {
            return this.articleSource;
        }
        return normalizeTontineStatus(this.vm.session?.status) === 'CLOSED' ? 'STOCK' : 'CATALOGUE';
    }

    get isCatalogueMode(): boolean {
        return this.effectiveArticleSource === 'CATALOGUE';
    }

    /** Session ouverte : commande seulement ; session clôturée : commande ou remise. */
    get isSessionClosed(): boolean {
        return normalizeTontineStatus(this.vm.session?.status) === 'CLOSED';
    }

    /** Le filtre s'affiche tant qu'une commande est possible (session ouverte ou clôturée). */
    get canChooseArticleSource(): boolean {
        return canCreateTontineOrder(this.vm.session?.status);
    }

    onArticleSourceChange(event: any): void {
        const next = String(event?.detail?.value ?? '') === 'CATALOGUE' ? 'CATALOGUE' : 'STOCK';
        if (next === this.effectiveArticleSource) {
            return;
        }
        this.articleSource = next;
        this.refreshArticleSource();
    }

    /** Quantités déjà commandées par article dans le stock tontine du commercial (indicatif). */
    reservedByArticle = new Map<string, number>();

    reservedFor(stock: TontineStock): number {
        return this.reservedByArticle.get(String(stock.articleId)) ?? 0;
    }

    /** Stock disponible moins ce qui est déjà réservé par d'autres commandes, sans descendre sous zéro. */
    freeFor(stock: TontineStock): number {
        return Math.max(0, (stock.availableQuantity ?? 0) - this.reservedFor(stock));
    }

    private async loadReservations(): Promise<void> {
        if (!this.commercialUsername) {
            this.reservedByArticle = new Map();
            return;
        }
        try {
            this.reservedByArticle = await this.deliveryRepo.reservedQuantitiesByArticle(this.commercialUsername);
        } catch (error) {
            console.error('Error loading tontine stock reservations:', error);
            this.reservedByArticle = new Map();
        }
    }


    /** Trace du parcours dans le journal de l'application (`grep TONTINE`). */
    private flow(step: string, details?: Record<string, unknown>): void {
        tontineLog(this.logger, step, details);
    }

    private flowError(step: string, error: unknown, details?: Record<string, unknown>): void {
        tontineLogError(this.logger, step, error, details);
    }

    priceGridNotice: string | null = null;
    priceGridReady = false;

    async ngOnInit() {
        this.memberId = this.route.snapshot.queryParamMap.get('memberId');
        this.flow('page commande/livraison : ouverture', { memberId: this.memberId });

        if (!this.memberId) {
            this.showError('ID du membre manquant');
            this.navCtrl.back();
            return;
        }

        // Même source locale que la fiche membre ; puis, en mode hybride, relecture serveur en arrière-plan
        // (sans bloquer l'écran, et sans effet si le statut n'a pas changé).
        this.store.dispatch(TontineActions.loadTontineSession());
        void this.refreshSessionForGate(true);

        this.store.select(selectTontineSession)
            .pipe(takeUntil(this.destroy$))
            .subscribe(session => {
                if (session) {
                    this.vm.session = session;
                    this.refreshArticleSource();
                }
            });

        this.store.select(selectAuthUser)
            .pipe(takeUntil(this.destroy$))
            .subscribe(user => {
                if (user) {
                    this.commercialUsername = user.username;
                    this.refreshArticleSource();
                }
            });

        this.store.select(selectCatalogueArticles)
            .pipe(takeUntil(this.destroy$))
            .subscribe(articles => {
                void this.hydrateGridPrices((articles || []).map(article => article.id));
            });
        this.store.select(selectPaginatedTontineStocks)
            .pipe(takeUntil(this.destroy$))
            .subscribe(stocks => {
                void this.hydrateGridPrices((stocks || []).map(stock => stock.articleId));
            });

        await this.loadMemberData();
        await this.loadPriceGrid();

        if (this.commercialUsername && this.memberId) {
            const hasExistingDelivery = await this.checkExistingDelivery();
            this.flow('page commande/livraison : commande existante ?', { hasExistingDelivery });
            if (hasExistingDelivery) {
                const alert = await this.alertCtrl.create({
                    header: 'Livraison déjà effectuée',
                    message: 'Ce membre a déjà une livraison enregistrée. Vous ne pouvez pas créer une nouvelle livraison.',
                    buttons: [
                        {
                            text: 'OK',
                            handler: () => {
                                this.navigateToTontineDashboard();
                            }
                        }
                    ]
                });
                await alert.present();
                return;
            }
        }

        await this.ensureMandatorySocietyShare();
    }

    async ionViewWillEnter() {
        this.flow('page commande/livraison : ionViewWillEnter', { memberId: this.memberId });
        if (this.memberId) {
            await this.loadMemberData();
        }
    }

    ngOnDestroy() {
        this.store.dispatch(TontineActions.resetTontineStockPagination());
        this.destroy$.next();
        this.destroy$.complete();
    }

    /**
     * Recharge la bonne source (catalogue vs stock) selon le statut de session.
     * Exposé pour les tests e2e qui patchent le statut localement.
     */
    refreshArticleSource(): void {
        const nextCatalogueMode = this.isCatalogueMode;
        if (this.lastCatalogueMode !== nextCatalogueMode) {
            this.cart.clear();
            this.cartDetails.clear();
            this.offerSelection.clear();
            this.updateBudgetCalculations();
            this.lastCatalogueMode = nextCatalogueMode;
        }

        if (nextCatalogueMode) {
            this.loadCatalogue();
            return;
        }

        if (!this.vm.session || !this.commercialUsername) {
            return;
        }
        this.loadStocks();
    }

    async loadMemberData() {
        try {
            const members = await this.memberRepo.findAll();
            this.vm.member = members.find(m => String(m.id) === String(this.memberId)) || null;
            this.packPrices = (await this.dbService.query(
                'SELECT id, packPrice, discountAmount FROM tontine_packs'))?.values ?? [];
            if (this.vm.member && this.societyShareService) {
                // Part société saisie hors ligne sur la fiche membre : appliquée jusqu'à son envoi.
                const before = this.vm.member;
                this.vm.member = await this.societyShareService.withPendingOverride(this.vm.member);
                this.hasPendingSocietyShare = this.vm.member !== before;
            }
            if (this.vm.member && this.societyShareInput) {
                this.vm.member = { ...this.vm.member, societyShareOverride: this.societyShareInput.amount };
            }

            if (this.vm.member) {
                this.vm.client = await this.clientRepo.findById(this.vm.member.clientId);

                const collections = await this.collectionRepo.getByMemberId(this.memberId!);
                this.vm.totalBudget = collections.reduce((sum, c) => sum + (c.amount || 0), 0);
                this.regularContribution = regularContributionOf(collections);

                if (this.vm.session) {
                    const status = await this.tontineCalculationService.calculateMemberStatus(
                        this.vm.member,
                        this.vm.session,
                        collections
                    );
                    // Total cotisé complet (instantané serveur si l'historique local est partiel) : base du formulaire
                    // de part société et plafond de la saisie. Distinct du disponible (net après part société).
                    this.regularContribution = status.regularContribution ?? this.regularContribution;
                    if (reconcileWithServerBalance(status, this.vm.member, collections)) {
                        // Collectes annulées par le serveur encore en cache : le solde du serveur fait foi.
                        this.flow('solde du membre : historique local périmé, solde du serveur retenu', {
                            memberId: this.memberId,
                            localTotal: this.vm.totalBudget,
                            serverTotal: this.vm.member.totalContribution,
                            available: status.availableBudget
                        });
                        this.vm.totalBudget = status.totalCollected;
                        this.regularContribution = status.regularContribution ?? this.regularContribution;
                    }
                    this.vm.societyShare = status.societyShare;
                    this.vm.availableBudget = status.availableBudget;
                    this.systemSocietyShare = this.vm.member.societyShareComputed
                        ?? status.computedSocietyShare ?? status.societyShare;
                    const estimated = await this.tontineCalculationService.projectBalance(
                        this.vm.member,
                        this.vm.session,
                        societyShareIncreaseOf(status)
                    );
                    // Plafond du panier : jamais sous le solde déjà disponible (cotisations au-delà de l'estimation).
                    this.vm.projectedBudget = Math.max(estimated, status.availableBudget);
                    this.vm.allocationVersion = status.version;
                    this.vm.isOfflineEstimate = status.isOfflineEstimate;
                    this.vm.isExactBudget = status.isExact && !status.isOfflineEstimate;
                    this.flow('solde du membre calculé', {
                        memberId: this.memberId,
                        sessionStatus: this.vm.session.status,
                        available: this.vm.availableBudget,
                        projected: this.vm.projectedBudget,
                        societyShare: this.vm.societyShare,
                        offlineEstimate: this.vm.isOfflineEstimate,
                        societyShareLocked: this.vm.member.societyShareLocked ?? null,
                        serverTotal: this.vm.member.totalContribution ?? null,
                        serverSocietyShare: this.vm.member.societyShare ?? null,
                        serverAvailable: this.vm.member.availableContribution ?? null,
                        localTotal: collections.reduce((sum, c) => sum + (c.amount || 0), 0),
                        pendingSocietyShare: this.hasPendingSocietyShare,
                        societyShareInput: this.societyShareInput?.amount ?? null
                    });
                } else {
                    this.vm.availableBudget = this.vm.totalBudget;
                    this.vm.isExactBudget = false;
                }

                this.updateBudgetCalculations();
            }
        } catch (error) {
            console.error('Error loading member:', error);
            this.flowError('solde du membre : chargement impossible', error, { memberId: this.memberId });
        }
    }

    /** Réajustement possible : membre chargé, non livré, session non terminée, avec des collectes régulières. */
    canAdjustSocietyShare(): boolean {
        const member = this.vm.member;
        if (!member || !this.vm.session) {
            return false;
        }
        if (String(member.deliveryStatus || '').toUpperCase() === 'DELIVERED') {
            return false;
        }
        if (String(this.vm.session.status || '').toUpperCase() === 'ENDED') {
            return false;
        }
        if (societyShareModeOf(this.vm.session) === 'DISABLED') {
            return false;
        }
        return this.regularContribution > 0;
    }

    /**
     * Session en mode obligatoire : la part société réelle est saisie avant la commande ou la livraison
     * directe, sauf si elle est déjà validée, corrigée ou saisie (en attente d'envoi ou sur cet écran).
     */
    societyShareStepRequired(): boolean {
        const member = this.vm.member;
        if (!member || societyShareModeOf(this.vm.session) !== 'MANDATORY' || !this.canAdjustSocietyShare()) {
            return false;
        }
        if (this.societyShareInput || this.hasPendingSocietyShare || member.societyShareLocked) {
            return false;
        }
        return (member.societyShareStatus || 'AUTO') === 'AUTO';
    }

    /** Ouvre l'étape obligatoire ; sans saisie, l'écran se ferme. Renvoie false si l'étape n'est pas faite. */
    private async ensureMandatorySocietyShare(): Promise<boolean> {
        if (!this.vm.session) {
            try {
                const session = await firstValueFrom(this.store.select(selectTontineSession).pipe(take(1)));
                if (session) {
                    this.vm.session = session;
                }
            } catch {
                // Session pas encore chargée : le serveur contrôle aussi l'étape.
            }
        }
        const required = this.societyShareStepRequired();
        this.flow('part société obligatoire ?', { required, sessionStatus: this.vm.session?.status });
        if (!required) {
            return true;
        }
        const done = await this.adjustSocietyShare(true);
        this.flow('part société obligatoire : étape terminée', { done });
        if (!done) {
            this.flow('retour arrière : part société non saisie');
            await this.feedback.warning(
                'Le réajustement de la part société est obligatoire pour cette session avant la commande ou la livraison directe.',
                { title: 'Part société obligatoire' }
            );
            this.navCtrl.back();
            return false;
        }
        return true;
    }

    /**
     * Part société réelle saisie pendant la commande : le solde et le plafond sont recalculés tout de suite,
     * et la part part avec la commande (même requête) pour être appliquée avant le contrôle du plafond.
     */
    async adjustSocietyShare(mandatory = false): Promise<boolean> {
        this.flow('part société : ouverture', { mandatory, canAdjust: this.canAdjustSocietyShare() });
        if (!this.canAdjustSocietyShare() || !this.vm.member) {
            this.flow('part société : réajustement impossible', {
                hasMember: !!this.vm.member,
                regularContribution: this.regularContribution
            });
            return false;
        }
        if (this.vm.member.societyShareLocked) {
            this.flow('part société : verrouillée par le chef de recouvrement');
            await this.feedback.warning(
                'Le chef de recouvrement a déjà validé la part société de ce membre : elle ne peut plus être modifiée ici.',
                { title: 'Part société validée' }
            );
            return false;
        }
        const client = this.vm.client;
        const input = await openSocietyShareForm(this.modalCtrl, {
            clientName: client?.fullName || [client?.firstname, client?.lastname].filter(Boolean).join(' ') || undefined,
            regularContribution: this.regularContribution,
            systemSocietyShare: this.systemSocietyShare,
            currentSocietyShare: this.vm.societyShare,
            currentAvailable: this.vm.availableBudget,
            mandatory,
            submitLabel: mandatory ? 'Enregistrer et continuer' : 'Enregistrer'
        });
        if (!input) {
            this.flow('part société : formulaire fermé sans saisie', { mandatory });
            return false;
        }
        this.flow('part société : saisie validée', { amount: input.amount, reference: this.societyShareReference });
        this.societyShareInput = input;
        await this.loadMemberData();
        await this.feedback.success(
            `Part société prise en compte. Nouveau solde disponible : ${Math.round(this.vm.availableBudget).toLocaleString('fr-FR')} FCFA. `
            + 'Elle sera enregistrée avec la commande ou la livraison.',
            { title: 'Part société' }
        );
        return true;
    }

    loadCatalogue() {
        this.store.dispatch(ArticleActions.loadFirstPageCatalogueArticles({
            pageSize: 20,
            filters: { searchQuery: this.currentSearchQuery }
        }));
    }

    loadStocks() {
        if (!this.vm.session || !this.commercialUsername) {
            return;
        }

        this.store.dispatch(TontineActions.loadFirstPageTontineStocks({
            sessionId: this.vm.session.id,
            filters: {
                searchQuery: this.currentSearchQuery
            }
        }));
        void this.loadReservations();
    }

    loadMoreArticles(event: any) {
        if (this.isCatalogueMode) {
            this.completeInfiniteScroll(event, selectCatalogueHasMore, () => {
                this.store.dispatch(ArticleActions.loadNextPageCatalogueArticles({
                    filters: { searchQuery: this.currentSearchQuery }
                }));
            });
            return;
        }

        if (!this.vm.session) {
            event.target.complete();
            return;
        }

        this.completeInfiniteScroll(event, selectTontineStockPaginationHasMore, () => {
            this.store.dispatch(TontineActions.loadNextPageTontineStocks({
                sessionId: this.vm.session!.id,
                filters: { searchQuery: this.currentSearchQuery }
            }));
        });
    }

    private completeInfiniteScroll(
        event: any,
        hasMoreSelector: MemoizedSelector<object, boolean, any>,
        loadNext: () => void
    ): void {
        this.store.select(hasMoreSelector)
            .pipe(take(1))
            .subscribe(hasMore => {
                if (hasMore) {
                    loadNext();
                } else {
                    event.target.disabled = true;
                }
                setTimeout(() => event.target.complete(), 500);
            });
    }

    onSearch(event: any) {
        const raw = event?.detail?.value ?? event?.target?.value ?? '';
        this.currentSearchQuery = String(raw).toLowerCase();
        if (this.isCatalogueMode) {
            this.loadCatalogue();
        } else {
            this.loadStocks();
        }
    }

    warehouseLabel(article: Article): string {
        return warehouseStockLabel(article.warehouseAvailableQuantity, article.warehouseStockAt);
    }

    catalogueUnitPrice(article: Article): number {
        return this.gridUnitPrices.get(String(article.id)) ?? 0;
    }

    stockUnitPrice(stock: TontineStock): number {
        return this.gridUnitPrices.get(String(stock.articleId)) ?? 0;
    }

    private gridUnitPrices = new Map<string, number>();
    private gridRows = new Map<string, TontineArticlePriceRow>();

    /** Le panier affiche le prix que le serveur enregistrera : la grille tontine, pas le prix crédit du catalogue. */
    private applyGridToOffers(articleId: string): void {
        const row = this.gridRows?.get(articleId);
        const offers = this.offersByArticle.get(articleId);
        if (!row || !offers) {
            return;
        }
        for (const offer of offers) {
            const price = offer.mode === 'UNIT'
                ? Number(row.unitPrice) || null
                : tontineGridPackPrice(row, offer.mode, offer.unitsPerPack);
            if (price) {
                offer.salePrice = price;
            }
        }
    }

    private async loadPriceGrid(): Promise<void> {
        if (!this.priceGrid) {
            this.priceGridReady = false;
            this.priceGridNotice = 'La grille de prix tontine est indisponible.';
            await this.showError(this.priceGridNotice);
            return;
        }
        try {
            const status = await this.priceGrid.refreshFromServerIfOnline();
            const hasPrices = await this.priceGrid.hasLocalPrices();
            this.priceGridReady = hasPrices;
            if (!hasPrices) {
                this.priceGridNotice = 'Aucun prix tontine n’est disponible pour cette agence.';
                await this.showError(this.priceGridNotice);
                return;
            }
            this.priceGridNotice = status === 'cached'
                ? 'Prix tontine hors ligne : dernière grille enregistrée.'
                : null;
            await this.refreshDisplayedGridPrices();
        } catch (error) {
            this.priceGridReady = false;
            this.priceGridNotice = 'La grille de prix tontine est indisponible. Reconnectez-vous pour la charger.';
            this.flowError('grille de prix tontine : chargement impossible', error);
            console.error('Tontine price grid refresh failed:', error);
            await this.showError(this.priceGridNotice);
        }
    }

    private async refreshDisplayedGridPrices(): Promise<void> {
        const articles = await firstValueFrom(this.store.select(selectCatalogueArticles).pipe(take(1)));
        const stocks = await firstValueFrom(this.store.select(selectPaginatedTontineStocks).pipe(take(1)));
        await this.hydrateGridPrices((articles || []).map(article => article.id));
        await this.hydrateGridPrices((stocks || []).map(stock => stock.articleId));
    }

    private async hydrateGridPrices(articleIds: Array<string | number | undefined>): Promise<void> {
        if (!this.priceGrid) {
            return;
        }
        for (const articleId of articleIds) {
            if (articleId == null) {
                continue;
            }
            const price = await this.priceGrid.unitPriceFor(articleId);
            if (price && price > 0) {
                this.gridUnitPrices.set(String(articleId), price);
            }
            const row = await this.priceGrid.rowFor(articleId);
            if (row) {
                this.gridRows.set(String(articleId), row);
                this.applyGridToOffers(String(articleId));
            }
        }
    }

    private requireGridPrice(articleId: string | number): number | null {
        const price = this.gridUnitPrices.get(String(articleId));
        return price && price > 0 ? price : null;
    }

    getQuantity(cartKey: string): number {
        return this.cart.get(cartKey) || 0;
    }

    increaseCatalogueQuantity(article: Article) {
        const gridPrice = this.requireGridPrice(article.id);
        if (!gridPrice) {
            void this.showError('Prix tontine indisponible pour cet article.');
            return;
        }
        this.ensureOffers(String(article.id), gridPrice);
        const offer = this.selectedOffer(String(article.id), article.id, gridPrice);
        this.bumpCartQuantity(article.id, {
            price: offer.salePrice || gridPrice,
            name: article.commercialName || article.name || 'Article',
            maxQty: Math.floor(CATALOGUE_MAX_UNITS / (offer.unitsPerPack || 1)),
            articleId: article.id,
            salePackMode: offer.mode,
            unitsPerPack: offer.unitsPerPack,
            packLabel: offer.label
        });
    }

    decreaseCatalogueQuantity(article: Article) {
        this.decreaseCartQuantity(article.id);
    }

    increaseQuantity(stock: TontineStock) {
        const gridPrice = this.requireGridPrice(stock.articleId);
        if (!gridPrice) {
            void this.showError('Prix tontine indisponible pour cet article.');
            return;
        }
        this.ensureOffers(String(stock.articleId), gridPrice);
        const offer = this.selectedOffer(String(stock.articleId), stock.id, gridPrice);
        const units = offer.unitsPerPack || 1;
        this.bumpCartQuantity(stock.id, {
            price: offer.salePrice || gridPrice,
            name: stock.articleName || 'Article',
            maxQty: Math.floor(stock.availableQuantity / units),
            articleId: stock.articleId,
            stockId: stock.id,
            salePackMode: offer.mode,
            unitsPerPack: units,
            packLabel: offer.label
        }, Math.floor(stock.availableQuantity / units));
    }

    offersFor(articleId: string, fallbackPrice: number) {
        this.ensureOffers(articleId, fallbackPrice);
        return this.offersByArticle.get(articleId) || [];
    }

    /** Valeur `mode:unitsPerPack` de l'offre active pour une ligne (défaut : première offre, l'unité). */
    selectedOfferValue(cartKey: string, articleId: string, fallbackPrice: number): string {
        const offer = this.selectedOffer(articleId, cartKey, fallbackPrice);
        return `${offer.mode}:${offer.unitsPerPack}`;
    }

    offerValue(offer: { mode: string; unitsPerPack: number }): string {
        return `${offer.mode}:${offer.unitsPerPack}`;
    }

    /**
     * Change l'offre d'une ligne. Si la ligne est déjà dans le panier, son prix, son conditionnement
     * et sa quantité maximale sont recalculés : le panier reflète toujours l'offre choisie.
     */
    onOfferChange(articleId: string, cartKey: string, raw: string, fallbackPrice: number, name: string, maxQty: number, stockId?: string): void {
        const offer = (this.offersByArticle.get(articleId) || []).find(item => this.offerValue(item) === raw);
        if (!offer) {
            return;
        }
        this.offerSelection.set(cartKey, raw);
        const units = offer.unitsPerPack || 1;
        const maxPacks = Math.floor(maxQty / units);
        const qty = this.getQuantity(cartKey);
        if (qty > 0) {
            this.cartDetails.set(cartKey, {
                price: offer.salePrice || fallbackPrice,
                name,
                maxQty: maxPacks,
                articleId,
                stockId,
                salePackMode: offer.mode || 'UNIT',
                unitsPerPack: units,
                packLabel: offer.label
            });
            if (qty > maxPacks) {
                if (maxPacks > 0) {
                    this.cart.set(cartKey, maxPacks);
                } else {
                    this.cart.delete(cartKey);
                    this.cartDetails.delete(cartKey);
                }
            }
        }
        this.updateBudgetCalculations();
    }

    private selectedOffer(articleId: string, cartKey: string, fallbackPrice: number) {
        const offers = this.offersByArticle.get(articleId);
        const chosen = this.offerSelection.get(cartKey);
        const match = chosen ? offers?.find(item => this.offerValue(item) === chosen) : undefined;
        return match || offers?.[0] || { mode: 'UNIT', label: 'Unité', unitsPerPack: 1, salePrice: fallbackPrice };
    }

    private ensureOffers(articleId: string, fallbackPrice: number): void {
        if (!articleId || this.offersByArticle.has(articleId)) {
            return;
        }
        this.offersByArticle.set(articleId, [{ mode: 'UNIT', label: 'Unité', unitsPerPack: 1, salePrice: fallbackPrice }]);
        void this.articleRepository.findByIds([articleId]).then(rows => {
            const article = rows[0] as any;
            if (!article) {
                return;
            }
            const packs = typeof article.salePacksJson === 'string'
                ? JSON.parse(article.salePacksJson || '[]')
                : article.salePacks;
            const local = saleOffersFromArticle({ ...article, salePacks: packs }, fallbackPrice)
                .map(offer => offer.mode === 'UNIT' ? { ...offer, salePrice: fallbackPrice } : offer);
            this.offersByArticle.set(articleId, local);
            this.applyGridToOffers(articleId);
            this.articleService.getSaleOffers(articleId, 'TONTINE', this.commercialUsername || undefined).subscribe(offers => {
                if (offers?.length) {
                    this.offersByArticle.set(articleId, overlayServerPrices(local, offers));
                    this.applyGridToOffers(articleId);
                }
            });
        });
    }

    decreaseQuantity(stock: TontineStock) {
        this.decreaseCartQuantity(stock.id);
    }

    private bumpCartQuantity(cartKey: string, details: CartLineDetails, maxQty?: number): void {
        this.cartDetails.set(cartKey, details);
        const currentQty = this.getQuantity(cartKey);
        if (maxQty !== undefined && currentQty >= maxQty) {
            return;
        }
        this.cart.set(cartKey, currentQty + 1);
        this.updateBudgetCalculations();
    }

    /** Panier : fenêtre qui liste tous les articles choisis avec leur quantité. */
    cartOpen = false;

    get cartLines(): Array<{ key: string; name: string; offer: string; quantity: number; unitPrice: number; total: number; canIncrease: boolean }> {
        const lines: Array<{ key: string; name: string; offer: string; quantity: number; unitPrice: number; total: number; canIncrease: boolean }> = [];
        this.cart.forEach((quantity, key) => {
            const details = this.cartDetails.get(key);
            if (!details || quantity <= 0) {
                return;
            }
            const isPack = !!details.salePackMode && details.salePackMode !== 'UNIT';
            lines.push({
                key,
                name: details.name,
                offer: isPack ? (details.packLabel || 'Pack') : '',
                quantity,
                unitPrice: details.price,
                total: details.price * quantity,
                canIncrease: quantity < details.maxQty
            });
        });
        return lines;
    }

    openCart(): void {
        this.cartOpen = true;
    }

    closeCart(): void {
        this.cartOpen = false;
    }

    increaseCartLine(key: string): void {
        const details = this.cartDetails.get(key);
        if (details) {
            this.bumpCartQuantity(key, details, details.maxQty);
        }
    }

    decreaseCartLine(key: string): void {
        this.decreaseCartQuantity(key);
        if (this.cart.size === 0) {
            this.cartOpen = false;
        }
    }

    removeCartLine(key: string): void {
        this.cart.delete(key);
        this.cartDetails.delete(key);
        this.updateBudgetCalculations();
        if (this.cart.size === 0) {
            this.cartOpen = false;
        }
    }

    private decreaseCartQuantity(cartKey: string): void {
        const currentQty = this.getQuantity(cartKey);
        if (currentQty <= 0) {
            return;
        }
        const newQty = currentQty - 1;
        if (newQty === 0) {
            this.cart.delete(cartKey);
            this.cartDetails.delete(cartKey);
        } else {
            this.cart.set(cartKey, newQty);
        }
        this.updateBudgetCalculations();
    }

    updateBudgetCalculations() {
        let used = 0;
        let count = 0;

        this.cart.forEach((qty, cartKey) => {
            const details = this.cartDetails.get(cartKey);
            if (details) {
                used += details.price * qty;
                count += qty;
            }
        });

        this.vm.usedBudget = used;
        this.vm.remainingBudget = this.vm.projectedBudget - used;
        this.vm.selectedCount = count;
    }

    private packPrices: PackPriceRow[] = [];

    /** V2-K5 : ce qui sera rendu en espèces ou porté au compte client ; null en formule libre. */
    get packHandover(): PackHandover | null {
        if (this.cashGap < 0) return null;
        return packHandover(this.vm.availableBudget, this.vm.usedBudget,
            parseMemberPacks(this.vm.member as { packsJson?: string | null } | null), this.packPrices);
    }

    get cashGap(): number {
        return this.vm.availableBudget - this.vm.usedBudget;
    }

    exceedsProjected(): boolean {
        return this.vm.usedBudget > this.vm.projectedBudget + 0.001;
    }

    async validateDelivery() {
        if (this.vm.selectedCount === 0) {
            return;
        }
        if (this.exceedsProjected()) {
            await this.feedback.error(tontineCeilingExceededMessage(this.vm.usedBudget, this.vm.projectedBudget), {
                title: 'Plafond dépassé'
            });
            return;
        }

        if (this.commercialUsername && this.memberId) {
            const hasExistingDelivery = await this.checkExistingDelivery();
            if (hasExistingDelivery) {
                const alert = await this.alertCtrl.create({
                    header: 'Livraison déjà effectuée',
                    message: 'Ce membre a déjà une livraison enregistrée. L\'opération est bloquée.',
                    buttons: [
                        {
                            text: 'OK',
                            handler: () => {
                                this.navigateToTontineDashboard();
                            }
                        }
                    ]
                });
                await alert.present();
                return;
            }
        }

        const sessionStatus = this.vm.session?.status;
        const orderAllowed = canCreateTontineOrder(sessionStatus);
        const directAllowed = this.isDirectDeliveryAllowed();

        const sheet = await this.actionSheetCtrl.create({
            header: 'Type d\'opération',
            subHeader: `Total: ${this.vm.usedBudget.toLocaleString('fr-FR')} FCFA — Restant: ${this.vm.remainingBudget.toLocaleString('fr-FR')} FCFA`,
            cssClass: 'elyk-action-sheet',
            buttons: [
                {
                    text: orderAllowed ? 'Commande' : 'Commande (session terminée)',
                    icon: 'document-text-outline',
                    cssClass: orderAllowed
                        ? 'e2e-tontine-delivery-mode-order'
                        : 'e2e-tontine-delivery-mode-order elyk-action-disabled',
                    handler: () => {
                        if (!orderAllowed) {
                            void this.showSessionGateMessage('ORDER');
                            return false;
                        }
                        void this.confirmAndProcess('ORDER');
                        return true;
                    }
                },
                {
                    text: directAllowed
                        ? 'Livraison directe'
                        : (canPhysicallyDeliverTontine(sessionStatus)
                            ? 'Livraison directe (choisir le stock tontine)'
                            : 'Livraison directe (après clôture)'),
                    icon: 'cube-outline',
                    cssClass: directAllowed
                        ? 'e2e-tontine-delivery-mode-direct'
                        : 'e2e-tontine-delivery-mode-direct elyk-action-disabled',
                    handler: () => {
                        if (!directAllowed) {
                            void this.showSessionGateMessage('DIRECT');
                            return false;
                        }
                        void this.confirmAndProcess('DIRECT');
                        return true;
                    }
                },
                {
                    text: 'Annuler',
                    icon: 'close',
                    role: 'cancel'
                }
            ]
        });
        await sheet.present();
    }

    /** Remise directe : session clôturée et articles pris dans le stock tontine (jamais le catalogue). */
    private isDirectDeliveryAllowed(): boolean {
        return canPhysicallyDeliverTontine(this.vm.session?.status) && !this.isCatalogueMode;
    }

    private async showSessionGateMessage(mode: TontineDeliveryCreationMode): Promise<void> {
        this.flow('action refusée par la session', { mode, sessionStatus: this.vm.session?.status });
        let message: string;
        if (mode === 'ORDER') {
            message = 'La commande n\'est plus possible : la session de tontine est terminée.';
        } else if (canPhysicallyDeliverTontine(this.vm.session?.status)) {
            message = 'Pour une livraison directe, choisissez « Stock tontine » comme source des articles.';
        } else {
            message = 'La livraison directe n\'est possible qu\'une fois la session de tontine clôturée.';
        }
        const alert = await this.alertCtrl.create({
            header: 'Action indisponible',
            message,
            buttons: ['OK']
        });
        await alert.present();
    }

    /** Date de livraison prévue d'une commande (AAAA-MM-JJ), choisie sur la page ou à la confirmation. */
    plannedDeliveryDate: string | null = null;

    /** Le champ date n'a de sens que tant qu'une commande est possible (session non terminée). */
    get orderPossible(): boolean {
        return canCreateTontineOrder(this.vm.session?.status);
    }

    private async confirmAndProcess(mode: TontineDeliveryCreationMode): Promise<void> {
        this.flow('validation du panier', {
            mode,
            lines: this.cart.size,
            total: this.vm.usedBudget,
            sessionStatus: this.vm.session?.status
        });
        if (!(await this.ensureMandatorySocietyShare())) {
            return;
        }
        const isOrder = mode === 'ORDER';
        if (isOrder && !canCreateTontineOrder(this.vm.session?.status)) {
            await this.showSessionGateMessage('ORDER');
            return;
        }
        if (!isOrder && !this.isDirectDeliveryAllowed()) {
            await this.showSessionGateMessage('DIRECT');
            return;
        }

        if (isOrder) {
            // Commande : fenêtre de confirmation avec la date de livraison prévue (facultative),
            // préremplie avec celle déjà choisie sur la page.
            const modal = await this.modalCtrl.create({
                component: TontineOrderConfirmModalComponent,
                componentProps: { total: this.vm.usedBudget, plannedDeliveryDate: this.plannedDeliveryDate },
                initialBreakpoint: 0.75,
                breakpoints: [0, 0.75, 1],
                handle: false
            });
            await modal.present();
            const { data, role } = await modal.onDidDismiss<TontineOrderConfirmResult>();
            this.flow('confirmation de la commande', { role, plannedDeliveryDate: data?.plannedDeliveryDate ?? null });
            if (role !== 'confirm') {
                return;
            }
            this.plannedDeliveryDate = normalizePlannedDate(data?.plannedDeliveryDate);
            void this.processDelivery(mode);
            return;
        }

        const alert = await this.alertCtrl.create({
            header: 'Confirmer la livraison',
            message: `Total: ${this.vm.usedBudget.toLocaleString('fr-FR')} FCFA\nRestant: ${this.vm.remainingBudget.toLocaleString('fr-FR')} FCFA\n\nConfirmez-vous la livraison directe ?`,
            buttons: [
                { text: 'Annuler', role: 'cancel' },
                {
                    text: 'Confirmer',
                    handler: () => {
                        this.plannedDeliveryDate = null;
                        void this.processDelivery(mode);
                    }
                }
            ]
        });
        await alert.present();
    }

    /** Date choisie sur le formulaire (champ de la page), conservée jusqu'à l'enregistrement. */
    onPlannedDateChange(value: string | null): void {
        this.plannedDeliveryDate = normalizePlannedDate(value);
    }

    /**
     * Mode hybride : contrôle la session sur le serveur quand il répond, avant les règles de session.
     * Hors ligne, la session locale reste la référence. `notifyStore` n'est utilisé qu'à l'entrée sur la page,
     * pour ne pas relancer la source des articles pendant un enregistrement.
     * L'écran n'est touché que si le statut a réellement changé sur le serveur : sinon la source des articles
     * et le panier en cours restent tels quels.
     */
    private async refreshSessionForGate(notifyStore = false): Promise<void> {
        const before = await firstValueFrom(this.tontineService.getSession());
        const refreshed = await this.tontineService.refreshSessionFromServerIfOnline();
        if (!refreshed) {
            return;
        }
        const fresh = await firstValueFrom(this.tontineService.getSession());
        if (!fresh) {
            return;
        }
        if (before && normalizeTontineStatus(before.status) === normalizeTontineStatus(fresh.status)) {
            return;
        }
        this.vm.session = fresh;
        if (notifyStore) {
            this.store.dispatch(TontineActions.loadTontineSessionSuccess({ session: fresh }));
        }
    }

    async processDelivery(mode: TontineDeliveryCreationMode = 'DIRECT', forceOffline = false) {
        const loading = await this.loadingCtrl.create({ message: 'Enregistrement...' });
        const isOrder = mode === 'ORDER';
        const startedAt = Date.now();
        this.flow('enregistrement : début', {
            mode,
            forceOffline,
            lines: this.cart.size,
            total: this.vm.usedBudget,
            projected: this.vm.projectedBudget,
            available: this.vm.availableBudget,
            sessionStatus: this.vm.session?.status
        });
        if (!forceOffline) {
            await this.refreshSessionForGate();
            this.flow('enregistrement : session relue', { sessionStatus: this.vm.session?.status });
        }

        if (isOrder && !canCreateTontineOrder(this.vm.session?.status)) {
            await this.showSessionGateMessage('ORDER');
            return;
        }
        if (!isOrder && !this.isDirectDeliveryAllowed()) {
            await this.showSessionGateMessage('DIRECT');
            return;
        }
        if (this.societyShareStepRequired()) {
            await this.feedback.warning(
                'Réajustez d\'abord la part société de ce membre : c\'est obligatoire pour cette session.',
                { title: 'Part société obligatoire' }
            );
            return;
        }
        if (this.exceedsProjected()) {
            this.flow('enregistrement refusé : plafond dépassé', { total: this.vm.usedBudget, projected: this.vm.projectedBudget });
            await this.feedback.error(tontineCeilingExceededMessage(this.vm.usedBudget, this.vm.projectedBudget), {
                title: 'Plafond dépassé'
            });
            return;
        }
        if (!isOrder && this.cashGap < -0.001) {
            this.flow('enregistrement refusé : solde insuffisant', { cashGap: this.cashGap });
            await this.promptBalanceShortfall();
            return;
        }

        try {
            const deliveryId = this.generateUuid();
            const items: TontineDeliveryItem[] = [];
            const stockUpdates: Array<{ stockId: string, quantity: number }> = [];
            const nowIso = new Date().toISOString();

            this.cart.forEach((qty, cartKey) => {
                const details = this.cartDetails.get(cartKey);
                if (details) {
                    const units = details.unitsPerPack || 1;
                    const unitQuantity = qty * units;
                    items.push({
                        id: this.generateUuid(),
                        tontineDeliveryId: deliveryId,
                        articleId: details.articleId,
                        quantity: unitQuantity,
                        unitPrice: details.price,
                        totalPrice: details.price * qty,
                        articleName: details.name,
                        salePackMode: details.salePackMode || 'UNIT',
                        packCount: qty,
                        unitsPerPack: units,
                        packLabel: details.packLabel
                    });

                    if (!isOrder && details.stockId) {
                        stockUpdates.push({ stockId: details.stockId, quantity: unitQuantity });
                    }
                }
            });

            await this.dailyConsentGuard.requireDailyConsent();
            this.flow('enregistrement : consentement du jour OK', { items: items.length });
            await loading.present();

            const delivery: TontineDelivery = {
                id: deliveryId,
                reference: this.pendingOrderReference || generateTontineDeliveryReference(),
                authenticityCode: generateTontineAuthenticityCode(),
                tontineMemberId: this.memberId!,
                commercialUsername: this.commercialUsername!,
                requestDate: nowIso,
                deliveryDate: nowIso,
                status: isOrder ? 'PENDING' : 'DELIVERED',
                plannedDeliveryDate: isOrder ? this.plannedDeliveryDate : null,
                totalAmount: this.vm.usedBudget,
                items: items,
                isLocal: true,
                isSync: false,
                needsDeliverSync: false,
                operationConsentCode: this.dailyConsentState.getActiveConsentCode() ?? undefined,
                declaredSocietyShare: this.societyShareInput?.amount ?? null,
                societyShareReference: this.societyShareInput ? this.societyShareReference : null,
                societyShareComment: this.societyShareInput?.comment ?? null
            };

            const savedDelivery = await this.tontineWriteService.createDelivery({
                delivery,
                items,
                stockUpdates: isOrder ? [] : stockUpdates,
                member: this.vm.member!
            }, forceOffline);

            this.flow('enregistrement : terminé', {
                mode,
                id: savedDelivery.id,
                status: savedDelivery.status,
                isSync: savedDelivery.isSync === true,
                total: savedDelivery.totalAmount,
                ms: Date.now() - startedAt
            });
            if (this.societyShareInput && this.societyShareService && this.vm.member) {
                // Le téléphone garde la part saisie (fiche membre, plafond) ; le serveur la confirme à la synchro.
                try {
                    await this.societyShareService.applyLocally(this.vm.member, this.vm.session);
                } catch (error) {
                    console.error('Part société non appliquée localement', error);
                }
            }

            await loading.dismiss();

            if (isOrder) {
                if (savedDelivery.mergedIntoExisting) {
                    await this.feedback.success(
                        `Une commande était déjà enregistrée pour ce membre sur un autre appareil (réf. ${savedDelivery.reference || '—'}). Vos articles y ont été ajoutés : total ${savedDelivery.totalAmount.toLocaleString('fr-FR')} FCFA.`,
                        { title: 'Commande complétée' });
                }
                try {
                    await this.presentOrderReceipt(savedDelivery, savedDelivery.mergedIntoExisting
                        ? (savedDelivery.items || items)
                        : items);
                } catch (printError) {
                    console.error('Error opening tontine order receipt:', printError);
                }
                this.navigateToTontineDashboard();
                return;
            }

            const receiptData: PrintableTontineDelivery = {
                packLabel: (this.vm.member as { packName?: string | null } | undefined)?.packName ?? null,
                packLines: packReceiptLines(this.packHandover),
                delivery: {
                    id: savedDelivery.id,
                    requestDate: savedDelivery.requestDate,
                    deliveryDate: savedDelivery.deliveryDate,
                    totalAmount: savedDelivery.totalAmount
                },
                items: items.map(item => ({
                    articleName: item.salePackMode && item.salePackMode !== 'UNIT'
                        ? `${item.articleName || 'Article'} — ${item.packCount} × ${item.packLabel || 'Pack'}`
                        : (item.articleName || 'Article'),
                    quantity: item.salePackMode && item.salePackMode !== 'UNIT' ? (item.packCount || item.quantity) : item.quantity,
                    unitPrice: item.unitPrice,
                    totalPrice: item.totalPrice
                })),
                client: {
                    fullName: this.vm.client?.fullName || ((this.vm.client?.firstname || '') + ' ' + (this.vm.client?.lastname || '')).trim() || 'Client',
                    phone: this.vm.client?.phone
                },
                session: {
                    year: this.vm.session!.year
                },
                commercial: {
                    name: this.commercialUsername || 'Commercial'
                },
                totalBudget: this.vm.availableBudget,
                // Remise : solde net moins la livraison (le restant prévisionnel ne vaut que pour une commande).
                remainingBudget: Math.max(0, this.vm.availableBudget - savedDelivery.totalAmount)
            };

            const modal = await this.modalCtrl.create({
                component: TontineDeliveryReceiptModalComponent,
                componentProps: {
                    data: receiptData
                }
            });

            await modal.present();
            await modal.onDidDismiss();
            this.navigateToTontineDashboard();

        } catch (error) {
            console.error('Error processing delivery:', error);
            this.flowError('enregistrement : ÉCHEC', error, {
                mode,
                kind: error instanceof OnlineWriteError ? error.kind : 'inattendue',
                status: error instanceof OnlineWriteError ? error.status : undefined,
                ms: Date.now() - startedAt
            });
            if (await this.loadingCtrl.getTop()) {
                await loading.dismiss();
            }

            if (error instanceof OnlineWriteError && error.isServerConflict) {
                // Autre téléphone sur le même compte : le serveur a déjà une commande ou une livraison.
                await this.showDuplicateRefusal(error.message);
                return;
            }

            if (error instanceof OnlineWriteError && error.kind === WriteErrorKind.BUSINESS) {
                if (this.isRealBalanceShortfallMessage(error.message)) {
                    await this.promptBalanceShortfall(error.message);
                    return;
                }
                // Refus du serveur (plafond, session, article…) : rien n'est enregistré, pas même hors ligne,
                // sinon la synchronisation serait refusée de la même façon et la saisie resterait bloquée.
                await this.feedback.error(error, { title: mode === 'ORDER' ? 'Commande refusée' : 'Livraison refusée' });
                return;
            }

            await this.feedback.error(error, {
                title: 'Enregistrement impossible',
                fallback: 'L\'enregistrement a échoué. Rien n\'a été enregistré : réessayez.'
            });
        }
    }

    private isRealBalanceShortfallMessage(message?: string | null): boolean {
        const text = String(message || '').toLowerCase();
        // Message serveur de remise : « Le solde net cotisé (…) ne couvre pas la commande (…) : il manque … ».
        return text.includes('ne couvre pas') && (text.includes('solde') || text.includes('complétez'));
    }

    /** Remise impossible faute de solde : proposer Compléter le solde ou rester pour modifier le panier. */
    private async promptBalanceShortfall(serverMessage?: string): Promise<void> {
        const gap = Math.max(0, Math.abs(this.cashGap));
        const alert = await this.alertCtrl.create({
            header: 'Solde insuffisant',
            message: serverMessage
                || `Le solde réel ne couvre pas le panier. Il manque ${gap.toLocaleString('fr-FR')} FCFA. Complétez le solde ou réduisez les articles.`,
            cssClass: 'elyk-alert',
            buttons: [
                { text: 'Modifier le panier', role: 'cancel' },
                {
                    text: 'Compléter le solde',
                    handler: () => {
                        this.navigateToCollection();
                    }
                }
            ]
        });
        await alert.present();
    }

    private async presentOrderReceipt(delivery: TontineDelivery, items: TontineDeliveryItem[]): Promise<void> {
        const clientName = this.vm.client?.fullName
            || `${this.vm.client?.firstname || ''} ${this.vm.client?.lastname || ''}`.trim()
            || 'Client';
        const data: PrintableTontineOrder = {
            reference: delivery.reference,
            authenticityCode: delivery.authenticityCode,
            requestDate: delivery.requestDate,
            status: delivery.status,
            totalAmount: delivery.totalAmount,
            clientName,
            clientPhone: this.vm.client?.phone,
            commercialName: this.commercialUsername || 'Commercial',
            netContribution: this.vm.availableBudget,
            packLabel: (this.vm.member as { packName?: string | null } | undefined)?.packName ?? null,
            packLines: packReceiptLines(this.packHandover),
            plannedDeliveryDate: delivery.plannedDeliveryDate ?? null,
            items: items.map(item => ({
                articleName: item.salePackMode && item.salePackMode !== 'UNIT'
                    ? `${item.articleName || 'Article'} — ${item.packLabel || 'Pack'}`
                    : (item.articleName || 'Article'),
                quantity: item.salePackMode && item.salePackMode !== 'UNIT' ? (item.packCount || item.quantity) : item.quantity,
                unitPrice: item.unitPrice,
                totalPrice: item.totalPrice
            }))
        };
        const modal = await this.modalCtrl.create({
            component: TontineOrderReceiptModalComponent,
            componentProps: { data }
        });
        await modal.present();
        await modal.onDidDismiss();
    }

    cancel() {
        if (this.vm.selectedCount > 0) {
            this.alertCtrl.create({
                header: 'Annuler ?',
                message: 'Voulez-vous vraiment annuler ? Les articles sélectionnés seront perdus.',
                buttons: [
                    { text: 'Non', role: 'cancel' },
                    { text: 'Oui', handler: () => this.navCtrl.back() }
                ]
            }).then(a => a.present());
        } else {
            this.navCtrl.back();
        }
    }

    async showHelp() {
        const alert = await this.alertCtrl.create({
            header: 'Aide',
            message: this.isCatalogueMode
                ? 'Choisissez les articles dans le catalogue (sans stock préalable). Validez en « Commande ». La remise se fera après clôture, une fois votre stock tontine alimenté.'
                : 'Choisissez les articles dans votre stock tontine. Validez en « Livraison directe » pour remettre immédiatement les marchandises.',
            buttons: ['OK']
        });
        await alert.present();
    }

    private async showError(message: unknown) {
        await this.feedback.error(message);
    }

    /** Refus serveur d'une seconde saisie : pas d'enregistrement hors ligne proposé. */
    private async showDuplicateRefusal(message: string) {
        await this.feedback.error(message, { title: 'Déjà enregistré sur un autre appareil' });
    }

    async explainOrderReduction(): Promise<void> {
        const alert = await this.alertCtrl.create({
            header: 'Modifier la commande',
            message: `Diminuez les quantités ou retirez des articles jusqu'à ce que le total tienne dans le solde réel (${this.vm.availableBudget.toLocaleString('fr-FR')} FCFA).`,
            buttons: ['OK']
        });
        await alert.present();
    }

    navigateToCollection(): void {
        if (this.memberId) {
            const surplusAmount = this.cashGap < 0 ? Math.abs(this.cashGap) : null;

            if (!this.pendingOrderReference) {
                this.pendingOrderReference = generateTontineDeliveryReference();
            }
            this.navCtrl.navigateForward(['/tontine/collection-recording'], {
                queryParams: {
                    memberId: this.memberId,
                    amount: surplusAmount,
                    returnToDelivery: true,
                    deliveryReference: this.pendingOrderReference
                }
            });
        }
    }

    private navigateToTontineDashboard(): void {
        this.flow('navigation : retour au tableau de bord tontine');
        this.navCtrl.navigateRoot(['/tabs/dashboard']).then(() => {
            setTimeout(() => {
                this.navCtrl.navigateForward(['/tontine/dashboard']);
            }, 100);
        });
    }

    private async checkExistingDelivery(): Promise<boolean> {
        if (!this.memberId || !this.commercialUsername) {
            return false;
        }

        try {
            const existingDeliveries = await this.deliveryRepo.getByMemberAndCommercial(
                this.memberId,
                this.commercialUsername
            );
            return pickMemberTontineDelivery(existingDeliveries, this.vm.member?.deliveryStatus) != null;
        } catch (error) {
            console.error('Erreur lors de la vérification des livraisons existantes:', error);
            return false;
        }
    }

    private generateUuid(): string {
        return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
            const r = Math.random() * 16 | 0;
            const v = c === 'x' ? r : (r & 0x3 | 0x8);
            return v.toString(16);
        });
    }
}
