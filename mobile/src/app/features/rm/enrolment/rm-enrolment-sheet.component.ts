import { CommonModule } from '@angular/common';
import { Component, Input, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IonButton, ModalController, ToastController } from '@ionic/angular';
import { RmPackClient } from '../../../core/services/rm/rm.models';
import { RmEnrolmentPayload, RmEnrolmentService } from '../../../core/services/rm/rm-enrolment';
import { RmScopeService } from '../../../core/services/rm/rm-scope.service';

const MINIMUM_STAKE = 100;

@Component({
  selector: 'app-rm-enrolment-sheet',
  standalone: true,
  imports: [CommonModule, FormsModule, IonButton],
  template: `
    <div class="sheet">
      <h2>Inscrire à la tontine</h2>
      <p>{{ clientName }} · commercial {{ client.tontineCollector || 'non attribué' }}</p>

      <label>Mise par jour (FCFA)
        <input type="number" inputmode="numeric" [min]="100" [(ngModel)]="amount" data-testid="e2e-rm-enrol-amount" />
      </label>
      <label>Fréquence
        <select [(ngModel)]="frequency">
          <option value="DAILY">Journalière</option>
          <option value="WEEKLY">Hebdomadaire</option>
          <option value="MONTHLY">Mensuelle</option>
        </select>
      </label>

      <fieldset>
        <legend>Carnet {{ closed ? '(obligatoire : collecte clôturée)' : '(facultatif)' }}</legend>
        <label>Mois relevé
          <input type="month" [(ngModel)]="notebookMonth" />
        </label>
        <label>Total du carnet pour ce mois (FCFA)
          <input type="number" inputmode="numeric" min="0" [(ngModel)]="notebookAmount" />
        </label>
      </fieldset>

      <label class="check" *ngIf="staffFee > 0">
        <input type="checkbox" [(ngModel)]="feeConfirmed" />
        J'ai encaissé le droit d'entrée de {{ staffFee }} FCFA
      </label>

      <ion-button expand="block" [disabled]="submitting" (click)="confirm()" data-testid="e2e-rm-enrol-confirm">
        Inscrire
      </ion-button>
      <ion-button expand="block" fill="clear" (click)="dismiss()">Annuler</ion-button>
    </div>
  `,
  styles: [`
    .sheet { padding: 20px; overflow-y: auto; max-height: 100%; }
    h2 { margin: 0 0 4px; }
    label { display: block; margin: 12px 0; font-weight: 600; }
    input:not([type=checkbox]), select { display: block; width: 100%; padding: 10px; margin-top: 4px; }
    fieldset { border: 1px solid #ccc; border-radius: 8px; }
    .check { font-weight: 400; }
  `]
})
export class RmEnrolmentSheetComponent implements OnInit {
  @Input() client!: RmPackClient;

  amount: number | null = null;
  frequency: RmEnrolmentPayload['member']['frequency'] = 'DAILY';
  notebookMonth = '';
  notebookAmount: number | null = null;
  feeConfirmed = false;
  submitting = false;
  closed = false;
  staffFee = 0;
  private sessionId?: number;

  constructor(
    private readonly modalCtrl: ModalController,
    private readonly toastCtrl: ToastController,
    private readonly enrolments: RmEnrolmentService,
    private readonly scope: RmScopeService
  ) {}

  ngOnInit(): void {
    const pack = this.scope.getPack();
    this.closed = pack?.tontineCollectionClosed === true;
    this.staffFee = pack?.tontineStaffFee ?? 0;
    this.sessionId = pack?.tontineSessionId;
  }

  get clientName(): string {
    return this.client.fullName || `${this.client.firstname ?? ''} ${this.client.lastname ?? ''}`.trim();
  }

  /** Message de refus, ou null si la saisie est complète. */
  problem(): string | null {
    if (!this.amount || this.amount < MINIMUM_STAKE) {
      return `La mise est d'au moins ${MINIMUM_STAKE} FCFA par jour.`;
    }
    const hasNotebook = !!this.notebookMonth && this.notebookAmount !== null && this.notebookAmount >= 0;
    if (this.closed && !hasNotebook) {
      return 'La collecte est clôturée : saisissez un mois du carnet.';
    }
    if (hasNotebook && !this.client.tontineCollector) {
      return 'Attribuez un commercial tontine au client avant de saisir le carnet.';
    }
    if (this.staffFee > 0 && !this.feeConfirmed) {
      return "Confirmez l'encaissement du droit d'entrée.";
    }
    return null;
  }

  buildPayload(): RmEnrolmentPayload {
    const payload: RmEnrolmentPayload = {
      member: {
        clientId: this.client.id,
        sessionId: this.sessionId,
        frequency: this.frequency,
        amount: this.amount!,
        membershipFeeAmount: this.staffFee,
        membershipFeeConfirmed: this.staffFee > 0 && this.feeConfirmed
      }
    };
    if (this.notebookMonth && this.notebookAmount !== null) {
      const [year, month] = this.notebookMonth.split('-').map(Number);
      payload.fieldControl = {
        reference: `TFC-ENR-${this.client.id}-${Date.now()}`,
        observedAt: new Date().toISOString().slice(0, 19),
        months: [{ year, month, commercialUsername: this.client.tontineCollector!, notebookAmount: this.notebookAmount }]
      };
    }
    return payload;
  }

  async confirm(): Promise<void> {
    const problem = this.problem();
    if (problem) {
      await this.toast(problem, 'danger');
      return;
    }
    this.submitting = true;
    try {
      const mode = await this.enrolments.enrol(this.clientName, this.buildPayload());
      await this.toast(
        mode === 'online' ? 'Inscription enregistrée.' : 'Inscription gardée hors ligne : synchronisez depuis « Plus ».',
        mode === 'online' ? 'success' : 'warning'
      );
      await this.modalCtrl.dismiss(null, 'confirm');
    } catch (error) {
      await this.toast(error instanceof Error ? error.message : "L'inscription a échoué.", 'danger');
    } finally {
      this.submitting = false;
    }
  }

  dismiss(): void {
    void this.modalCtrl.dismiss(null, 'cancel');
  }

  private async toast(message: string, color: 'success' | 'danger' | 'warning'): Promise<void> {
    const toast = await this.toastCtrl.create({ message, duration: 3000, color, position: 'top' });
    await toast.present();
  }
}
