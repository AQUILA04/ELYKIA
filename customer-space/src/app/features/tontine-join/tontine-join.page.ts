import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule, ViewWillEnter } from '@ionic/angular';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { UserJournalService } from '../../core/telemetry/user-journal.service';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import {
  CustomerPackChoice,
  CustomerPackChoiceSlot,
  CustomerTontineJoinResponse,
  CustomerTontinePack,
  CustomerTontineSession,
  MobileMoneyRecipient,
} from '../../shared/models/customer.model';
import {
  createMobileMoneyPaymentForm,
  mobileMoneySubmitErrorMessage,
} from '../../shared/utils/mobile-money-form';
import { ElykOutlinedFieldComponent } from '../../shared/ui';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { MobileMoneyRecipientsCardComponent } from '../../shared/components/mobile-money-recipients-card/mobile-money-recipients-card.component';
import { PaymentProofPickerComponent } from '../../shared/components/payment-proof-picker/payment-proof-picker.component';
import { PaymentCollectionComponent } from '../../shared/components/payment-collection/payment-collection.component';
import { remainingSessionMonths as remainingMonthsUntil } from '../../shared/utils/tontine-progress.util';

const STAKE_SHORTCUTS = [100, 200, 500, 1000];
/** Numéro agence affiché si aucun destinataire Mixx/Moov n'est configuré. */
const FALLBACK_DEPOSIT_NUMBER = '96186822';

import { PackChoicesComponent } from '../../shared/components/pack-choices/pack-choices.component';
import { LayoutService } from '../../shared/layout/layout.service';
import { TontineJoinDesktopComponent } from './desktop/tontine-join-desktop.component';
@Component({
  selector: 'app-tontine-join',
  standalone: true,
  imports: [
    TontineJoinDesktopComponent,
    PackChoicesComponent,
    CommonModule,
    IonicModule,
    ReactiveFormsModule,
    RouterModule,
    MobileHeaderComponent,
    ElykOutlinedFieldComponent,
    MobileMoneyRecipientsCardComponent,
    PaymentProofPickerComponent,
    PaymentCollectionComponent,
  ],
  templateUrl: './tontine-join.page.html',
  styleUrls: ['./tontine-join.page.scss'],
})
export class TontineJoinPage implements ViewWillEnter {
  readonly layout = inject(LayoutService);
  private readonly journal = inject(UserJournalService);
  private readonly customerSession = inject(CustomerSessionService);
  readonly stakeShortcuts = STAKE_SHORTCUTS;
  session: CustomerTontineSession | null = null;
  joinableSessions: CustomerTontineSession[] = [];
  publishedPacks: CustomerTontinePack[] = [];
  selectedPackId: number | null = null;
  /** Personnalisations faites à l'écran, par pack ; sans elles le serveur retient les défauts. */
  private readonly packChoices = new Map<number, CustomerPackChoice[]>();
  /** Postes du pack choisi avec l'article retenu. */
  selectedSlots: CustomerPackChoiceSlot[] = [];
  stakeForm: FormGroup;
  paymentForm: FormGroup;
  includeInitialPayment = false;
  showManualPayment = true;
  automaticSelection: { network: string; phone: string } | null = null;
  recipients: MobileMoneyRecipient | null = null;
  recipientsLoading = false;
  recipientsError = '';
  isLoadingSession = true;
  isSubmitting = false;
  error = '';
  success: CustomerTontineJoinResponse | null = null;
  selectedShortcut: number | null = 100;
  feePaying = false;
  feeError = '';
  feePaymentStatus = '';

  get membershipFee(): number {
    // Après l'envoi, le montant dû est celui enregistré sur la demande, pas le tarif courant de la session.
    return Number(this.success?.membershipFeeAmount ?? this.session?.membershipFeeAmount ?? 0);
  }

  get isRenewalRequired(): boolean { return this.customerSession.requiresRenewal; }

