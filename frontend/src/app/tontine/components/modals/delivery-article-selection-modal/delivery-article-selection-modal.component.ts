import { Component, Inject, OnDestroy, OnInit, ChangeDetectorRef, ViewChild } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatAutocompleteTrigger } from '@angular/material/autocomplete';
import { FormControl } from '@angular/forms';
import { debounceTime, distinctUntilChanged, switchMap, catchError, map, startWith, takeUntil, finalize } from 'rxjs/operators';
import { firstValueFrom, forkJoin, Observable, of, Subject, Subscription } from 'rxjs';
import { TontineStockService } from 'src/app/stock-tontine/services/tontine-stock.service';
import { TontineStock } from 'src/app/stock-tontine/models/tontine-stock.model';
import { TontineArticleReservation, TontineDeliveryService } from '../../../services/tontine-delivery.service';
import { AlertService } from 'src/app/shared/service/alert.service';
import { Article as CatalogArticle, ItemService } from 'src/app/article/service/item.service';
import {
  ApiResponse,
  TontineMember,
  TontineDelivery,
  TontineDeliveryItem,
  TontineSessionStatus,
  TontineSocietyShareAdjustmentMode,
  DeliveryItemDto,
  CreateDeliveryDto,
  AdjustTontineSocietyShareRequest,
  formatCurrency
} from '../../../types/tontine.types';
import {
  AdjustSocietyShareModalComponent,
  AdjustSocietyShareModalResult,
  DeferredSocietyShareDraft
} from '../adjust-society-share-modal/adjust-society-share-modal.component';

interface SaleOffer {
  mode: 'UNIT' | 'WHOLESALE' | 'HALF_WHOLESALE' | 'CUSTOM';
  label: string;
  unitsPerPack: number;
  salePrice: number;
}

/** Ligne du stock tontine du commercial, avec la réservation indicative des commandes en cours. */
export interface StockArticleRow {
  articleId: number;
  articleName: string;
  unitPrice: number;
  available: number;
  reserved: number;
  free: number;
}

interface SelectedArticle {
  article: CatalogArticle;
  quantity: number;
  totalPrice: number;
  offers: SaleOffer[];
  offerKey: string;
  /** Prix utilisé pour la ligne. À l'ouverture d'une commande, c'est le prix déjà enregistré. */
  linePrice?: number;
}

/**
 * Ouverture de la modale, comme sur le mobile :
 * - CREATE : commande (session ouverte ou clôturée) ou livraison directe (session clôturée, stock tontine) ;
 * - EDIT : modification d'une commande pas encore livrée, jusqu'au plafond ;
 * - REDUCE : réduction depuis « Livrer », jusqu'au solde net cotisé.
 */
export type DeliveryEditorMode = 'CREATE' | 'EDIT' | 'REDUCE';

export interface DeliveryEditorData {
  member: TontineMember;
  mode?: DeliveryEditorMode;
  /** Commande à modifier (EDIT, REDUCE). */
  delivery?: TontineDelivery;
  /** Rétrocompatibilité : identifiant seul de la commande à réduire. */
  replaceDeliveryId?: number;
  sessionStatus?: TontineSessionStatus | null;
  /** Mode de réajustement de la session courante (repli si absent sur le membre). */
  societyShareAdjustmentMode?: TontineSocietyShareAdjustmentMode | null;
}

/** Résultat renvoyé à la fiche membre. */
export interface DeliveryEditorResult {
  operation: 'ORDER' | 'DIRECT' | 'EDIT';
  delivery?: TontineDelivery;
}

/** Une ligne à contrôler pour la livraison directe : article et nombre d'unités. */
export interface DirectDeliveryLine {
  articleId: number;
  articleName: string;
  units: number;
}

/** Saisie de part société gardée dans la fenêtre jusqu'à l'enregistrement de la commande. */
export interface SocietyShareDraftInput {
  amount: number;
  comment: string | null;
}

export interface OrderBalanceAfterSocietyShare {
  availableBalance: number;
  projectedBalance: number;
  orderCeiling: number;
}

/** Cotisations hors collectes à la livraison. */
export function regularContributionOf(member: Pick<TontineMember, 'totalContribution' | 'totalDeliveryCollections'>): number {
  return Math.max(0, (member.totalContribution || 0) - (member.totalDeliveryCollections || 0));
}

/**
 * Solde et plafond après une saisie locale de part société (même règle que le mobile) :
 * le disponible suit la part saisie ; le prévisionnel baisse seulement d'une hausse
 * au-dessus de la part du système (une baisse ne le relève pas).
 */
