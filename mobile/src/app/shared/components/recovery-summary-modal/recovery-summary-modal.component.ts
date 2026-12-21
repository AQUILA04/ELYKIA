import { Component, Input, OnInit } from '@angular/core';
import {
  IonButton,
  IonButtons,
  IonContent,
  IonFooter,
  IonHeader,
  IonIcon,
  IonTitle,
  IonToolbar,
  LoadingController,
  ModalController,
} from '@ionic/angular';
import { CommonModule } from '@angular/common';
import { QRCodeComponent } from 'angularx-qrcode';
import { Recovery } from '../../../models/recovery.model';
import { Distribution } from '../../../models/distribution.model';
import { Client } from '../../../models/client.model';
import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import localeFrExtra from '@angular/common/locales/extra/fr';
import { PdfService } from '../../../core/services/pdf.service';
import { computeRecoveryReceiptBalances } from '../../../core/services/printing.service';
import { LoggerService } from '../../../core/services/logger.service';
import { CompanyBrandingService } from '../../../core/services/company-branding.service';

registerLocaleData(localeFr, 'fr-FR', localeFrExtra);

@Component({
  selector: 'app-recovery-summary-modal',
  templateUrl: './recovery-summary-modal.component.html',
  styleUrls: ['./recovery-summary-modal.component.scss'],
  standalone: true,
  imports: [CommonModule, IonButton, IonButtons, IonContent, IonFooter, IonHeader, IonIcon, IonTitle, IonToolbar, QRCodeComponent],
})
export class RecoverySummaryModalComponent implements OnInit {

  @Input() recovery!: Recovery;
  @Input() distribution!: Distribution;
  @Input() client!: Client;

  qrCodeData: string = '';

  get previousRemainingAmount(): number {
    return computeRecoveryReceiptBalances(this.distribution, this.recovery.amount).previousRemainingAmount;
  }

  get newRemainingAmount(): number {
    return computeRecoveryReceiptBalances(this.distribution, this.recovery.amount).newRemainingAmount;
  }

  constructor(
    private modalController: ModalController,
    private loadingController: LoadingController,
    private pdfService: PdfService,
    private log: LoggerService,
    readonly branding: CompanyBrandingService,
  ) { }

  ngOnInit() {
    const receiptData = {
      type: 'Recouvrement',
      recoveryId: this.recovery.id,
      clientId: this.client.id,
      clientName: this.client.fullName,
      amount: this.recovery.amount,
      date: this.recovery.paymentDate,
      creditRef: this.distribution.reference
    };
    this.qrCodeData = JSON.stringify(receiptData);
  }

  async ionViewDidEnter() {
    setTimeout(async () => {
      const content = document.getElementById('receipt-content');
      if (content) {
        const loading = await this.loadingController.create({
          message: 'Enregistrement des données en cours...',
          backdropDismiss: false
        });
        await loading.present();
        try {
          await this.pdfService.saveReceipt(
            content,
            'recouvrement',
            this.recovery.id
          );
          void this.log.log(
            `[RecoverySummaryModal][PDF_SAVED] recoveryId=${this.recovery.id} amount=${this.recovery.amount} ` +
            `client=${this.client.id} paymentDate=${this.recovery.paymentDate}`
          );
          await loading.dismiss();
        } catch (e) {
          void this.log.error(`[RecoverySummaryModal][PDF_FAILED] recoveryId=${this.recovery.id}`, e);
          await loading.dismiss();
        }
      }
    }, 500);
  }

  dismiss() {
    this.modalController.dismiss();
  }

  print() {
    // TODO: Implement printing logic via NgRx Effect
    console.log('Printing receipt for recovery:', this.recovery.id);
    this.modalController.dismiss({ printed: true });
  }

}
