import { ChangeDetectionStrategy, Component, OnInit, OnDestroy, ChangeDetectorRef, ViewChild, Optional } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { Store } from '@ngrx/store';
import { Observable, Subject } from 'rxjs';
import { ClientView } from 'src/app/models/client-view.model';
import { ClientRepositoryExtensions, ClientRepositoryFilters } from 'src/app/core/repositories/client.repository.extensions';
import { selectPaginatedClientViews, selectClientPaginationHasMore, selectClientPaginationLoading } from 'src/app/store/client/client.selectors';
import * as ClientActions from 'src/app/store/client/client.actions';
import { FormControl } from '@angular/forms';
import { filter, take, takeUntil, debounceTime, distinctUntilChanged, withLatestFrom } from 'rxjs/operators';
import { selectAuthUser } from 'src/app/store/auth/auth.selectors';
import { DomSanitizer, SafeUrl } from '@angular/platform-browser';
import { LoggerService } from '../../core/services/logger.service';
import { ActionSheetController, AlertController, IonContent, IonInfiniteScroll, ToastController } from '@ionic/angular';
import { Filesystem, Directory } from '@capacitor/filesystem';
import { preferLocalPhotoPath, resolveClientPhotoSrc } from '../../core/utils/client-photo-display.util';
import { ClientValidationRulesService } from '../../core/services/client-validation-rules.service';
import { ClientService } from '../../core/services/client.service';
import { isClientDormant } from '../../core/utils/client-validation.util';

