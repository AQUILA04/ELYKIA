import { CommonModule, DecimalPipe } from '@angular/common';
import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IonicModule, ToastController } from '@ionic/angular';
import {
  RmCarnetGapItem,
  RmHubApiService,
  RmPendingCashView,
  RmTontineEnrolmentItem,
} from '../../../core/services/rm/rm-hub-api.service';

@Component({
  selector: 'app-rm-hub',
  standalone: true,
  imports: [CommonModule, FormsModule, IonicModule, DecimalPipe],
  template: `
    <ion-header>
      <ion-toolbar color="primary">
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/rm-tabs/more"></ion-back-button>
        </ion-buttons>
        <ion-title>Espace RM Complet</ion-title>
      </ion-toolbar>
      <ion-toolbar>
        <ion-segment [(ngModel)]="activeSegment" (ionChange)="onSegmentChange()">
          <ion-segment-button value="visit"><ion-label>Visite/PTP</ion-label></ion-segment-button>
          <ion-segment-button value="cash"><ion-label>Caisse</ion-label></ion-segment-button>
          <ion-segment-button value="gaps"><ion-label>Écarts</ion-label></ion-segment-button>
          <ion-segment-button value="tontine"><ion-label>Tontine</ion-label></ion-segment-button>
        </ion-segment>
      </ion-toolbar>
    </ion-header>

    <ion-content class="ion-padding">
      @if (activeSegment === 'visit') {
        <ion-card>
          <ion-card-header>
            <ion-card-title>Consigner une visite / promesse (hors ligne)</ion-card-title>
          </ion-card-header>
          <ion-card-content>
            <ion-item>
              <ion-input label="ID Crédit" labelPlacement="stacked" type="number" [(ngModel)]="visitCreditId"></ion-input>
            </ion-item>
            <ion-item>
              <ion-select label="Canal" labelPlacement="stacked" [(ngModel)]="visitChannel">
                <ion-select-option value="FIELD_VISIT">Visite terrain</ion-select-option>
                <ion-select-option value="PHONE_CALL">Appel</ion-select-option>
                <ion-select-option value="WHATSAPP">WhatsApp</ion-select-option>
                <ion-select-option value="SMS">SMS</ion-select-option>
              </ion-select>
            </ion-item>
            <ion-item>
              <ion-select label="Issue" labelPlacement="stacked" [(ngModel)]="visitOutcome">
                <ion-select-option value="PROMISE_TO_PAY">Promesse de paiement</ion-select-option>
                <ion-select-option value="ABSENT">Absent</ion-select-option>
                <ion-select-option value="UNREACHABLE">Injoignable</ion-select-option>
                <ion-select-option value="REFUSAL">Refus</ion-select-option>
                <ion-select-option value="DISPUTE">Litige</ion-select-option>
                <ion-select-option value="MOVED">Déménagé</ion-select-option>
              </ion-select>
            </ion-item>
            @if (visitOutcome === 'PROMISE_TO_PAY') {
              <ion-item>
                <ion-input label="Montant promis (FCFA)" labelPlacement="stacked" type="number" [(ngModel)]="promisedAmount"></ion-input>
              </ion-item>
              <ion-item>
                <ion-input label="Échéance" labelPlacement="stacked" type="date" [(ngModel)]="promiseDueDate"></ion-input>
              </ion-item>
            }
            <ion-item>
              <ion-textarea label="Note" labelPlacement="stacked" [(ngModel)]="visitNote"></ion-textarea>
            </ion-item>
            <ion-button expand="block" class="ion-margin-top" (click)="saveVisit()" [disabled]="!visitCreditId">
              Enregistrer la visite (Sync v2)
            </ion-button>
          </ion-card-content>
        </ion-card>
      }

      @if (activeSegment === 'cash') {
        <ion-card>
          <ion-card-header>
            <ion-card-subtitle>Solde terrain en main</ion-card-subtitle>
            <ion-card-title>{{ pendingCash?.totalCashInHand ?? 0 | number:'1.0-0' }} FCFA</ion-card-title>
          </ion-card-header>
          <ion-card-content>
            <p>{{ pendingCash?.operationsCount ?? 0 }} encaissement(s) en attente de remise caisse agence.</p>
            @for (row of pendingCash?.byCommercial ?? []; track row.commercialUsername) {
              <ion-item lines="full">
                <ion-label>
                  <h3>{{ row.commercialUsername }}</h3>
                  <p>{{ row.operationsCount }} opération(s)</p>
                </ion-label>
                <ion-note slot="end">{{ row.amount | number:'1.0-0' }} F</ion-note>
              </ion-item>
            }
            @if ((pendingCash?.operationsCount ?? 0) > 0) {
              <ion-button expand="block" class="ion-margin-top" (click)="submitRemittance()">
                Soumettre le bordereau à la caisse
              </ion-button>
            }
          </ion-card-content>
        </ion-card>
      }

      @if (activeSegment === 'gaps') {
        <ion-list>
          @for (gap of gaps; track gap.key) {
            <ion-item>
              <ion-label>
                <h3>{{ gap.clientName || gap.subjectReference }} ({{ gap.domain }})</h3>
                <p>Commercial : {{ gap.commercialUsername }} · Écart : {{ gap.differenceAmount | number:'1.0-0' }} F</p>
                @if (gap.rejectionNote) {
                  <p>Rejet : {{ gap.rejectionNote }}</p>
                }
              </ion-label>
              <ion-badge slot="end" [color]="gap.status === 'REJECTED' ? 'danger' : 'warning'">{{ gap.status }}</ion-badge>
            </ion-item>
          } @empty {
            <ion-item><ion-label>Aucun écart de carnet à afficher.</ion-label></ion-item>
          }
        </ion-list>
      }

      @if (activeSegment === 'tontine') {
        <ion-list>
          @for (enr of enrolments; track enr.memberId) {
            <ion-item>
              <ion-label>
                <h3>{{ enr.clientName }}</h3>
                <p>Commercial : {{ enr.commercialUsername }}</p>
                @if (enr.rejectionReason) {
                  <p>Refus : {{ enr.rejectionReason }}</p>
                }
              </ion-label>
              <ion-badge slot="end">{{ enr.acknowledgementStatus }}</ion-badge>
            </ion-item>
          } @empty {
            <ion-item><ion-label>Aucune inscription tontine RM en attente.</ion-label></ion-item>
          }
        </ion-list>
      }
    </ion-content>
  `,
})
export class RmHubPage implements OnInit {
  activeSegment: 'visit' | 'cash' | 'gaps' | 'tontine' = 'visit';

