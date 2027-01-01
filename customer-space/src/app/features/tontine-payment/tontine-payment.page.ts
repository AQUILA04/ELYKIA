import { Component, OnInit , inject} from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule } from '@ionic/angular';
import { ReactiveFormsModule, FormBuilder, FormGroup } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { UserJournalService } from '../../core/telemetry/user-journal.service';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import {
  CustomerTontineContributionDetail,
  CustomerTontinePayment,
  MobileMoneyRecipient,
} from '../../shared/models/customer.model';
import {
  createMobileMoneyPaymentForm,
  mobileMoneySubmitErrorMessage,
} from '../../shared/utils/mobile-money-form';
import { MobileMoneyRecipientsCardComponent } from '../../shared/components/mobile-money-recipients-card/mobile-money-recipients-card.component';
import { ElykOutlinedFieldComponent } from '../../shared/ui';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { PaymentProofPickerComponent } from '../../shared/components/payment-proof-picker/payment-proof-picker.component';
import { PaymentCollectionComponent } from '../../shared/components/payment-collection/payment-collection.component';

const FALLBACK_DEPOSIT_NUMBER = '96186822';

/** Déclaration Mobile Money cotisation tontine. */
import { LayoutService } from '../../shared/layout/layout.service';
import { TontinePaymentDesktopComponent } from './desktop/tontine-payment-desktop.component';
@Component({
  selector: 'app-tontine-payment',
  standalone: true,
  imports: [
    TontinePaymentDesktopComponent,
    CommonModule,
    IonicModule,
    ReactiveFormsModule,
    RouterModule,
    MobileMoneyRecipientsCardComponent,
    MobileHeaderComponent,
    ElykOutlinedFieldComponent,
    PaymentProofPickerComponent,
    PaymentCollectionComponent,
  ],
  templateUrl: './tontine-payment.page.html',
  styleUrls: ['./tontine-payment.page.scss'],
})
export class TontinePaymentPage implements OnInit {
  readonly layout = inject(LayoutService);
  private readonly journal = inject(UserJournalService);
  form: FormGroup;
  recipients: MobileMoneyRecipient | null = null;
  recipientsError = '';
  recipientsLoading = true;
  error = '';
  isSubmitted = false;
  isLoading = false;
  expectedAmount = 0;
  memberId = '';
  showManual = true;
  member: CustomerTontineContributionDetail | null = null;
  recentPayments: CustomerTontinePayment[] = [];

  constructor(
    private api: CustomerApiService,
    private router: Router,
    private route: ActivatedRoute,
    private fb: FormBuilder,
  ) {
    this.form = createMobileMoneyPaymentForm(this.fb);
  }

  ngOnInit(): void {
    this.memberId = this.route.snapshot.params['id'] ?? '';
    this.expectedAmount = Number(this.route.snapshot.queryParamMap.get('amount') ?? 0);
    if (this.expectedAmount > 0) {
      this.form.patchValue({ mobileMoneyAmount: this.expectedAmount });
    }
    void this.loadRecipients();
    void this.loadMemberContext();
  }

  private async loadMemberContext(): Promise<void> {
    if (!this.memberId) {
      return;
    }
    try {
      this.member = await firstValueFrom(this.api.getTontineContributionById(this.memberId));
      if (this.expectedAmount <= 0 && this.member.dailyStake > 0 && !this.form.value.mobileMoneyAmount) {
        this.form.patchValue({ mobileMoneyAmount: this.member.dailyStake });
      }
    } catch {
      this.member = null;
    }
    try {
      const page = await firstValueFrom(this.api.getTontinePayments(this.memberId, 0, 5));
      this.recentPayments = page.items ?? [];
    } catch {
      this.recentPayments = [];
    }
  }

  /** Mixx → Moov → numéro agence par défaut si aucune config. */
  get memberIdNumber(): number {
    return Number(this.memberId);
  }

  get depositDestinationNumber(): string {
    const mixx = this.recipients?.mixxNumber?.trim();
    if (mixx) {
      return mixx;
    }
    const moov = this.recipients?.moovNumber?.trim();
    if (moov) {
      return moov;
    }
    return FALLBACK_DEPOSIT_NUMBER;
  }

  async loadRecipients(): Promise<void> {
    if (!this.memberId) {
      this.recipientsLoading = false;
      return;
    }
    this.recipientsLoading = true;
    this.recipientsError = '';
    try {
      this.recipients = await firstValueFrom(this.api.getTontineMobileMoneyRecipients(this.memberId));
    } catch {
      this.recipientsError = 'Impossible de charger les numéros de paiement.';
    } finally {
      this.recipientsLoading = false;
    }
  }

  async submit(): Promise<void> {
    if (this.form.invalid) return;
    this.isLoading = true;
    this.error = '';
    try {
      await firstValueFrom(this.api.submitTontineMobileMoneyPayment(this.memberId, {
        expectedAmount: this.expectedAmount || this.form.value.mobileMoneyAmount,
        ...this.form.value,
      }));
      // Le justificatif est rattaché à la déclaration : le sélecteur ne doit plus le supprimer.
      this.form.get('paymentProofId')?.setValue(null, { emitEvent: false });
      this.isSubmitted = true;
      this.journal.track('TONTINE_PAYMENT_SUBMITTED', 'BUSINESS', {
        memberId: this.memberId,
        amount: this.expectedAmount || this.form.value.mobileMoneyAmount,
      });
    } catch (e: unknown) {
      this.error = mobileMoneySubmitErrorMessage(e, 'Erreur lors de la soumission.');
    } finally {
      this.isLoading = false;
    }
  }

  goHome(): void {
    void this.router.navigate(['/dashboard']);
  }

  goTimeline(): void {
    void this.router.navigate(['/tontines', this.memberId, 'timeline']);
  }

  goBack(): void {
    void this.router.navigate(['/tontines', this.memberId]);
  }
}