export function orderBalancesAfterSocietyShare(
  member: Pick<TontineMember,
    'availableContribution' | 'societyShare' | 'societyShareComputed' | 'projectedBalance'
    | 'totalContribution' | 'totalDeliveryCollections'>,
  declaredSocietyShare: number | null | undefined
): OrderBalanceAfterSocietyShare {
  const baseAvailable = member.availableContribution ?? 0;
  const baseProjected = member.projectedBalance ?? 0;
  if (declaredSocietyShare == null || !Number.isFinite(Number(declaredSocietyShare))) {
    return {
      availableBalance: baseAvailable,
      projectedBalance: baseProjected,
      orderCeiling: Math.max(baseProjected, baseAvailable)
    };
  }

  const regular = regularContributionOf(member);
  const currentShare = member.societyShare || 0;
  const systemShare = member.societyShareComputed ?? member.societyShare ?? 0;
  const declared = Math.min(Math.max(0, Math.round(Number(declaredSocietyShare))), regular);
  const availableBalance = Math.max(0, baseAvailable + currentShare - declared);
  const oldIncrease = Math.max(0, currentShare - systemShare);
  const newIncrease = Math.max(0, declared - systemShare);
  const projectedBalance = Math.max(0, baseProjected - Math.max(0, newIncrease - oldIncrease));
  return {
    availableBalance,
    projectedBalance,
    orderCeiling: Math.max(projectedBalance, availableBalance)
  };
}

/**
 * Session obligatoire, part ni validée ni corrigée, avec des cotisations :
 * l'étape de part société passe avant le choix des articles (création seulement).
 */
export function societyShareStepRequiredForOrder(
  member: Pick<TontineMember, 'societyShareStatus' | 'societyShareLocked' | 'deliveryStatus'
    | 'totalContribution' | 'totalDeliveryCollections' | 'tontineSession'>,
  sessionMode?: TontineSocietyShareAdjustmentMode | null,
  draft?: SocietyShareDraftInput | null
): boolean {
  if (draft) {
    return false;
  }
  if (!canAdjustSocietyShareInOrder(member, sessionMode)) {
    return false;
  }
  const mode = member.tontineSession?.societyShareAdjustmentMode ?? sessionMode ?? 'DISABLED';
  if (mode !== 'MANDATORY') {
    return false;
  }
  if (member.societyShareLocked) {
    return false;
  }
  return (member.societyShareStatus ?? 'AUTO') === 'AUTO';
}

export function canAdjustSocietyShareInOrder(
  member: Pick<TontineMember, 'deliveryStatus' | 'totalContribution' | 'totalDeliveryCollections' | 'tontineSession'>,
  sessionMode?: TontineSocietyShareAdjustmentMode | null
): boolean {
  if (String(member.deliveryStatus || '').toUpperCase() === 'DELIVERED') {
    return false;
  }
  const mode = member.tontineSession?.societyShareAdjustmentMode ?? sessionMode ?? 'DISABLED';
  if (mode === 'DISABLED') {
    return false;
  }
  return regularContributionOf(member) > 0;
}

/**
 * Raison qui empêche la livraison directe, ou `null` si elle est possible.
 * Mêmes règles que le mobile : session clôturée, articles pris dans le stock tontine du commercial
 * (quantité disponible suffisante) et solde net cotisé couvrant le total.
 */
export function directDeliveryBlocker(
  sessionStatus: TontineSessionStatus | string | null | undefined,
  lines: DirectDeliveryLine[],
  stockRows: StockArticleRow[],
  totalAmount: number,
  availableBalance: number
): string | null {
  if (sessionStatus !== TontineSessionStatus.CLOSED) {
    return 'La livraison directe n\'est possible qu\'une fois la session clôturée.';
  }
  if (!lines.length) {
    return 'Ajoutez au moins un article.';
  }
  const unitsByArticle = new Map<number, DirectDeliveryLine>();
  for (const line of lines) {
    const current = unitsByArticle.get(Number(line.articleId));
    unitsByArticle.set(Number(line.articleId), current
      ? { ...current, units: current.units + line.units }
      : { ...line });
  }
  for (const line of unitsByArticle.values()) {
    const row = stockRows.find(r => Number(r.articleId) === Number(line.articleId));
    if (!row) {
      return `« ${line.articleName} » n'est pas dans le stock tontine du commercial : enregistrez une commande.`;
    }
    if (line.units > row.available) {
      return `Stock insuffisant pour « ${line.articleName} » : ${row.available} disponible(s), ${line.units} demandé(s).`;
    }
  }
  if (totalAmount > availableBalance + 0.001) {
    return `Le solde net cotisé (${formatCurrency(availableBalance)}) ne couvre pas le total (${formatCurrency(totalAmount)}) : `
      + 'enregistrez une commande ou complétez le solde.';
  }
  return null;
}

