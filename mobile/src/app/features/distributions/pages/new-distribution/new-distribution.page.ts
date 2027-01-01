import { Component, OnInit, OnDestroy, ChangeDetectorRef } from '@angular/core';
import { FormBuilder, FormGroup } from '@angular/forms';
import { Router } from '@angular/router';
import { ModalController, ToastController, AlertController, LoadingController, ViewWillEnter } from '@ionic/angular';
import { Store } from '@ngrx/store';
import { Observable, Subject, BehaviorSubject, combineLatest, of } from 'rxjs';
import { takeUntil, map, startWith, distinctUntilChanged, withLatestFrom, take, switchMap } from 'rxjs/operators';
import { Actions, ofType } from '@ngrx/effects';
import { firstValueFrom } from 'rxjs';

import { ClientSelectorModalComponent } from '../../../../shared/components/client-selector-modal/client-selector-modal.component';
import { PrintReceiptModalComponent } from '../../../../shared/components/print-receipt-modal/print-receipt-modal.component';
import { DistributionConfirmationModalComponent } from '../../../../shared/components/distribution-confirmation-modal/distribution-confirmation-modal.component';

import { Client } from '../../../../models/client.model';
import { Article } from '../../../../models/article.model';

import * as DistributionActions from '../../../../store/distribution/distribution.actions';
import { selectAvailableArticles, selectSelectedClient, selectArticleQuantities, selectDistributionTotalAmount, selectSelectedArticlesWithDetails, selectArticlesPaginationHasMore } from '../../../../store/distribution/distribution.selectors';
import { selectAuthUser } from '../../../../store/auth/auth.selectors';
import { CanComponentDeactivate } from '../../../../core/guards/unsaved-changes.guard';
import { LoggerService } from '../../../../core/services/logger.service';
import { DistributionService } from '../../../../core/services/distribution.service';
import { AccountService } from '../../../../core/services/account.service';
import { DatabaseService } from '../../../../core/services/database.service';
import { ArticleRepository } from '../../../../core/repositories/article.repository';
import { FeatureFlagService, FeatureFlags } from '../../../../core/services/feature-flag.service';
import { CreditPurpose } from '../../../../models/credit-purpose.model';
import { Distribution } from '../../../../models/distribution.model';
import { ClientVerificationParamsService } from '../../../../core/services/client-verification-params.service';
import { LocalArticleSubstitute, LocalArticleSubstituteService } from '../../../../core/services/article-substitute.service';

interface DistributionViewModel {
  client: Client | null;
  articles: Article[];
  quantities: { [key: string]: number };
  totalAmount: number;
  dailyPayment: number;
  adjustedAdvance: number;
  paymentPeriod: number;
  isSpecialCase: boolean;
  canEditAdvance: boolean;
  hasMoreArticles: boolean;
}

@Component({
  selector: 'app-new-distribution',
  templateUrl: './new-distribution.page.html',
  styleUrls: ['./new-distribution.page.scss'],
  standalone: false
})
export class NewDistributionPage implements OnInit, OnDestroy, CanComponentDeactivate, ViewWillEnter {
  private destroy$ = new Subject<void>();

  distributionForm: FormGroup;
  vm$!: Observable<DistributionViewModel>;
  vm: DistributionViewModel = {
    client: null,
    articles: [],
    quantities: {},
    totalAmount: 0,
    dailyPayment: 0,
    adjustedAdvance: 0,
    paymentPeriod: 30,
    isSpecialCase: false,
    canEditAdvance: true,
    hasMoreArticles: true
  };
  Object = Object; // Expose Object to the template

  dualCreditEnabled = false;
  creditPurpose: CreditPurpose = 'PERSONAL';

  private searchTerm$ = new BehaviorSubject<string>('');
  private dailyPayment$ = new BehaviorSubject<number>(0);
  private adjustedAdvance$ = new BehaviorSubject<number>(0);
  private paymentPeriod$ = new BehaviorSubject<number>(30);
  private isSpecialCase$ = new BehaviorSubject<boolean>(false);
  private canEditAdvance$ = new BehaviorSubject<boolean>(true);

