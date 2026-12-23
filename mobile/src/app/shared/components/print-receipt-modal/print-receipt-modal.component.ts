import { Component, Input, OnInit } from '@angular/core';
import { LoadingController, ModalController } from '@ionic/angular';
import { Store } from '@ngrx/store';
import { Distribution } from '../../../models/distribution.model';
import { Client } from '../../../models/client.model';
import { Article } from '../../../models/article.model';
import { User } from '../../../models/auth.model';
import { PrintableDistribution, PrintingService, formatClientDisplayName } from '../../../core/services/printing.service';
import * as DistributionActions from '../../../store/distribution/distribution.actions';
import { PdfService } from '../../../core/services/pdf.service';
import { receiptArticleName } from '../../../core/utils/receipt-article-name.util';

@Component({
  selector: 'app-print-receipt-modal',
  templateUrl: './print-receipt-modal.component.html',
  styleUrls: ['./print-receipt-modal.component.scss'],
  standalone: false,
})
export class PrintReceiptModalComponent implements OnInit {
  @Input() distribution!: Distribution;
  @Input() client!: Client;
  @Input() articles!: any[];
  @Input() commercial!: User;

  printableDistribution!: PrintableDistribution;
  qrCodeData: string = '';

  get clientDisplayName(): string {
    return formatClientDisplayName(this.printableDistribution?.client ?? this.client);
  }

  constructor(
    private modalController: ModalController,
    private loadingController: LoadingController,
    private store: Store,
    private pdfService: PdfService
  ) { }

  /** Même libellé à l'écran que sur le ticket imprimé. */
  readonly articleLabel = receiptArticleName;

  ngOnInit() {
    this.printableDistribution = {
      distribution: this.distribution,
      client: this.client,
      articles: this.articles,
      commercial: {
        name: this.commercial ? `${this.commercial.username}` : 'N/A',
        phone: '' // Phone not available in user model
      }
    };

    const receiptData = {
      type: 'Distribution',
      distributionId: this.distribution.id,
      reference: this.distribution.reference,
      clientId: this.client.id,
      clientName: formatClientDisplayName(this.client),
      totalAmount: this.distribution.totalAmount,
      advance: this.distribution.advance,
      remainingAmount: this.distribution.remainingAmount,
      dailyPayment: this.distribution.dailyPayment,
      date: this.distribution.createdAt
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
            'distribution',
            this.distribution.reference || `DIST-${this.distribution.id}`
          );
          await loading.dismiss();
        } catch (e) {
          console.error('Failed to auto-save PDF receipt', e);
          await loading.dismiss();
        }
      }
    }, 500);
  }

  dismiss() {
    this.modalController.dismiss();
  }

  print() {
    this.store.dispatch(DistributionActions.printReceipt({ printableDistribution: this.printableDistribution }));
    this.dismiss();
  }
}