/** Offre correspondant à une ligne déjà commandée (conditionnement et unités par lot), sinon l'unité. */
export function offerForItem(offers: SaleOffer[], item: Pick<TontineDeliveryItem, 'salePackMode' | 'unitsPerPack'>): SaleOffer {
  const mode = item.salePackMode || 'UNIT';
  const units = item.unitsPerPack || 1;
  return offers.find(o => o.mode === mode && (o.unitsPerPack || 1) === units)
    ?? offers.find(o => o.mode === mode)
    ?? offers.find(o => o.mode === 'UNIT')
    ?? offers[0];
}

/** Nombre de conditionnements d'une ligne déjà commandée (packCount pour un lot, sinon les unités). */
export function packQuantityOfItem(
  item: Pick<TontineDeliveryItem, 'quantity' | 'packCount'>,
  offer: SaleOffer
): number {
  if (offer.mode === 'UNIT') {
    return Math.max(1, item.quantity || 1);
  }
  if (item.packCount && item.packCount > 0) {
    return item.packCount;
  }
  return Math.max(1, Math.round((item.quantity || 1) / (offer.unitsPerPack || 1)));
}

/**
 * Lignes du stock tontine : disponible, réservé par les commandes en cours, libre (jamais négatif).
 * La réponse du stock peut être une liste ou une page.
 */
export function buildStockArticleRows(stockResponse: unknown, reservations: TontineArticleReservation[]): StockArticleRow[] {
  const raw: any = stockResponse;
  const items: TontineStock[] = Array.isArray(raw) ? raw : (raw?.data?.content ?? raw?.content ?? raw?.data ?? []);
  const reservedByArticle = new Map<number, number>();
  for (const reservation of reservations || []) {
    reservedByArticle.set(Number(reservation.articleId), Number(reservation.reservedQuantity) || 0);
  }
  return (Array.isArray(items) ? items : [])
    .filter(item => (item.availableQuantity ?? 0) > 0)
    .map(item => {
      const available = item.availableQuantity ?? 0;
      const reserved = reservedByArticle.get(Number(item.articleId)) ?? 0;
      return {
        articleId: item.articleId,
        articleName: item.articleName,
        unitPrice: item.unitPrice,
        available,
        reserved,
        free: Math.max(0, available - reserved)
      };
    })
    .sort((a, b) => (a.articleName || '').localeCompare(b.articleName || '', 'fr'));
}

@Component({
  selector: 'app-delivery-article-selection-modal',
  templateUrl: './delivery-article-selection-modal.component.html',
  styleUrls: ['./delivery-article-selection-modal.component.scss']
})
export class DeliveryArticleSelectionModalComponent implements OnInit, OnDestroy {
  @ViewChild(MatAutocompleteTrigger) autocompleteTrigger?: MatAutocompleteTrigger;

  member: TontineMember;
  searchControl = new FormControl('');
  filteredArticles: CatalogArticle[] = [];
  selectedArticles: SelectedArticle[] = [];
  loading = false;
  error: string | null = null;

  private readonly pageSize = 20;
  private readonly destroy$ = new Subject<void>();
  private articlesPage = 0;
  private articlesTotalPages = 0;
  private articlesSearchTerm = '';
  private loadArticlesSub?: Subscription;
  private autocompletePanel?: HTMLElement;
  private readonly onPanelScroll = (event: Event): void => {
    const target = event.target as HTMLElement;
    if (target.scrollTop + target.clientHeight >= target.scrollHeight - 40) {
      this.loadMoreArticles();
    }
  };

  constructor(
    public dialogRef: MatDialogRef<DeliveryArticleSelectionModalComponent>,
    @Inject(MAT_DIALOG_DATA) public data: DeliveryEditorData,
    private cdr: ChangeDetectorRef,
    private dialog: MatDialog,
    private tontineDeliveryService: TontineDeliveryService,
    private itemService: ItemService,
    private tontineStockService: TontineStockService,
    private alertService: AlertService
  ) {
    this.member = data.member;
    this.mode = data.mode ?? (data.replaceDeliveryId != null ? 'REDUCE' : 'CREATE');
  }

