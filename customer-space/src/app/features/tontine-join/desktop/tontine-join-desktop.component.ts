
import { Component, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormGroup, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import {
  CustomerTontineJoinResponse,
  CustomerPackChoice,
  CustomerPackChoiceSlot,
  CustomerTontinePack,
  CustomerTontineSession,
  MobileMoneyRecipient,
} from '../../../shared/models/customer.model';
import { ElykDesktopPageComponent, ElykOutlinedFieldComponent } from '../../../shared/ui';
import { MobileMoneyRecipientsCardComponent } from '../../../shared/components/mobile-money-recipients-card/mobile-money-recipients-card.component';
import { PaymentProofPickerComponent } from '../../../shared/components/payment-proof-picker/payment-proof-picker.component';
import { PaymentCollectionComponent } from '../../../shared/components/payment-collection/payment-collection.component';

import { PackChoicesComponent } from '../../../shared/components/pack-choices/pack-choices.component';

@Component({
  selector: 'app-tontine-join-desktop',
  standalone: true,
  imports: [
    PackChoicesComponent,
    CommonModule, ReactiveFormsModule, IonicModule, RouterModule,
    ElykDesktopPageComponent, ElykOutlinedFieldComponent, MobileMoneyRecipientsCardComponent,
    PaymentProofPickerComponent,
    PaymentCollectionComponent,
  ],
  templateUrl: './tontine-join-desktop.component.html',
  styleUrls: ['./tontine-join-desktop.component.scss'],
})
export class TontineJoinDesktopComponent {
  readonly stakeShortcuts = input<number[]>([]);
  readonly session = input<CustomerTontineSession | null>(null);
  readonly stakeForm = input.required<FormGroup>();
  readonly paymentForm = input.required<FormGroup>();
  readonly includeInitialPayment = input(false);
  readonly showManualPayment = input(true);
  readonly dailyStake = input(0);
  readonly manualActive = output<boolean>();
  readonly selectionChange = output<{ network: string; phone: string } | null>();
  readonly recipients = input<MobileMoneyRecipient | null>(null);
  readonly recipientsLoading = input(false);
  readonly recipientsError = input('');
  readonly isLoadingSession = input(false);
  readonly isSubmitting = input(false);
  readonly renewalRequired = input(false);
  readonly error = input('');
  readonly success = input<CustomerTontineJoinResponse | null>(null);
  readonly membershipFee = input(0);
  readonly feePaymentStatus = input('');
  readonly feeError = input('');
  readonly feePaying = input(false);
  readonly selectedShortcut = input<number | null>(null);
  readonly depositDestinationNumber = input('');
  readonly estimatedTotal = input(0);
  readonly estimatedMonths = input(0);
  readonly monthlyEstimate = input(0);
  readonly publishedPacks = input<CustomerTontinePack[]>([]);
  readonly selectedPackId = input<number | null>(null);
  readonly selectedSlots = input<CustomerPackChoiceSlot[]>([]);
  readonly packChosen = output<CustomerPackChoice[]>();
  readonly back = output<void>();
  readonly selectShortcut = output<number>();
  readonly selectPack = output<CustomerTontinePack | null>();
  readonly togglePayment = output<boolean>();
  readonly submit = output<void>();
  readonly goDetail = output<void>();
  readonly payFee = output<void>();
}