  constructor(
    private router: Router,
    private modalController: ModalController,
    private toastController: ToastController,
    private loadingController: LoadingController,
    private store: Store,
    private actions$: Actions,
    private fb: FormBuilder,
    private alertController: AlertController,
    private log: LoggerService,
    private cdr: ChangeDetectorRef,
    private distributionService: DistributionService,
    private accountService: AccountService,
    private databaseService: DatabaseService,
    private articleRepository: ArticleRepository,
    private featureFlagService: FeatureFlagService,
    private clientVerificationParams: ClientVerificationParamsService,
    private localSubstitutes: LocalArticleSubstituteService
  ) {
    this.distributionForm = this.fb.group({ advance: [0] });
  }

  substitutesByArticle: Record<string, LocalArticleSubstitute[]> = {};
  substitutedFromByArticle: Record<string, number> = {};

  async proposeSubstitutes(article: Article): Promise<void> {
    if ((article.stockQuantity ?? 0) > 0) {
      return;
    }
    this.substitutesByArticle[article.id] = await this.localSubstitutes.findCreditAvailableSubstitutes(article.id);
    this.cdr.detectChanges();
  }

  applySubstitute(original: Article, substitute: LocalArticleSubstitute): void {
    const replacement = {
      ...original,
      id: String(substitute.articleId),
      name: substitute.name,
      commercialName: substitute.commercialName,
      creditSalePrice: substitute.creditSalePrice,
      stockQuantity: substitute.availableQuantity,
    } as Article;
    if (substitute.originalServerId != null) {
      this.substitutedFromByArticle[replacement.id] = substitute.originalServerId;
    }
    this.store.dispatch(DistributionActions.updateArticleQuantity({
      articleId: original.id,
      quantity: 0,
      article: original,
    }));
    this.store.dispatch(DistributionActions.updateArticleQuantity({
      articleId: replacement.id,
      quantity: 1,
      article: replacement,
    }));
  }

  ngOnInit() {
    this.log.log('[NewDistributionPage] Initializing...');
    this.dualCreditEnabled = this.featureFlagService.isFeatureEnabled(FeatureFlags.DualCreditAuthorization);

    const availableArticles$ = this.store.select(selectAvailableArticles);
    const articleQuantities$ = this.store.select(selectArticleQuantities);

    // Articles from server already have stockQuantity and are filtered by stock > 0
    this.vm$ = combineLatest({
      client: this.store.select(selectSelectedClient),
      articles: availableArticles$,
      quantities: articleQuantities$,
      totalAmount: this.store.select(selectDistributionTotalAmount),
      dailyPayment: this.dailyPayment$.asObservable(),
      adjustedAdvance: this.adjustedAdvance$.asObservable(),
      paymentPeriod: this.paymentPeriod$.asObservable(),
      isSpecialCase: this.isSpecialCase$.asObservable(),
      canEditAdvance: this.canEditAdvance$.asObservable(),
      hasMoreArticles: this.store.select(selectArticlesPaginationHasMore)
    }).pipe(
      takeUntil(this.destroy$)
    );

    // Subscribe to update the synchronous property for virtual scrolling
    this.vm$.subscribe(vm => {
      if (vm.client?.id !== this.vm.client?.id) {
        this.creditPurpose = 'PERSONAL';
      }
      this.vm = vm;
      this.cdr.detectChanges();
    });

    // Handle search input with server-side search
    this.searchTerm$.pipe(
      distinctUntilChanged(),
      takeUntil(this.destroy$)
    ).subscribe(term => {
      this.refreshList(term);
    });

    this.setupCalculationPipeline();
    this.setupActionListeners();
  }

  ionViewWillEnter() {
    this.refreshList(this.searchTerm$.value);
  }

