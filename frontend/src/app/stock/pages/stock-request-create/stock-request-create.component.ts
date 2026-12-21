import { Component, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { StockRequestService } from '../../services/stock-request.service';
import { AuthService } from 'src/app/auth/service/auth.service';
import { ToastrService } from 'ngx-toastr';
import { NgxSpinnerService } from 'ngx-spinner';
import { ClientService } from 'src/app/client/service/client.service';
import { UserService } from 'src/app/user/service/user.service';
import { UserProfile } from 'src/app/shared/models/user-profile.enum';
import { MonthEndCalculator } from '../../../shared/utils/month-end-calculator';
import { FeatureFlagService, FeatureFlags } from 'src/app/shared/service/feature-flag.service';
import { StockChannel } from '../../models/stock-channel';
import { StockChannelService } from '../../services/stock-channel.service';
import { StockTontineRequestService } from '../../../stock-tontine/services/stock-tontine-request.service';
import { createClientRequestId } from '../../utils/client-request-id.util';

@Component({
  selector: 'app-stock-request-create',
  templateUrl: './stock-request-create.component.html',
  styleUrls: ['./stock-request-create.component.scss']
})
export class StockRequestCreateComponent implements OnInit {

  form: FormGroup;
  agents: any[] = [];
  currentUser: any;

  daysUntilMonthEnd: number = -1;
  showMonthEndAlert: boolean = false;
  showNextMonthOption: boolean = false;
  forNextMonth: boolean = false;
  isSubmitting = false;
  isEditMode = false;
  requestId?: number;
  channel: StockChannel = 'credit';
  /** Conservé tant que la création tontine n'a pas abouti, pour qu'un nouvel essai réutilise la même clé. */
  tontineClientRequestId?: string;

  constructor(
    private fb: FormBuilder,
    private stockRequestService: StockRequestService,
    private authService: AuthService,
    private clientService: ClientService,
    private router: Router,
    private toastr: ToastrService,
    private spinner: NgxSpinnerService,
    private userService: UserService,
    private featureFlagService: FeatureFlagService,
    private route: ActivatedRoute,
    private stockChannel: StockChannelService,
    private tontineRequestService: StockTontineRequestService
  ) {
    this.form = this.fb.group({
      items: [[], Validators.required], // Changed to single control for ArticleSelector
      collector: [null, Validators.required]
    });
  }

  ngOnInit(): void {
    this.route.queryParamMap.subscribe(params => {
      const editing = !!this.route.snapshot.paramMap.get('id');
      const next = this.stockChannel.resolve(params.get('channel'));
      this.channel = editing ? 'credit' : next;
      this.ensureTontineClientRequestId();
      if (params.get('channel') !== this.channel) {
        this.router.navigate([], {
          relativeTo: this.route,
          queryParams: { channel: this.channel },
          queryParamsHandling: 'merge',
          replaceUrl: true
        });
      } else {
        this.stockChannel.remember(this.channel);
      }
    });

    this.calculateDaysUntilMonthEnd();
    this.currentUser = this.authService.getCurrentUser();
    this.loadAgents();

    if (this.userService.hasProfile(UserProfile.PROMOTER)) {
      this.form.patchValue({ collector: this.currentUser.username });
      this.form.get('collector')?.disable();
    }

    this.route.paramMap.subscribe(params => {
      const id = params.get('id');
      if (id) {
        this.isEditMode = true;
        this.requestId = +id;
        this.loadRequest(this.requestId);
      }
    });
  }

  loadRequest(id: number): void {
    this.spinner.show();
    this.stockRequestService.getById(id).subscribe({
      next: (req) => {
        const initialItems = req.items?.map(item => ({
          articleId: item.article?.id,
          quantity: item.quantity,
          article: item.article
        })) ?? [];

        this.form.patchValue({
          collector: req.collector,
          items: initialItems
        });
        this.spinner.hide();
      },
      error: (err) => {
        this.toastr.error('Erreur lors du chargement de la demande');
        this.spinner.hide();
      }
    });
  }

  calculateDaysUntilMonthEnd() {
    this.daysUntilMonthEnd = MonthEndCalculator.getDaysUntilMonthEnd();
    const isEndOfMonth = this.daysUntilMonthEnd <= 5 && this.daysUntilMonthEnd >= 0;
    this.showMonthEndAlert = isEndOfMonth && this.featureFlagService.isFeatureEnabled(FeatureFlags.EndOfMonthAlerts);
    this.showNextMonthOption = isEndOfMonth && this.featureFlagService.isFeatureEnabled(FeatureFlags.NextMonthStockCreation);
  }

  onSelectNextMonth(forNext: boolean) {
    this.forNextMonth = forNext;
  }

  loadAgents(): void {
    this.clientService.getAgents().subscribe(
      data => {
        this.agents = data;
      },
      error => {
        console.error('Erreur lors du chargement des agents', error);
        this.toastr.error('Erreur lors du chargement des agents');
      }
    );
  }

  searchAgent = (term: string, item: any) => {
    return item.username.toLowerCase().includes(term.toLowerCase());
  }

  // Removed direct FormArray manipulation methods (addItem, removeItem)

  onSubmit() {
    if (this.isSubmitting) {
      return;
    }

    if (this.form.invalid) {
      return;
    }

    this.isSubmitting = true;
    const formValue = this.form.getRawValue();
    // Backend ne lit que article.id puis recharge l'entité (createRequest / updateRequest).
    const items = formValue.items.map((item: any) => ({
      article: { id: item.articleId },
      quantity: item.quantity
    }));

    const request: any = {
      collector: formValue.collector,
      items: items
    };

    this.spinner.show();

    if (this.isEditMode && this.requestId) {
      this.stockRequestService.update(this.requestId, request as any).subscribe({
        next: (resp: any) => this.finishCreditWrite(resp, 'Demande modifiée avec succès', 'Erreur lors de la modification de la demande'),
        error: (error: any) => this.failWrite(error, 'Erreur lors de la modification de la demande')
      });
    } else if (this.channel === 'tontine') {
      this.ensureTontineClientRequestId();
      request.clientRequestId = this.tontineClientRequestId;
      this.tontineRequestService.create(request).subscribe({
        next: () => this.finishTontineWrite(),
        error: (error: any) => this.failWrite(error, 'Erreur lors de la création de la demande')
      });
    } else {
      const requestDto = {
        request: request,
        forNextMonth: this.forNextMonth
      };

      this.stockRequestService.create(requestDto).subscribe({
        next: (resp: any) => this.finishCreditWrite(resp, 'Demande créée avec succès', 'Erreur lors de la création de la demande'),
        error: (error: any) => this.failWrite(error, 'Erreur lors de la création de la demande')
      });
    }
  }

  private finishCreditWrite(resp: any, success: string, failure: string): void {
    if (resp && resp.statusCode && resp.statusCode !== 200) {
      this.toastr.error(resp.message || failure);
      this.spinner.hide();
      this.isSubmitting = false;
      return;
    }
    this.toastr.success(success);
    this.spinner.hide();
    this.router.navigate(['/stock/request'], { queryParams: { channel: 'credit' } });
  }

  private finishTontineWrite(): void {
    this.tontineClientRequestId = undefined;
    this.toastr.success('Demande créée avec succès');
    this.spinner.hide();
    this.router.navigate(['/stock/request'], { queryParams: { channel: 'tontine' } });
  }

  private ensureTontineClientRequestId(): void {
    if (this.channel === 'tontine' && !this.isEditMode && !this.tontineClientRequestId) {
      this.tontineClientRequestId = createClientRequestId();
    }
  }

  private failWrite(error: any, failure: string): void {
    this.toastr.error(error.error?.message || error.message || failure);
    this.spinner.hide();
    this.isSubmitting = false;
  }
}