  constructor(
    private api: CustomerApiService,
    private router: Router,
    private route: ActivatedRoute,
    private fb: FormBuilder,
  ) {
    this.stakeForm = this.fb.group({
      dailyStake: [100, [Validators.required, Validators.min(100)]],
    });
    this.paymentForm = createMobileMoneyPaymentForm(this.fb);
  }

  /** Reconfirme côté backend que l'utilisateur n'est pas déjà membre avant le formulaire. */
  ionViewWillEnter(): void {
    if (this.success) {
      return;
    }
    void this.loadSession();
  }

  async loadSession(): Promise<void> {
    this.isLoadingSession = true;
    this.error = '';
    try {
      try {
        const dashboard = await firstValueFrom(this.api.getDashboard());
        this.customerSession.updateActivationStatus(dashboard.activationStatus);
      } catch {
        // Le garde serveur reste la référence si le tableau de bord ne répond pas.
      }
      // Toujours confirmer côté backend avant d'afficher le formulaire d'inscription.
      const requestedId = this.route.snapshot.queryParamMap.get('sessionId');
      try {
        this.joinableSessions = await firstValueFrom(this.api.listJoinableTontineSessions());
      } catch {
        this.joinableSessions = [];
      }
      const picked = requestedId
        ? this.joinableSessions.find(item => item.id === requestedId)
        : undefined;
      this.session = picked || await firstValueFrom(this.api.getCurrentTontineSession());
      if (this.session.alreadyMember && this.session.memberId && !requestedId) {
        void this.router.navigate(['/tontines', this.session.memberId], { replaceUrl: true });
        return;
      }
      if (this.session.pendingMembershipRequest) {
        this.error = 'Votre demande d’adhésion est déjà en attente de validation.';
      } else if (!this.session.joinable) {
        this.error = 'Aucune session de tontine ouverte.';
      }
      const min = this.session.minDailyStake || 100;
      this.stakeForm.get('dailyStake')?.setValidators([Validators.required, Validators.min(min)]);
      this.stakeForm.patchValue({ dailyStake: Math.max(100, min) });
      this.selectedShortcut = 100;
      // Précharger les numéros pour afficher la destination du premier dépôt.
      void this.loadRecipients();
      if (this.session.joinable) {
        void this.loadPublishedPacks();
      }
    } catch {
      this.error = 'Impossible de charger la session.';
    } finally {
      this.isLoadingSession = false;
    }
  }

  private async loadPublishedPacks(): Promise<void> {
    if (typeof this.api.getPublishedTontinePacks !== 'function') {
      this.publishedPacks = [];
      return;
    }
    try {
      const sessionId = this.session?.id ? Number(this.session.id) : undefined;
      this.publishedPacks = await firstValueFrom(this.api.getPublishedTontinePacks(sessionId));
      const requestedPack = Number(this.route.snapshot.queryParamMap.get('packId'));
      const pack = this.publishedPacks.find((item) => item.id === requestedPack);
      if (pack) {
        this.selectPack(pack);
      }
    } catch {
      this.publishedPacks = [];
    }
  }

  setPackChoices(choices: CustomerPackChoice[]): void {
    if (this.selectedPackId == null) {
      return;
    }
    this.packChoices.set(this.selectedPackId, choices);
    this.refreshSelectedSlots();
  }

  private refreshSelectedSlots(): void {
    const pack = this.publishedPacks.find((item) => item.id === this.selectedPackId) ?? null;
    const chosen = pack ? this.packChoices.get(pack.id) ?? [] : [];
    this.selectedSlots = (pack?.items ?? []).map((item) => ({
      packItemId: item.id,
      slotLabel: item.slotLabel || item.articleName,
      articleId: chosen.find((c) => c.packItemId === item.id)?.articleId ?? item.articleId,
      articleName: item.articleName,
      defaultArticleId: item.articleId,
      variants: item.variants ?? [],
    }));
  }