@Component({
  selector: 'app-clients',
  templateUrl: './clients.page.html',
  styleUrls: ['./clients.page.scss'],
  standalone: false,
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ClientsPage implements OnInit, OnDestroy {
  @ViewChild(IonInfiniteScroll) infiniteScroll!: IonInfiniteScroll;
  @ViewChild(IonContent) content!: IonContent;

  private destroy$ = new Subject<void>();
  private basePath: string = '';
  /** Re-export for template. */
  preferLocalPhotoPath = preferLocalPhotoPath;
  isClientDormant = isClientDormant;

  paginatedClients$: Observable<ClientView[]>;
  isLoading$: Observable<boolean>;
  hasMore$: Observable<boolean>;

  searchControl = new FormControl('');
  activeFilter = 'all';
  /** RG-18 : vue « Clients 2027 » active par défaut à chaque ouverture. */
  lifecycleTab: 'active2027' | 'existing' = 'active2027';
  activeCycleYear = 2027;
  activeCount = 0;
  existingCount = 0;

  constructor(
    private store: Store,
    private router: Router,
    private sanitizer: DomSanitizer,
    private log: LoggerService,
    private actionSheetCtrl: ActionSheetController,
    private cdr: ChangeDetectorRef,
    @Optional() private route?: ActivatedRoute,
    @Optional() private clientRepoExt?: ClientRepositoryExtensions,
    @Optional() private validationRulesService?: ClientValidationRulesService,
    @Optional() private clientService?: ClientService,
    @Optional() private alertCtrl?: AlertController,
    @Optional() private toastCtrl?: ToastController
  ) {
    this.paginatedClients$ = this.store.select(selectPaginatedClientViews);
    this.isLoading$ = this.store.select(selectClientPaginationLoading);
    this.hasMore$ = this.store.select(selectClientPaginationHasMore);
  }

  async ngOnInit() {
    try {
      const { uri } = await Filesystem.getUri({
        path: '',
        directory: Directory.ExternalStorage
      });
      this.basePath = uri;
      this.cdr.markForCheck();
    } catch (e) {
      console.warn('Error getting base path:', e);
    }

    if (this.validationRulesService) {
      const rules = await this.validationRulesService.loadFromLocalCache();
      this.activeCycleYear = rules.activeCycleYear || 2027;
      this.cdr.markForCheck();
    }

    // Handle Search
    this.searchControl.valueChanges.pipe(
      takeUntil(this.destroy$),
      debounceTime(400),
      distinctUntilChanged()
    ).subscribe(query => {
      this.refreshList(query || '');
    });
  }

  ionViewWillEnter() {
    const requestedTab = this.route?.snapshot.queryParamMap.get('tab');
    this.lifecycleTab = requestedTab === 'existing' ? 'existing' : 'active2027';
    this.refreshList(this.searchControl.value || '');
    this.refreshLifecycleCounts();
  }

  setLifecycleTab(tab: 'active2027' | 'existing') {
    if (this.lifecycleTab === tab) {
      return;
    }
    this.lifecycleTab = tab;
    this.activeFilter = 'all';
    void this.content?.scrollToTop(300);
    this.refreshList(this.searchControl.value || '');
    this.cdr.markForCheck();
  }

  private refreshLifecycleCounts(): void {
    if (!this.clientRepoExt) {
      return;
    }
    this.store.select(selectAuthUser).pipe(take(1)).subscribe(user => {
      if (user?.username) {
        void this.loadLifecycleCounts(user.username);
      }
    });
  }

  private async loadLifecycleCounts(username: string): Promise<void> {
    try {
      const counts = await this.clientRepoExt!.countLifecycleTabs(username);
      this.activeCount = counts.active2027;
      this.existingCount = counts.existing;
      this.cdr.markForCheck();
    } catch (err) {
      await this.log.log(`[ClientsPage] countLifecycleTabs error: ${err}`);
    }
  }

  refreshList(searchQuery: string) {
    this.store.select(selectAuthUser).pipe(take(1)).subscribe(user => {
      if (user && user.username) {
        this.store.dispatch(ClientActions.loadFirstPageClients({
          commercialUsername: user.username,
          pageSize: 20,
          filters: this.buildListFilters(searchQuery)
        }));
      }
    });
  }

  loadMore(event: any) {
    this.store.select(selectAuthUser).pipe(take(1)).subscribe(user => {
      if (user && user.username) {
        this.store.dispatch(ClientActions.loadNextPageClients({
          commercialUsername: user.username,
          filters: this.buildListFilters(this.searchControl.value || '')
        }));
      }
    });

    this.isLoading$.pipe(
      filter(loading => !loading),
      withLatestFrom(this.hasMore$),
      take(1)
    ).subscribe(([_, hasMore]) => {
      event.target.complete();
      if (!hasMore) {
        event.target.disabled = true;
      }
    });
  }

  setFilter(filterName: string) {
    this.activeFilter = filterName;
    this.content?.scrollToTop(500);
    this.refreshList(this.searchControl.value || '');
  }

  private buildListFilters(searchQuery: string): ClientRepositoryFilters {
    const filters: ClientRepositoryFilters = {
      lifecycleMode: this.lifecycleTab
    };

    if (searchQuery) {
      filters.searchQuery = searchQuery;
    }

    switch (this.activeFilter) {
      case 'credit':
        filters.hasActiveDistribution = true;
        break;
      case 'new':
        filters.isLocal = true;
        break;
      case 'quartier':
        filters.orderBy = 'quarter';
        break;
    }

    return filters;
  }

  openClientDetail(clientId: string) {
    this.router.navigate(['/client-detail', clientId]);
  }

  openClientRenewal(client: ClientView, event?: Event) {
    event?.stopPropagation();
    this.router.navigate(['/edit-client', client.id], { queryParams: { mode: 'renew' } });
  }

  /**
   * CH-06 A : Recherche exacte dans l'agence par numéro de téléphone ou pièce d'identité (en ligne).
   */
  async openAgencyLookupPrompt() {
    if (!this.alertCtrl || !this.validationRulesService || !this.clientService) {
      return;
    }
    const alert = await this.alertCtrl.create({
      header: "Rechercher dans l'agence",
      message: 'Saisissez un numéro de téléphone (8 chiffres) OU un numéro de pièce exact.',
      inputs: [
        { name: 'phone', type: 'tel', placeholder: 'Téléphone (ex. 90123456)' },
        { name: 'cardId', type: 'text', placeholder: 'Numéro de pièce (optionnel)' }
      ],
      buttons: [
        { text: 'Annuler', role: 'cancel' },
        {
          text: 'Rechercher',
          handler: (data) => {
            void this.executeAgencyLookup(data?.phone, data?.cardId);
            return true;
          }
        }
      ]
    });
    await alert.present();
  }

  private async executeAgencyLookup(phone?: string, cardId?: string) {
    if (!this.validationRulesService || !this.clientService) {
      return;
    }
    if (!phone?.trim() && !cardId?.trim()) {
      await this.presentToast('Renseignez un téléphone ou un numéro de pièce.', 'warning');
      return;
    }
    try {
      const result = await this.validationRulesService.lookupInAgency({ phone, cardId });
      if (result.outcome === 'CLAIMABLE' && result.client) {
        const user = await this.store.select(selectAuthUser).pipe(take(1)).toPromise();
        if (!user?.username) {
          return;
        }
        const saved = await this.clientService.claimClientFromAgency(result.client, user.username);
        await this.refreshLifecycleCounts();
        this.setLifecycleTab('existing');
        await this.presentToast('Client retrouvé : complétez sa fiche pour le renouveler.', 'success');
        this.router.navigate(['/edit-client', saved.id], { queryParams: { mode: 'renew' } });
      } else if (result.outcome === 'ASSIGNED_OTHER_COMMERCIAL') {
        const holder = result.assignedCommercialUsername || 'un autre commercial';
        const info = await this.alertCtrl?.create({
          header: 'Client déjà rattaché',
          message: `Ce client appartient déjà au portefeuille de ${holder}. Contactez votre gestionnaire pour une réaffectation.`,
          buttons: ['OK']
        });
        await info?.present();
      } else {
        await this.presentToast(result.message || "Aucun client trouvé dans l'agence.", 'medium');
      }
    } catch {
      await this.presentToast("Recherche agence impossible hors ligne. Connectez-vous pour rechercher dans l'agence.", 'warning');
    }
  }

  private async presentToast(message: string, color: string) {
    if (!this.toastCtrl) return;
    const toast = await this.toastCtrl.create({ message, duration: 3000, color, position: 'top' });
    await toast.present();
  }

  /**
   * Local FS first. HTTPS presigned URLs as plain strings; Capacitor paths trusted via util.
   */
  getPhotoUrl(localPath: string | undefined | null): string | SafeUrl {
    return resolveClientPhotoSrc(localPath, this.basePath, this.sanitizer);
  }

  ngOnDestroy() {
    this.destroy$.next();
    this.destroy$.complete();
  }

  async presentActionSheet() {
    const actionSheet = await this.actionSheetCtrl.create({
      header: 'Options',
      cssClass: 'elyk-action-sheet',
      buttons: [
        { text: "Rechercher dans l'agence", handler: () => { void this.openAgencyLookupPrompt(); } },
        { text: 'Clients à Recouvrer', handler: () => this.router.navigate(['/recovery-client-list']) },
        { text: 'Annuler', role: 'cancel' }
      ]
    });
    await actionSheet.present();
  }

  handleImageError(event: any) {
    if (event.target) {
      event.target.src = 'assets/icon/person-circle-outline.svg';
      event.target.onerror = null;
    }
  }

  trackByClientId(index: number, client: ClientView): string {
    return client.id;
  }
}
