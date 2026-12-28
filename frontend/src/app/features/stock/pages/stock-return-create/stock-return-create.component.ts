import { Component, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { StockReturnService } from '../../services/stock-return.service';
import { CommercialStockService } from '../../services/commercial-stock.service';
import { AuthService } from '@features/auth/service/auth.service';
import { UserService } from '@features/user/service/user.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import { ToastrService } from 'ngx-toastr';
import { NgxSpinnerService } from 'ngx-spinner';
import { ClientService } from '@features/client/service/client.service';
import { ActivatedRoute, Router } from '@angular/router';
import { StockChannel } from '../../models/stock-channel';
import { StockChannelService } from '../../services/stock-channel.service';
import { StockTontineReturnService } from '@features/stock-tontine/services/stock-tontine-return.service';
import { TontineStockService } from '@features/stock-tontine/services/tontine-stock.service';
import { UnifiedStockWriteService } from '../../services/unified-stock-write.service';

@Component({
  selector: 'app-stock-return-create',
  templateUrl: './stock-return-create.component.html',
  styleUrls: ['./stock-return-create.component.scss'],
  standalone: false
})
export class StockReturnCreateComponent implements OnInit {

  form: FormGroup;
  availableStockItems: any[] = [];
  currentUser: any;
  commercials: any[] = [];
  selectedCommercial: string | null = null;
  isStoreKeeper: boolean = false;
  channel: StockChannel = 'credit';

  constructor(
    private fb: FormBuilder,
    private stockReturnService: StockReturnService,
    private tontineReturnService: StockTontineReturnService,
    private commercialStockService: CommercialStockService,
    private tontineStockService: TontineStockService,
    private authService: AuthService,
    private userService: UserService,
    private router: Router,
    private route: ActivatedRoute,
    private stockChannel: StockChannelService,
    private toastr: ToastrService,
    private spinner: NgxSpinnerService,
    private clientService: ClientService,
    private unifiedStockWrite: UnifiedStockWriteService
  ) {
    this.form = this.fb.group({
      items: [[], Validators.required]
    });
  }

  ngOnInit(): void {
    this.route.queryParamMap.subscribe(params => {
      const next = this.stockChannel.resolve(params.get('channel'));
      const changed = this.channel !== next;
      this.channel = next;
      if (params.get('channel') !== next) {
        this.router.navigate([], {
          relativeTo: this.route,
          queryParams: { channel: next },
          queryParamsHandling: 'merge',
          replaceUrl: true
        });
        return;
      }
      this.stockChannel.remember(next);
      if (changed && this.selectedCommercial) {
        this.form.patchValue({ items: [] });
        this.loadAvailableStock(this.selectedCommercial);
      }
    });

    this.currentUser = this.authService.getCurrentUser();
    this.isStoreKeeper = this.userService.hasProfile(UserProfile.STOREKEEPER) || this.userService.hasProfile(UserProfile.ADMIN);

    if (this.isStoreKeeper) {
      this.loadCommercials();
    } else {
      this.selectedCommercial = this.currentUser.username;
      this.loadAvailableStock(this.currentUser.username);
    }
  }

  loadCommercials(): void {
    this.spinner.show();
    this.clientService.getAgents().subscribe({
      next: (data) => {
        this.commercials = data;
        this.spinner.hide();
      },
      error: (error) => {
        console.error('Erreur lors du chargement des commerciaux', error);
        this.toastr.error('Erreur lors du chargement des commerciaux');
        this.spinner.hide();
      }
    });
  }

  searchCommercial = (term: string, item: any) => {
    return item.username.toLowerCase().includes(term.toLowerCase());
  }

  onCommercialSelected(): void {
    if (this.selectedCommercial) {
      this.loadAvailableStock(this.selectedCommercial);
    } else {
      this.availableStockItems = [];
    }
  }

  loadAvailableStock(username: string): void {
    if (this.channel === 'tontine') {
      this.loadTontineStock(username);
      return;
    }
    this.spinner.show();
    this.commercialStockService.getContinuousPositions(username, 'CREDIT', true).subscribe({
      next: (items) => {
        // Mapping pour le composant article-selector
        this.availableStockItems = items.map(item => ({
          id: item.articleId,
          articleName: `Article ${item.articleId}`,
          commercialName: `Article ${item.articleId}`,
          sellingPrice: item.currentSaleUnitPrice ?? 0,
          creditSalePrice: item.currentSaleUnitPrice ?? 0,
          stockQuantity: item.quantityOnHand,
          marque: '',
          model: ''
        }));
        this.spinner.hide();
      },
      error: () => {
        this.toastr.error('Erreur lors du chargement du stock');
        this.spinner.hide();
      }
    });
  }

  private loadTontineStock(username: string): void {
    this.spinner.show();
    this.commercialStockService.getContinuousPositions(username, 'TONTINE', true).subscribe({
      next: (items) => {
        this.availableStockItems = items.map((item) => ({
          id: item.articleId,
          articleName: `Article ${item.articleId}`,
          commercialName: `Article ${item.articleId}`,
          sellingPrice: item.currentSaleUnitPrice ?? 0,
          creditSalePrice: item.currentSaleUnitPrice ?? 0,
          stockQuantity: item.quantityOnHand,
          marque: '',
          model: ''
        }));
        this.spinner.hide();
      },
      error: () => {
        this.toastr.error('Erreur lors du chargement du stock');
        this.spinner.hide();
      }
    });
  }

  onSubmit() {
    if (this.form.invalid) {
      return;
    }

    const formValue = this.form.value;
    const stockReturn = {
      collector: this.selectedCommercial || this.currentUser.username,
      items: formValue.items.map((item: any) => {
        // Retrouver l'article original pour avoir les détails corrects
        const originalItem = this.availableStockItems.find(i => i.id === item.articleId);
        return {
          article: { id: item.articleId }, // Envoi de l'ID de l'article
          quantity: item.quantity
        };
      })
    };

    this.spinner.show();
    this.unifiedStockWrite.createReturn({
      commercialUsername: this.selectedCommercial || this.currentUser.username,
      activityType: this.channel === 'tontine' ? 'TONTINE' : 'CREDIT',
      items: formValue.items.map((item: any) => ({ articleId: item.articleId, quantity: item.quantity }))
    }).subscribe({
      next: () => {
        this.toastr.success('Retour créé avec succès');
        this.spinner.hide();
        this.router.navigate(['/stock/retours']);
      },
      error: (err) => {
        this.toastr.error(err.error?.message || 'Erreur lors de la création du retour');
        this.spinner.hide();
      }
    });
  }
}