  refreshList(query: string) {
    const searchQuery = query.trim();
    this.store.select(selectAuthUser).pipe(take(1)).subscribe(user => {
      if (user && user.username) {
        this.store.dispatch(DistributionActions.loadFirstPageAvailableArticles({
          commercialUsername: user.username,
          pageSize: 20,
          filters: searchQuery ? { searchQuery } : undefined
        }));
      }
    });
  }

  loadMoreArticles(event: any) {
    this.store.select(selectAuthUser).pipe(take(1)).subscribe(user => {
      if (user && user.username) {
        const searchQuery = this.searchTerm$.value.trim();
        this.store.dispatch(DistributionActions.loadNextPageAvailableArticles({
          commercialUsername: user.username,
          filters: searchQuery ? { searchQuery } : undefined
        }));

        this.actions$.pipe(
          ofType(
            DistributionActions.loadNextPageAvailableArticlesSuccess,
            DistributionActions.loadNextPageAvailableArticlesFailure
          ),
          take(1)
        ).subscribe(() => {
          event.target.complete();
        });
      } else {
        event.target.complete();
      }
    });
  }

  ngOnDestroy() {
    this.destroy$.next();
    this.destroy$.complete();
  }

  ionViewDidLeave() {
    this.log.log('[NewDistributionPage] Leaving page, resetting state.');
    this.store.dispatch(DistributionActions.resetDistributionState());
    this.distributionForm.reset({ advance: 0 });
  }

  private setupCalculationPipeline() {
    const advanceControl = this.distributionForm.get('advance');
    if (!advanceControl) return;

    const advance$ = advanceControl.valueChanges.pipe(
      startWith(advanceControl.value || 0),
      map(value => Number(value) || 0),
      distinctUntilChanged()
    );

    combineLatest([this.store.select(selectDistributionTotalAmount), advance$])
      .pipe(
        takeUntil(this.destroy$),
        map(([totalAmount, userAdvance]) => {
          if (totalAmount <= 0) {
            return {
              dailyPayment: 0,
              adjustedAdvance: 0,
              paymentPeriod: 30,
              isSpecialCase: false,
              canEditAdvance: true
            };
          }

          // Étape 1: Calcul automatique du système (sans avance utilisateur)
          const systemCalculation = this.calculateSystemAdvance(totalAmount);

          // Étape 2: Si l'utilisateur a saisi une avance, recalculer
          if (userAdvance > 0 && userAdvance !== systemCalculation.adjustedAdvance) {
            const userCalculation = this.calculateWithUserAdvance(totalAmount, userAdvance);

            // Si le calcul avec l'avance utilisateur donne une avance négative,
            // on revient au calcul système et on bloque l'édition
            if (userCalculation.adjustedAdvance < 0) {
              return {
                ...systemCalculation,
                canEditAdvance: false
              };
            }

            return {
              ...userCalculation,
              canEditAdvance: true
            };
          }

          return {
            ...systemCalculation,
            canEditAdvance: true
          };
        })
      )
      .subscribe(({ dailyPayment, adjustedAdvance, paymentPeriod, isSpecialCase, canEditAdvance }) => {
        this.dailyPayment$.next(dailyPayment);
        this.adjustedAdvance$.next(adjustedAdvance);
        this.paymentPeriod$.next(paymentPeriod);
        this.isSpecialCase$.next(isSpecialCase);
        this.canEditAdvance$.next(canEditAdvance);

        // Mettre à jour la valeur de l'input seulement si nécessaire
        if (Math.abs(advanceControl.value - adjustedAdvance) > 0.01) {
          advanceControl.setValue(adjustedAdvance, { emitEvent: false });
        }

        // Activer/désactiver le champ selon canEditAdvance
        if (canEditAdvance) {
          advanceControl.enable({ emitEvent: false });
        } else {
          advanceControl.disable({ emitEvent: false });
        }
      });
  }