  selectPack(pack: CustomerTontinePack | null): void {
    this.selectedPackId = pack ? pack.id : null;
    this.refreshSelectedSlots();
    if (pack && pack.associatedDailyStake > 0) {
      this.stakeForm.patchValue({ dailyStake: pack.associatedDailyStake });
      this.stakeForm.get('dailyStake')?.disable({ emitEvent: false });
      this.selectedShortcut = this.stakeShortcuts.includes(pack.associatedDailyStake)
        ? pack.associatedDailyStake
        : null;
    } else {
      this.stakeForm.get('dailyStake')?.enable({ emitEvent: false });
    }
  }

  selectSession(session: CustomerTontineSession): void {
    this.session = session;
    this.error = session.joinable ? '' : 'Cette session n’accepte plus d’inscription.';
  }

  sessionTitle(session: CustomerTontineSession | null): string {
    if (!session) {
      return 'Inscription tontine';
    }
    return session.name || (session.year ? `Session ${session.year}` : 'Inscription tontine');
  }

  get dailyStake(): number {
    return Number(this.stakeForm.getRawValue().dailyStake) || 0;
  }

  /** Un mois tontine compte toujours 31 jours de mise. */
  get monthlyEstimate(): number {
    return this.dailyStake * 31;
  }

  /**
   * Mois restants jusqu'à la fin de session : durée réelle, sans plafond à 10.
   * Le serveur calcule avec l'horloge Africa/Lome ; le repli local reprend la même règle.
   */
  get remainingSessionMonths(): number {
    if (typeof this.session?.remainingSessionMonths === 'number') {
      return Math.max(0, this.session.remainingSessionMonths);
    }
    return remainingMonthsUntil(this.session?.startDate, this.session?.endDate, new Date());
  }

  /** Estimation totale = mois restants × 31 × mise journalière. */
  get sessionEstimate(): number {
    return this.remainingSessionMonths * this.monthlyEstimate;
  }

  /**
   * Numéro d'envoi du premier dépôt : Mixx, sinon Moov, sinon numéro agence par défaut.
   */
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

  selectShortcut(amount: number): void {
    this.selectedShortcut = amount;
    this.stakeForm.patchValue({ dailyStake: amount });
    if (this.includeInitialPayment) {
      this.paymentForm.patchValue({ mobileMoneyAmount: amount });
    }
  }

  onStakeInput(): void {
    const value = this.dailyStake;
    this.selectedShortcut = this.stakeShortcuts.includes(value) ? value : null;
    if (this.includeInitialPayment && value >= 100) {
      this.paymentForm.patchValue({ mobileMoneyAmount: value });
    }
  }

  async toggleInitialPayment(enabled: boolean): Promise<void> {
    this.includeInitialPayment = enabled;
    if (!enabled) {
      return;
    }
    this.paymentForm.patchValue({ mobileMoneyAmount: this.dailyStake || 100 });
    await this.loadRecipients();
  }

  async loadRecipients(): Promise<void> {
    this.recipientsLoading = true;
    this.recipientsError = '';
    try {
      this.recipients = await firstValueFrom(this.api.getTontineJoinRecipients());
    } catch {
      this.recipientsError = 'Impossible de charger les numéros de paiement.';
    } finally {
      this.recipientsLoading = false;
    }
  }

  canSubmit(): boolean {
    if (this.isRenewalRequired || this.stakeForm.invalid || this.isSubmitting || !this.session?.joinable) {
      return false;
    }
    if (this.includeInitialPayment && this.showManualPayment && this.paymentForm.invalid) {
      return false;
    }
    if (this.includeInitialPayment && !this.showManualPayment && !this.automaticSelection) {
      return false;
    }
    return true;
  }