  readonly mode: DeliveryEditorMode;
  prefilling = false;
  /** Envoi en cours (distinct de loading, qui suit la recherche dans le catalogue). */
  saving = false;
  /** Part société saisie dans cette fenêtre ; envoyée avec la commande. */
  societyShareInput: SocietyShareDraftInput | null = null;
  private readonly societyShareReference = DeliveryArticleSelectionModalComponent.newSocietyShareReference();
  private mandatorySocietySharePrompted = false;

  /** Commande existante (modification ou réduction). */
  get editedDeliveryId(): number | undefined {
    return this.data.delivery?.id ?? this.data.replaceDeliveryId;
  }

  get isCreate(): boolean {
    return this.mode === 'CREATE';
  }

  get isSessionClosed(): boolean {
    return this.data.sessionStatus === TontineSessionStatus.CLOSED;
  }

  /** La livraison directe n'est proposée qu'à la création, session clôturée (comme le mobile). */
  get canOfferDirectDelivery(): boolean {
    return this.isCreate && this.isSessionClosed;
  }

  get title(): string {
    switch (this.mode) {
      case 'EDIT': return 'Modifier la commande';
      case 'REDUCE': return 'Réduire la commande';
      default: return this.isSessionClosed ? 'Livraison fin d\'année' : 'Commande de tontine';
    }
  }

  ngOnInit(): void {
    this.setupSearch();
    // Session clôturée : le stock tontine du commercial est la source par défaut (livraison directe possible).
    if (this.isCreate && this.isSessionClosed) {
      this.setArticleSource('STOCK');
    }
    if (!this.isCreate) {
      this.plannedDeliveryDate = this.data.delivery?.plannedDeliveryDate ?? '';
      this.prefillFromDelivery();
    }
    if (this.isCreate) {
      // Après l'ouverture : étape obligatoire de part société, comme sur le mobile.
      setTimeout(() => void this.ensureMandatorySocietyShare(), 0);
    }
  }

  get societyShareMode(): TontineSocietyShareAdjustmentMode {
    return this.member.tontineSession?.societyShareAdjustmentMode
      ?? this.data.societyShareAdjustmentMode
      ?? 'DISABLED';
  }

  get canAdjustSocietyShare(): boolean {
    return this.isCreate
      && canAdjustSocietyShareInOrder(this.member, this.societyShareMode)
      && !this.member.societyShareLocked;
  }

  get societyShareStepRequired(): boolean {
    return this.isCreate && societyShareStepRequiredForOrder(this.member, this.societyShareMode, this.societyShareInput);
  }

  private get balances(): OrderBalanceAfterSocietyShare {
    return orderBalancesAfterSocietyShare(this.member, this.societyShareInput?.amount ?? null);
  }

  /** Reprend les articles de la commande avec leur conditionnement, pour les modifier. */
  private prefillFromDelivery(): void {
    const items = this.data.delivery?.items ?? [];
    if (!items.length) {
      return;
    }
    const commercial = this.member.client?.tontineCollector;
    this.prefilling = true;
    forkJoin(items.map(item => this.itemService.getSaleOffers(item.articleId, 'TONTINE', commercial).pipe(
      map((response: any) => (response?.data?.length ? response.data : null) as SaleOffer[] | null),
      catchError(() => of(null))
    ))).pipe(takeUntil(this.destroy$)).subscribe(offersPerItem => {
      this.selectedArticles = items.map((item, index) => {
        const fallback: SaleOffer = { mode: 'UNIT', label: 'Unité', unitsPerPack: 1, salePrice: item.unitPrice };
        const offers = offersPerItem[index] ?? [fallback];
        const offer = offerForItem(offers, item);
        const selected: SelectedArticle = {
          article: {
            id: item.articleId,
            name: item.articleName,
            commercialName: '',
            code: item.articleCode,
            sellingPrice: item.unitPrice
          } as unknown as CatalogArticle,
          quantity: packQuantityOfItem(item, offer),
          totalPrice: 0,
          offers,
          offerKey: this.offerKey(offer),
          linePrice: item.unitPrice
        };
        this.reprice(selected);
        return selected;
      });
      this.prefilling = false;
      this.cdr.markForCheck();
    });
  }

  /**
   * Filtre rapide : catalogue général ou stock tontine du commercial du membre.
   * Une commande prise dans le stock ne le touche pas : seule la remise le débite.
   */
  articleSource: 'CATALOGUE' | 'STOCK' = 'CATALOGUE';
  stockRows: StockArticleRow[] = [];
  stockLoading = false;
  stockError: string | null = null;
  private stockLoaded = false;