  private calculateSystemAdvance(totalAmount: number) {
    // Calcul de base: mise = totalAmount / 30, arrondie au multiple de 50 supérieur
    const baseDailyPayment = totalAmount / 30;
    let roundedDailyPayment = Math.ceil(baseDailyPayment / 50) * 50;

    // RÈGLE IMPORTANTE: La mise ne doit jamais être inférieure à 200 FCFA
    if (roundedDailyPayment < 200) {
      roundedDailyPayment = 200;
    }

    // Nombre de jours = combien de fois la mise rentre dans le total (arrondi par défaut)
    const paymentDays = Math.floor(totalAmount / roundedDailyPayment);

    // Montant couvert par les paiements journaliers
    const coveredAmount = paymentDays * roundedDailyPayment;

    // L'avance est ce qui reste
    const systemAdvance = totalAmount - coveredAmount;

    // Déterminer si c'est un crédit spécial (mise = 200 car < calculé)
    const isSpecialCase = baseDailyPayment < 200;

    return {
      dailyPayment: roundedDailyPayment,
      adjustedAdvance: systemAdvance,
      paymentPeriod: paymentDays,
      isSpecialCase
    };
  }

  private calculateWithUserAdvance(totalAmount: number, userAdvance: number) {
    // Montant restant après l'avance utilisateur
    const remainingAmount = totalAmount - userAdvance;

    if (remainingAmount <= 0) {
      return {
        dailyPayment: 0,
        adjustedAdvance: totalAmount, // Tout est payé en avance
        paymentPeriod: 0,
        isSpecialCase: true
      };
    }

    // Calcul de la mise sur le montant restant
    const baseDailyPayment = remainingAmount / 30;
    let roundedDailyPayment = Math.ceil(baseDailyPayment / 50) * 50;

    // RÈGLE IMPORTANTE: La mise ne doit jamais être inférieure à 200 FCFA
    if (roundedDailyPayment < 200) {
      roundedDailyPayment = 200;
    }

    // Nombre de jours = combien de fois la mise rentre dans le montant restant
    const paymentDays = Math.floor(remainingAmount / roundedDailyPayment);

    // Montant couvert par les paiements journaliers
    const coveredAmount = paymentDays * roundedDailyPayment;

    // Ajustement = ce qui reste après les paiements journaliers
    const adjustment = remainingAmount - coveredAmount;

    // Avance finale = avance utilisateur + ajustement
    const finalAdvance = userAdvance + adjustment;

    // Déterminer si c'est un crédit spécial (mise forcée à 200)
    const isSpecialCase = baseDailyPayment < 200;

    return {
      dailyPayment: roundedDailyPayment,
      adjustedAdvance: finalAdvance,
      paymentPeriod: paymentDays,
      isSpecialCase
    };
  }

  private setupActionListeners() {
    this.actions$.pipe(
      ofType(DistributionActions.createDistributionSuccess),
      withLatestFrom(
        this.store.select(selectAuthUser),
        this.store.select(selectSelectedArticlesWithDetails),
        this.store.select(selectSelectedClient)
      ),
      takeUntil(this.destroy$)
    ).subscribe(async ([{ distribution }, user, articles, client]) => {
      const modal = await this.modalController.create({
        component: PrintReceiptModalComponent,
        componentProps: { distribution, client, articles, commercial: user }
      });
      await modal.present();
      await modal.onDidDismiss();
      this.store.dispatch(DistributionActions.resetDistributionState());
      this.router.navigate(['/tabs/distributions']);
    });
  }

  async openClientSelector() {
    const modal = await this.modalController.create({ component: ClientSelectorModalComponent, cssClass: 'client-selector-modal' });
    modal.onDidDismiss().then(result => {
      if (result.data?.client) {
        this.store.dispatch(DistributionActions.setSelectedClient({ client: result.data.client }));
      }
    });
    await modal.present();
  }

  onSearchInput(event: CustomEvent<{ value?: string | null }>) {
    const value = (event.detail?.value ?? '').trim();
    this.searchTerm$.next(value);
  }