  visitCreditId: number | null = null;
  visitChannel: 'FIELD_VISIT' | 'PHONE_CALL' | 'WHATSAPP' | 'SMS' = 'FIELD_VISIT';
  visitOutcome: 'PROMISE_TO_PAY' | 'ABSENT' | 'UNREACHABLE' | 'REFUSAL' | 'DISPUTE' | 'MOVED' = 'PROMISE_TO_PAY';
  promisedAmount: number | null = null;
  promiseDueDate = new Date().toISOString().slice(0, 10);
  visitNote = '';

  pendingCash: RmPendingCashView | null = null;
  gaps: RmCarnetGapItem[] = [];
  enrolments: RmTontineEnrolmentItem[] = [];

  constructor(
    private readonly api: RmHubApiService,
    private readonly toastCtrl: ToastController
  ) {}

  ngOnInit(): void {
    this.loadSegment();
  }

  onSegmentChange(): void {
    this.loadSegment();
  }

  private loadSegment(): void {
    if (this.activeSegment === 'cash') {
      this.api.getPendingCash().subscribe({ next: (res) => (this.pendingCash = res), error: () => {} });
    } else if (this.activeSegment === 'gaps') {
      this.api.getMyCarnetGaps('PENDING').subscribe({ next: (res) => (this.gaps = res ?? []), error: () => {} });
    } else if (this.activeSegment === 'tontine') {
      this.api.listTontineEnrolments().subscribe({ next: (res) => (this.enrolments = res ?? []), error: () => {} });
    }
  }

  async saveVisit(): Promise<void> {
    if (!this.visitCreditId) return;
    const localId = `visit_${this.visitCreditId}_${Date.now()}`;
    try {
      const outcome = await this.api.recordFieldVisitOfflineFirst(localId, {
        creditId: this.visitCreditId,
        channel: this.visitChannel,
        outcome: this.visitOutcome,
        note: this.visitNote || undefined,
        promisedAmount: this.visitOutcome === 'PROMISE_TO_PAY' && this.promisedAmount ? this.promisedAmount : undefined,
        promiseDueDate: this.visitOutcome === 'PROMISE_TO_PAY' ? this.promiseDueDate : undefined,
      });
      this.visitNote = '';
      await this.showToast(
        outcome.status === 'online'
          ? 'Visite synchronisée avec le serveur.'
          : 'Visite enregistrée hors ligne (file Sync v2).'
      );
    } catch {
      await this.showToast("Erreur lors de l'enregistrement de la visite.");
    }
  }

  submitRemittance(): void {
    if (!this.pendingCash) return;
    this.api.submitCashRemittance(this.pendingCash.totalCashInHand, 'Soumis depuis mobile RM').subscribe({
      next: async () => {
        await this.showToast('Bordereau soumis à la caisse agence.');
        this.loadSegment();
      },
      error: async () => {
        await this.showToast('Impossible de soumettre le bordereau (réseau requis).');
      },
    });
  }

  private async showToast(message: string): Promise<void> {
    const toast = await this.toastCtrl.create({ message, duration: 2500, position: 'bottom' });
    await toast.present();
  }
}