  get stockCommercial(): string | null {
    return this.member.client?.tontineCollector || null;
  }

  setArticleSource(source: 'CATALOGUE' | 'STOCK'): void {
    this.articleSource = source;
    if (source === 'STOCK' && !this.stockLoaded) {
      this.loadStockRows();
    }
  }

  addFromStock(row: StockArticleRow): void {
    this.onArticleSelected({
      id: row.articleId,
      name: row.articleName,
      commercialName: '',
      sellingPrice: row.unitPrice
    } as unknown as CatalogArticle);
  }

  private loadStockRows(): void {
    const commercial = this.stockCommercial;
    if (!commercial) {
      this.stockError = 'Ce membre n\'a pas de commercial tontine : utilisez le catalogue général.';
      return;
    }
    this.stockLoading = true;
    this.stockError = null;
    forkJoin({
      stock: this.tontineStockService.getStockByCommercial(commercial),
      reservations: this.tontineDeliveryService.getStockReservations(commercial)
    }).pipe(takeUntil(this.destroy$)).subscribe({
      next: ({ stock, reservations }) => {
        this.stockRows = buildStockArticleRows(stock, reservations?.data ?? []);
        this.stockLoaded = true;
        this.stockLoading = false;
        this.cdr.markForCheck();
      },
      error: () => {
        this.stockLoading = false;
        this.stockError = 'Le stock tontine du commercial n\'a pas pu être chargé.';
        this.cdr.markForCheck();
      }
    });
  }

  ngOnDestroy(): void {
    this.detachPanelScrollListener();
    this.loadArticlesSub?.unsubscribe();
    this.destroy$.next();
    this.destroy$.complete();
  }

  private setupSearch(): void {
    this.searchControl.valueChanges.pipe(
      startWith(''),
      debounceTime(300),
      distinctUntilChanged(),
      switchMap(searchTerm => {
        this.articlesSearchTerm = typeof searchTerm === 'string' ? searchTerm : '';
        this.articlesPage = 0;
        return this.fetchArticlesPage(false);
      }),
      takeUntil(this.destroy$)
    ).subscribe(articles => {
      this.filteredArticles = articles;
      this.cdr.markForCheck();
    });
  }

  private fetchArticlesPage(append: boolean) {
    this.loadArticlesSub?.unsubscribe();
    this.loading = true;

    return this.itemService.getEnabledArticlesPage(
      this.articlesPage,
      this.pageSize,
      'name,asc',
      this.articlesSearchTerm
    ).pipe(
      map(response => {
        const data = response.data;
        const content = data?.content ?? [];
        const totalElements = data?.page?.totalElements ?? data?.totalElements ?? 0;
        this.articlesTotalPages = data?.page?.totalPages
          ?? data?.totalPages
          ?? (totalElements > 0 ? Math.ceil(totalElements / this.pageSize) : 0);
        return append ? [...this.filteredArticles, ...content] : content;
      }),
      finalize(() => {
        this.loading = false;
      }),
      catchError(err => {
        console.error('Error searching articles:', err);
        this.error = 'Erreur lors du chargement des articles';
        return of(append ? this.filteredArticles : []);
      })
    );
  }

  private loadMoreArticles(): void {
    if (this.loading || this.articlesPage >= this.articlesTotalPages - 1) {
      return;
    }

    this.articlesPage++;
    this.loadArticlesSub = this.fetchArticlesPage(true).subscribe(articles => {
      this.filteredArticles = articles;
      this.cdr.markForCheck();
    });
  }

  onAutocompleteOpened(): void {
    setTimeout(() => {
      this.autocompletePanel = this.autocompleteTrigger?.autocomplete?.panel?.nativeElement;
      this.autocompletePanel?.addEventListener('scroll', this.onPanelScroll, { passive: true });
    });
  }

  onAutocompleteClosed(): void {
    this.detachPanelScrollListener();
  }

  private detachPanelScrollListener(): void {
    this.autocompletePanel?.removeEventListener('scroll', this.onPanelScroll);
    this.autocompletePanel = undefined;
  }

  getArticleCode(article: CatalogArticle): string {
    return article.code?.trim() || String(article.id);
  }

  /** Libellé : commercialName + name (espaces doubles), avec repli si un champ manque. */
  formatArticleLabel(article: CatalogArticle): string {
    const commercial = article.commercialName?.trim() || '';
    const name = article.name?.trim() || '';
    if (commercial && name) {
      return `${commercial}  ${name}`;
    }
    return commercial || name || `Article #${article.id}`;
  }

