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

const STAKE_SHORTCUTS = [100, 200, 500, 1000];
/** Numéro agence affiché si aucun destinataire Mixx/Moov n'est configuré. */
const FALLBACK_DEPOSIT_NUMBER = '96186822';

import { LayoutService } from '../../shared/layout/layout.service';
import { TontineJoinDesktopComponent } from './desktop/tontine-join-desktop.component';
@Component({
  selector: 'app-tontine-join',
  standalone: true,
  imports: [
    TontineJoinDesktopComponent,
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
      if (!this.session.joinable) {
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

  selectPack(pack: CustomerTontinePack | null): void {
    this.selectedPackId = pack ? pack.id : null;
    if (pack && pack.associatedDailyStake > 0) {
      this.stakeForm.patchValue({ dailyStake: pack.associatedDailyStake });
      this.selectedShortcut = this.stakeShortcuts.includes(pack.associatedDailyStake)
        ? pack.associatedDailyStake
        : null;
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
    return Number(this.stakeForm.value.dailyStake) || 0;
  }

  /** Un mois tontine compte toujours 31 jours de mise. */
  get monthlyEstimate(): number {
    return this.dailyStake * 31;
  }

  /**
   * Mois restants jusqu'à la fin de session (même règle que le carnet mobile) :
   * début = max(aujourd'hui, début de session), fin = fin de session, plafond 10.
   */
  get remainingSessionMonths(): number {
    if (!this.session?.startDate || !this.session?.endDate) {
      return 0;
    }
    const today = this.startOfLocalDay(new Date());
    const sessionStart = this.parseLocalDate(this.session.startDate);
    const sessionEnd = this.parseLocalDate(this.session.endDate);
    if (!sessionStart || !sessionEnd) {
      return 0;
    }
    const effectiveStart = today.getTime() > sessionStart.getTime() ? today : sessionStart;
    if (effectiveStart.getTime() > sessionEnd.getTime()) {
      return 0;
    }
    let months = (sessionEnd.getFullYear() - effectiveStart.getFullYear()) * 12
      + (sessionEnd.getMonth() - effectiveStart.getMonth())
      + 1;
    return Math.max(0, Math.min(10, months));
  }

  /** Estimation totale = mois restants × 31 × mise journalière. */
  get sessionEstimate(): number {
    return this.remainingSessionMonths * this.monthlyEstimate;
  }

  private parseLocalDate(iso: string): Date | null {
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso);
    if (!match) {
      const d = new Date(iso);
      return Number.isNaN(d.getTime()) ? null : this.startOfLocalDay(d);
    }
    return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
  }

  private startOfLocalDay(d: Date): Date {
    return new Date(d.getFullYear(), d.getMonth(), d.getDate());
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
        initialPayment?: {
          mobileMoneyPhone: string;
          mobileMoneyAmount: number;
          mobileMoneyReference: string;
          notes?: string;
          paymentProofId?: number | null;
        };
        automaticInitialPayment?: { network: string; phone: string };
      } = { dailyStake: this.dailyStake };
      if (this.session?.id) {
        payload.sessionId = Number(this.session.id);
      }
      if (this.selectedPackId != null) {
        payload.tontinePackId = this.selectedPackId;
      }
      if (this.includeInitialPayment && !this.showManualPayment && this.automaticSelection) {
        payload.automaticInitialPayment = this.automaticSelection;
      } else if (this.includeInitialPayment) {
        payload.initialPayment = {
          mobileMoneyPhone: this.paymentForm.value.mobileMoneyPhone,
          mobileMoneyAmount: this.paymentForm.value.mobileMoneyAmount,
          mobileMoneyReference: this.paymentForm.value.mobileMoneyReference,
          notes: this.paymentForm.value.notes || undefined,
          paymentProofId: this.paymentForm.value.paymentProofId,
        };
      }
      this.success = await firstValueFrom(this.api.joinTontineSession(payload));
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

  goToTontine(): void {
    if (!this.success?.memberId) {
      return;
    }
    void this.router.navigate(['/tontines', this.success.memberId]);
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