  updateQuantity(article: Article, change: number) {
    this.vm$.pipe(take(1)).subscribe((vm: DistributionViewModel) => {
      const currentQuantity = vm.quantities[article.id] || 0;
      const newQuantity = currentQuantity + change;
      if (newQuantity >= 0 && newQuantity <= article.stockQuantity) {
        this.store.dispatch(DistributionActions.updateArticleQuantity({
          articleId: article.id,
          quantity: newQuantity,
          article: article // Pass article for caching
        }));
      }
    });
  }

  onQuantityChange(article: Article, event: any) {
    const quantity = parseInt(event.target.value, 10) || 0;
    const validQuantity = Math.min(Math.max(0, quantity), article.stockQuantity);
    this.store.dispatch(DistributionActions.updateArticleQuantity({
      articleId: article.id,
      quantity: validQuantity,
      article: article // Pass article for caching
    }));
  }

  // filterArticles removed as we do server-side filtering


  trackByArticleId(index: number, article: Article): string {
    return article.id;
  }

  // Méthodes utilitaires pour le template
  canValidate(): boolean {
    return this.vm.client !== null && this.hasSelectedArticles();
  }

  canConfirm(): boolean {
    return this.canValidate();
  }

  hasSelectedArticles(): boolean {
    return Object.values(this.vm.quantities).some(qty => qty > 0);
  }

  getSelectedArticlesCount(): number {
    return Object.values(this.vm.quantities).filter(qty => qty > 0).length;
  }

  getTotalSelectedQuantity(): number {
    return Object.values(this.vm.quantities).reduce((sum, qty) => sum + qty, 0);
  }

  getArticleQuantity(articleId: string): number {
    return this.vm.quantities[articleId] || 0;
  }

  getArticleTotal(articleId: string): number {
    const article = this.vm.articles.find(a => a.id === articleId);
    const quantity = this.getArticleQuantity(articleId);
    return article ? article.creditSalePrice * quantity : 0;
  }

  // Méthode utilitaire pour s'assurer que l'avance est toujours positive
  getDisplayAdvance(): number {
    return Math.max(0, this.vm.adjustedAdvance);
  }

  get availablePurposes(): CreditPurpose[] {
    if (!this.dualCreditEnabled) {
      return ['PERSONAL'];
    }
    const adhesions = this.vm.client?.adhesions ?? [];
    const active = adhesions
      .filter(item => item.status === 'ACTIVE')
      .map(item => item.adhesionType);
    if (active.length > 0) {
      return Array.from(new Set(active));
    }
    return ['PERSONAL'];
  }

  get showCreditPurposeSelector(): boolean {
    return this.availablePurposes.length > 1;
  }

  purposeLabel(purpose: CreditPurpose): string {
    if (purpose === 'BUSINESS') return 'Professionnel';
    if (purpose === 'EVENT') return 'Événement';
    return 'Personnel';
  }

  onCreditPurposeChange(purpose: CreditPurpose): void {
    this.creditPurpose = purpose;
  }

  private isDistributionInProgress(distribution: Distribution): boolean {
    const status = (distribution.status || '').toUpperCase();
    return status === 'INPROGRESS' || status === 'IN_PROGRESS' || status === 'ACTIVE';
  }

  private distributionBlocksPurpose(
    distribution: Distribution,
    purpose: CreditPurpose
  ): boolean {
    if (!this.isDistributionInProgress(distribution)) {
      return false;
    }
    const distPurpose = (distribution.creditPurpose || 'PERSONAL') as CreditPurpose;
    return distPurpose === purpose;
  }