  onArticleSelected(article: CatalogArticle): void {
    const commercial = this.member.client?.tontineCollector;
    this.itemService.getSaleOffers(article.id, 'TONTINE', commercial).subscribe({
      next: (response: any) => {
        const offers: SaleOffer[] = response?.data?.length
          ? response.data
          : [{ mode: 'UNIT', label: 'Unité', unitsPerPack: 1, salePrice: article.sellingPrice }];
        const offerKey = `${offers[0].mode}:${offers[0].unitsPerPack}`;
        const existing = this.selectedArticles.find(sa => sa.article.id === article.id && sa.offerKey === offerKey);
        if (existing) {
          existing.quantity++;
          this.reprice(existing);
        } else {
          const selected: SelectedArticle = { article, quantity: 1, totalPrice: 0, offers, offerKey };
          this.reprice(selected);
          this.selectedArticles.push(selected);
        }
        this.searchControl.setValue('');
      },
      error: () => {
        this.error = 'Impossible de charger les offres de cet article.';
      }
    });
  }

  get catalogPricesCurrent(): boolean {
    return this.prefilling || this.catalogPriceChanges().length === 0;
  }

  async applyCatalogPrices(): Promise<void> {
    const changes = this.catalogPriceChanges();
    if (!changes.length || this.saving) {
      return;
    }
    const lines = changes.map(change =>
      `${change.name} : ${this.formatCurrency(change.from)} → ${this.formatCurrency(change.to)}`
    ).join('\n');
    const confirmed = await this.alertService.showConfirmation(
      'Appliquer les prix du catalogue',
      `${lines}\n\nLa commande n'est enregistrée qu'avec le bouton Enregistrer.`,
      'Appliquer',
      'Annuler'
    );
    if (!confirmed) {
      return;
    }
    for (const change of changes) {
      change.article.linePrice = change.to;
      this.reprice(change.article);
    }
    this.cdr.markForCheck();
  }

  private catalogPriceChanges(): { name: string; from: number; to: number; article: SelectedArticle }[] {
    const changes: { name: string; from: number; to: number; article: SelectedArticle }[] = [];
    for (const selected of this.selectedArticles) {
      const next = this.offerOf(selected)?.salePrice;
      const current = selected.linePrice ?? 0;
      if (next == null || next <= 0 || Math.abs(next - current) < 0.02) {
        continue;
      }
      changes.push({ name: this.formatArticleLabel(selected.article), from: current, to: next, article: selected });
    }
    return changes;
  }

  onOfferChange(selected: SelectedArticle, offerKey: string): void {
    selected.offerKey = offerKey;
    selected.quantity = 1;
    const offer = this.offerOf(selected);
    selected.linePrice = offer?.salePrice ?? selected.linePrice;
    this.reprice(selected);
  }

  private reprice(selected: SelectedArticle): void {
    if (selected.linePrice == null) {
      const offer = this.offerOf(selected);
      selected.linePrice = offer?.salePrice || selected.article.sellingPrice || 0;
    }
    selected.totalPrice = (selected.linePrice || 0) * selected.quantity;
  }

  offerOf(selected: SelectedArticle): SaleOffer | undefined {
    return selected.offers.find(offer => `${offer.mode}:${offer.unitsPerPack}` === selected.offerKey) || selected.offers[0];
  }

  offerKey(offer: SaleOffer): string {
    return `${offer.mode}:${offer.unitsPerPack}`;
  }

  displayArticle(article: CatalogArticle | null): string {
    return article ? '' : '';
  }

  updateQuantity(selectedArticle: SelectedArticle, change: number): void {
    selectedArticle.quantity += change;
    if (selectedArticle.quantity < 1) {
      selectedArticle.quantity = 1;
    }
    this.reprice(selectedArticle);
  }

  removeArticle(selectedArticle: SelectedArticle): void {
    const index = this.selectedArticles.indexOf(selectedArticle);
    if (index > -1) {
      this.selectedArticles.splice(index, 1);
    }
  }

  get totalAmount(): number {
    return this.selectedArticles.reduce((sum, sa) => sum + sa.totalPrice, 0);
  }

  get availableBalance(): number {
    return this.balances.availableBalance;
  }

  get orderCeiling(): number {
    return this.balances.orderCeiling;
  }

  get remainingBalance(): number {
    return this.orderCeiling - this.totalAmount;
  }