  async submit(): Promise<void> {
    if (!this.canSubmit()) {
      this.stakeForm.markAllAsTouched();
      if (this.includeInitialPayment) {
        this.paymentForm.markAllAsTouched();
      }
      return;
    }
    this.isSubmitting = true;
    this.error = '';
    try {
      const payload: {
        sessionId?: number;
        dailyStake: number;
        tontinePackId?: number;
        packChoices?: Array<{ packId: number; packItemId: number; articleId: number }>;
        initialPayment?: {
          mobileMoneyPhone: string;
          mobileMoneyAmount: number;
          mobileMoneyReference: string;
          notes?: string;
          paymentProofId?: number | null;
        };
        automaticInitialPayment?: { network: string; phone: string };
        membershipFeeAmount?: number;
      } = { dailyStake: this.dailyStake };
      if (this.session?.id) {
        payload.sessionId = Number(this.session.id);
      }
      if (this.selectedPackId != null) {
        payload.tontinePackId = this.selectedPackId;
        const packId = this.selectedPackId;
        const chosen = this.packChoices.get(packId) ?? [];
        if (chosen.length) {
          payload.packChoices = chosen.map((c) => ({ packId, ...c }));
        }
      }
      payload.membershipFeeAmount = this.membershipFee;
      this.success = await firstValueFrom(this.api.joinTontineSession(payload));
      this.feePaymentStatus = this.success.membershipFeeStatus || '';
      this.journal.track('TONTINE_JOIN', 'BUSINESS', {
        dailyStake: this.dailyStake,
        withInitialPayment: this.includeInitialPayment,
      });
    } catch (e: unknown) {
      this.error = mobileMoneySubmitErrorMessage(e, 'Impossible de finaliser l’inscription.');
    } finally {
      this.isSubmitting = false;
    }
  }

  async payMembershipFee(): Promise<void> {
    if (!this.success?.requestId || this.membershipFee <= 0) {
      return;
    }
    this.feePaying = true;
    this.feeError = '';
    try {
      if (!this.showManualPayment && !this.automaticSelection) {
        this.feeError = 'Choisissez le réseau et le numéro pour payer le droit d’entrée.';
        return;
      }
      if (!this.showManualPayment && this.automaticSelection) {
        const started = await firstValueFrom(this.api.startMembershipFeePayment({
          requestId: this.success.requestId,
          network: this.automaticSelection.network,
          phone: this.automaticSelection.phone,
        }));
        const refreshed = started.submissionId
          ? await firstValueFrom(this.api.membershipFeePaymentStatus(started.submissionId))
          : started;
        this.feePaymentStatus = refreshed.status === 'VALIDE' ? 'COLLECTED' : (refreshed.status || 'IN_PROGRESS');
      } else {
        const phone = String(this.paymentForm.value.mobileMoneyPhone || '');
        const reference = String(this.paymentForm.value.mobileMoneyReference || '');
        if (!phone.trim() || !reference.trim()) {
          this.feeError = 'Indiquez le numéro d’envoi et la référence du paiement.';
          return;
        }
        const declared = await firstValueFrom(this.api.declareMembershipFee({
          requestId: this.success.requestId,
          mobileMoneyPhone: phone,
          mobileMoneyReference: reference,
        }));
        this.feePaymentStatus = declared.status;
      }
    } catch (e: unknown) {
      this.feeError = mobileMoneySubmitErrorMessage(e, 'Le droit d’entrée n’a pas pu être payé.');
    } finally {
      this.feePaying = false;
    }
  }

  goToTontine(): void {
    if (this.success?.memberId) {
      void this.router.navigate(['/tontines', this.success.memberId]);
      return;
    }
    void this.router.navigate(['/tontines']);
  }

  goHome(): void {
    void this.router.navigate(['/dashboard']);
  }

  goBack(): void {
    void this.router.navigate(['/tontines']);
  }

  fieldError(controlName: string, form: FormGroup = this.paymentForm): string {
    const control = form.get(controlName);
    if (!control || !control.touched || !control.invalid) {
      return '';
    }
    if (control.hasError('required')) {
      return 'Ce champ est obligatoire.';
    }
    if (control.hasError('min')) {
      return 'Montant minimum : 100 FCFA.';
    }
    return 'Valeur invalide.';
  }
}