  private async validateCreditAvailability(client: Client): Promise<string | null> {
    const existingDistributions = await firstValueFrom(
      this.distributionService.getDistributionsByClient(client.id)
    );

    if (!this.dualCreditEnabled) {
      if (existingDistributions.some(d => this.isDistributionInProgress(d))) {
        return 'Ce client a déjà un crédit en cours. Veuillez le solder avant d\'en créer un nouveau.';
      }
      return null;
    }

    const purpose = this.showCreditPurposeSelector ? this.creditPurpose : 'PERSONAL';

    if (purpose === 'PERSONAL') {
      if (client.creditInProgress || existingDistributions.some(d => this.distributionBlocksPurpose(d, 'PERSONAL'))) {
        return 'Ce client a déjà un crédit personnel en cours. Veuillez le solder avant d\'en créer un nouveau.';
      }
    } else if (purpose === 'BUSINESS') {
      if (client.businessCreditInProgress || existingDistributions.some(d => this.distributionBlocksPurpose(d, 'BUSINESS'))) {
        return 'Ce client a déjà un crédit professionnel en cours. Veuillez le solder avant d\'en créer un nouveau.';
      }
    } else if (existingDistributions.some(d => this.distributionBlocksPurpose(d, 'EVENT'))) {
      return 'Ce client a déjà un crédit événement en cours. Veuillez le solder avant d\'en créer un nouveau.';
    }

    const adhesion = (client.adhesions ?? []).find(item => item.adhesionType === purpose && item.status === 'ACTIVE');
    if (adhesion && this.vm.totalAmount > adhesion.creditCeiling) {
      const ceiling = new Intl.NumberFormat('fr-FR').format(adhesion.creditCeiling);
      return `Le montant dépasse le plafond de ${ceiling} FCFA pour le crédit ${this.purposeLabel(purpose).toLowerCase()}.`;
    }

    return null;
  }

  async validateDistribution() {
    if (this.canValidate()) {
      await this.showConfirmationModal();
    }
  }

  async showConfirmationModal() {
    if (!this.canConfirm()) {
      await this.showValidationError();
      return;
    }

    const modal = await this.modalController.create({
      component: DistributionConfirmationModalComponent,
      cssClass: 'distribution-confirmation-modal',
      componentProps: {
        distributionData: this.getConfirmationData()
      }
    });

    modal.onDidDismiss().then((result) => {
      if (result.role === 'confirmed') {
        this.confirmDistribution();
      }
    });

    await modal.present();
  }

  getConfirmationData() {
    return {
      clientName: this.vm.client ? `${this.vm.client.firstname} ${this.vm.client.lastname}` : '',
      articlesCount: this.getSelectedArticlesCount(),
      totalAmount: this.vm.totalAmount,
      dailyPayment: this.vm.dailyPayment,
      advance: this.vm.adjustedAdvance
    };
  }

  async presentErrorAlert(header: string, message: string) {
    const alert = await this.alertController.create({
      header,
      message,
      buttons: ['OK'],
      cssClass: 'error-alert'
    });
    await alert.present();
  }

  private async showValidationError() {
    let message = 'Veuillez corriger les erreurs suivantes:\n';

    if (!this.vm.client) {
      message += '• Sélectionnez un client\n';
    }

    if (!this.hasSelectedArticles()) {
      message += '• Sélectionnez au moins un article\n';
    }

    const toast = await this.toastController.create({
      message: message.trim(),
      duration: 5000,
      color: 'warning',
      position: 'top'
    });
    await toast.present();
  }

  canDeactivate(): boolean {
    // If distribution created, we can leave
    // If form is dirty or items selected, warn?
    // For now simple implementation returning true or checking dirty state if needed
    // Assuming simple check:
    return true;
  }