  get plannedDateMissing(): boolean {
    if (this.mode === 'REDUCE') {
      return false;
    }
    return !this.plannedDeliveryDate || this.plannedDeliveryDate < this.today;
  }

  /** Commande ou modification : au moins un article et le total sous le plafond ; réduction : sous le solde net. */
  get isValid(): boolean {
    if (this.saving || this.prefilling || this.selectedArticles.length === 0 || this.remainingBalance < -0.001) {
      return false;
    }
    if (this.societyShareStepRequired || this.plannedDateMissing) {
      return false;
    }
    if (this.mode === 'REDUCE') {
      return this.totalAmount <= this.availableBalance + 0.001;
    }
    return true;
  }

  /** Raison qui bloque la livraison directe (affichée sous les boutons), ou null. */
  get directDeliveryBlockReason(): string | null {
    if (!this.canOfferDirectDelivery) {
      return null;
    }
    if (this.stockLoading) {
      return 'Chargement du stock tontine…';
    }
    if (this.stockError) {
      return this.stockError;
    }
    if (this.remainingBalance < -0.001) {
      return 'Le montant dépasse le plafond.';
    }
    return directDeliveryBlocker(
      this.data.sessionStatus,
      this.selectedArticles.map(sa => ({
        articleId: sa.article.id,
        articleName: this.formatArticleLabel(sa.article),
        units: sa.quantity * this.unitsOf(sa)
      })),
      this.stockRows,
      this.totalAmount,
      this.availableBalance
    );
  }

  get canDirectDeliver(): boolean {
    return this.canOfferDirectDelivery && !this.saving && !this.prefilling && this.directDeliveryBlockReason === null;
  }

  private unitsOf(selected: SelectedArticle): number {
    const offer = this.offerOf(selected);
    return offer && offer.mode !== 'UNIT' ? (offer.unitsPerPack || 1) : 1;
  }

  formatCurrency(amount: number): string {
    return formatCurrency(amount);
  }

  /** Date de livraison, obligatoire à la création et à la modification. */
  plannedDeliveryDate = '';
  readonly today = new Date().toISOString().split('T')[0];

  onCancel(): void {
    this.dialogRef.close();
  }

  /** Commande (création), modification ou réduction de la commande existante. */
  async onValidate(): Promise<void> {
    if (!this.isValid) return;
    if (this.societyShareStepRequired) {
      this.error = 'Réajustez d\'abord la part société de ce membre : c\'est obligatoire pour cette session.';
      this.cdr.markForCheck();
      return;
    }
    const items = this.buildItems();
    if (this.mode === 'CREATE') {
      this.submit(this.tontineDeliveryService.createDelivery(this.buildCreateDto(items)), 'ORDER');
      return;
    }
    const deliveryId = this.editedDeliveryId;
    if (deliveryId == null) return;
    if (!(await this.confirmStockRequestImpact(deliveryId))) return;
    // La modification remplace aussi la date prévue ; la réduction depuis « Livrer » la garde.
    const request = this.mode === 'EDIT'
      ? this.tontineDeliveryService.updateItems(deliveryId, items, this.plannedDeliveryDate || null)
      : this.tontineDeliveryService.updateItems(deliveryId, items);
    this.submit(request, 'EDIT');
  }

  /**
   * Une commande déjà dans une demande de stock : la demande est annulée, ou la commande en sort quand
   * la demande en regroupe d'autres. L'utilisateur le sait avant d'enregistrer.
   */
  private async confirmStockRequestImpact(deliveryId: number): Promise<boolean> {
    let message = '';
    try {
      const impact = await firstValueFrom(this.tontineDeliveryService.getStockRequestImpact(deliveryId));
      message = impact?.data?.message ?? '';
    } catch {
      // Le contrôle est une information : s'il échoue, l'enregistrement reste possible.
      return true;
    }
    if (!message) return true;
    return this.alertService.showConfirmation(
      'Demande de stock liée',
      `${message} Enregistrer la modification ?`,
      'Enregistrer',
      'Annuler'
    );
  }

  /** Livraison directe : la commande est créée, validée et remise en une fois depuis le stock tontine. */
  async onDirectDeliver(): Promise<void> {
    if (!this.canDirectDeliver) return;
    if (this.societyShareStepRequired) {
      this.error = 'Réajustez d\'abord la part société de ce membre : c\'est obligatoire pour cette session.';
      this.cdr.markForCheck();
      return;
    }
    const confirmed = await this.alertService.showConfirmation(
      'Livraison directe',
      `Remettre maintenant ces articles (${formatCurrency(this.totalAmount)}) depuis le stock tontine du commercial ? `
        + 'Le stock est débité et le reliquat versé sur le compte du client.',
      'Livrer',
      'Annuler'
    );
    if (!confirmed || !this.canDirectDeliver) return;
    // Une livraison directe n'a pas de date prévue : elle est remise tout de suite.
    const dto = this.buildCreateDto(this.buildItems(), false);
    this.submit(this.tontineDeliveryService.distributeDelivery(dto), 'DIRECT');
  }

  /**
   * Part société réelle saisie pendant la commande : le solde et le plafond se recalculent tout de suite,
   * et la part part avec la commande (même requête).
   */
  async adjustSocietyShare(mandatory = false): Promise<boolean> {
    if (!this.canAdjustSocietyShare && !mandatory) {
      return false;
    }
    if (this.member.societyShareLocked) {
      this.alertService.showWarning(
        'Le chef de recouvrement a déjà validé la part société de ce membre : elle ne peut plus être modifiée ici.',
        'Part société validée'
      );
      return false;
    }
    const dialogRef = this.dialog.open(AdjustSocietyShareModalComponent, {
      width: '520px',
      panelClass: 'elykia-tontine-dialog',
      disableClose: mandatory,
      data: {
        member: this.member,
        mandatory,
        canReset: false,
        deferPersist: true,
        submitLabel: mandatory ? 'Enregistrer et continuer' : 'Enregistrer',
        initialDeclaredSocietyShare: this.societyShareInput?.amount ?? null,
        initialComment: this.societyShareInput?.comment ?? null
      }
    });
    const result = await firstValueFrom(dialogRef.afterClosed()) as AdjustSocietyShareModalResult | null | undefined;
    if (!result || !('deferred' in result) || !result.deferred) {
      return false;
    }
    const draft = result as DeferredSocietyShareDraft;
    this.societyShareInput = {
      amount: draft.declaredSocietyShare,
      comment: draft.comment
    };
    this.error = null;
    this.cdr.markForCheck();
    return true;
  }

  private async ensureMandatorySocietyShare(): Promise<void> {
    if (this.mandatorySocietySharePrompted || !this.societyShareStepRequired) {
      return;
    }
    this.mandatorySocietySharePrompted = true;
    const done = await this.adjustSocietyShare(true);
    if (!done) {
      this.dialogRef.close();
    }
  }

  private buildItems(): DeliveryItemDto[] {
    return this.selectedArticles.map(sa => {
      const offer = this.offerOf(sa);
      const units = this.unitsOf(sa);
      return {
        articleId: sa.article.id,
        quantity: sa.quantity * units,
        unitPrice: sa.linePrice || offer?.salePrice || sa.article.sellingPrice,
        salePackMode: offer?.mode || 'UNIT',
        packCount: sa.quantity,
        unitsPerPack: units
      };
    });
  }

  private buildCreateDto(items: DeliveryItemDto[], includePlannedDate = true): CreateDeliveryDto {
    const societyShareAdjustment = this.buildSocietyShareAdjustment();
    return {
      tontineMemberId: this.member.id,
      items,
      ...(includePlannedDate && this.plannedDeliveryDate ? { plannedDeliveryDate: this.plannedDeliveryDate } : {}),
      ...(societyShareAdjustment ? { societyShareAdjustment } : {})
    };
  }

  private buildSocietyShareAdjustment(): AdjustTontineSocietyShareRequest | null {
    if (!this.societyShareInput) {
      return null;
    }
    return {
      reference: this.societyShareReference,
      declaredSocietyShare: this.societyShareInput.amount,
      comment: this.societyShareInput.comment,
      source: 'DELIVERY_CREATION'
    };
  }

  private submit(request: Observable<ApiResponse<TontineDelivery>>, operation: DeliveryEditorResult['operation']): void {
    this.saving = true;
    this.error = null;
    request.pipe(takeUntil(this.destroy$)).subscribe({
      next: (response) => {
        this.saving = false;
        const result: DeliveryEditorResult = { operation, delivery: response?.data ?? undefined };
        this.dialogRef.close(result);
      },
      error: (error) => {
        this.saving = false;
        this.error = error?.message || 'Erreur lors de l\'enregistrement.';
        this.cdr.markForCheck();
      }
    });
  }

  private static newSocietyShareReference(): string {
    const random = Math.random().toString(36).slice(2, 10);
    return `SSA-WEB-CMD-${Date.now()}-${random}`;
  }
}