  async confirmDistribution() {
    if (!this.canConfirm()) return;

    await this.clientVerificationParams.refresh();
    if (!this.clientVerificationParams.canDeliverOrSellOffline(this.vm.client?.secretaryVerificationStatus)) {
      await this.presentErrorAlert('Client à vérifier', 'Ce client doit d\'abord être vérifié avant la vente.');
      return;
    }

    const user = await firstValueFrom(this.store.select(selectAuthUser).pipe(take(1)));
    if (!user) {
      await this.presentErrorAlert('Erreur', 'Utilisateur non identifié');
      return;
    }

    const vm = this.vm;

    const creditBlockMessage = await this.validateCreditAvailability(vm.client!);
    if (creditBlockMessage) {
      await this.presentErrorAlert('Crédit Existant', creditBlockMessage);
      return;
    }

    // --- Construction des articles directement depuis vm.quantities + DB ---
    // On ne passe PLUS par le store/cache pour construire les articles.
    // vm.quantities est la source de vérité : c'est ce que l'utilisateur a sélectionné.
    const selectedArticleIds = Object.keys(vm.quantities).filter(id => vm.quantities[id] > 0);

    if (selectedArticleIds.length === 0) {
      await this.presentErrorAlert('Sélection vide', 'Veuillez sélectionner au moins un article.');
      return;
    }

    // Récupération directe depuis la DB locale — pas de dépendance au store
    let articlesFromDb: Article[];
    try {
      articlesFromDb = await this.articleRepository.findByIds(selectedArticleIds);
    } catch (dbError) {
      this.log.error('[NewDistributionPage] Échec de la récupération des articles depuis la DB', dbError);
      await this.presentErrorAlert('Erreur', 'Impossible de charger les articles sélectionnés. Veuillez réessayer.');
      return;
    }

    // Vérification de cohérence : tous les articles doivent être trouvés en DB
    if (articlesFromDb.length !== selectedArticleIds.length) {
      const foundIds = new Set(articlesFromDb.map(a => a.id));
      const missingIds = selectedArticleIds.filter(id => !foundIds.has(id));
      this.log.error('[NewDistributionPage] Articles introuvables en DB', { missingIds });
      await this.presentErrorAlert(
        'Erreur de sélection',
        `${missingIds.length} article(s) introuvable(s) en base locale. Veuillez rafraîchir et re-sélectionner.`
      );
      return;
    }

    const articlesPayload = articlesFromDb.map(article => ({
      articleId: article.id,
      quantity: vm.quantities[article.id],
      substitutedFromArticleId: this.substitutedFromByArticle[article.id] ?? null
    }));
    // --- Fin construction articles ---

    const adjustedAdvance = vm.adjustedAdvance;
    const remainingAmount = vm.totalAmount - adjustedAdvance;
    const dailyPayment = vm.dailyPayment;
    const paymentPeriod = vm.paymentPeriod;

    const startDate = new Date();
    const endDate = new Date(startDate);
    endDate.setDate(startDate.getDate() + paymentPeriod);

    const distributionData: Record<string, unknown> = {
      creditId: undefined,
      clientId: vm.client!.id,
      client: vm.client,
      articles: articlesPayload,
      totalAmount: vm.totalAmount,
      advance: adjustedAdvance,
      paidAmount: adjustedAdvance,
      remainingAmount: remainingAmount,
      dailyPayment: dailyPayment,
      startDate: startDate.toISOString(),
      endDate: endDate.toISOString(),
      type: 'CLIENT'
    };

    if (this.showCreditPurposeSelector) {
      distributionData['creditPurpose'] = this.creditPurpose;
    }

    this.log.log('[NewDistributionPage] Confirming distribution');
    console.log('[NewDistributionPage] Confirming distribution', distributionData);

    const loading = await this.loadingController.create({
      message: 'Création de la distribution...',
      duration: 10000
    });
    await loading.present();

    this.actions$.pipe(
      ofType(DistributionActions.createDistributionSuccess, DistributionActions.createDistributionFailure),
      take(1)
    ).subscribe(async action => {
      await loading.dismiss();
      if (action.type === DistributionActions.createDistributionFailure.type) {
        const failureAction = action as ReturnType<typeof DistributionActions.createDistributionFailure>;
        await this.presentErrorAlert('Erreur', failureAction.error);
      }
    });

    // Après le voile : la demande de mot de passe du jour doit pouvoir le fermer avant de s'ouvrir.
    this.store.dispatch(DistributionActions.createDistribution({ distributionData }));
  }

  goBack() {
    this.router.navigate(['/tabs/distributions']);
  }


}
