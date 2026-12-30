import { Component, OnInit } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  IonBackButton, IonButton, IonButtons, IonContent, IonHeader, IonItem, IonLabel, IonList, IonTitle, IonToolbar,
} from '@ionic/angular';
import { AuthService } from '../../core/services/auth.service';
import { RemunerationMirrorService } from '../../core/services/remuneration-mirror.service';
import {
  PayrollDailyEarningCopy,
  PayrollMirrorRepository,
  PayrollPayslipCopy,
  PayrollSummaryCopy,
} from '../../core/repositories/payroll-mirror.repository';
import { FeedbackService } from '../../core/services/feedback.service';
import { lomeBusinessDate, lomePayrollMonth } from '../../core/utils/lome-business-date.util';
import { combineDayVolumes, DayVolumes } from '../../core/utils/payroll-offline-estimator';
import { ExportLocationService } from '../../core/services/export-location.service';
import { Directory } from '@capacitor/filesystem';

/** Volumes du serveur, seulement s'ils sont bien ceux du jour affiché. */
function serverDayVolumes(json: string | null | undefined, today: string): DayVolumes {
  if (json) {
    const parsed = JSON.parse(json) as DayVolumes & { date: string };
    if (parsed.date === today) {
      return parsed;
    }
  }
  return { volumes: {}, counts: {} };
}

@Component({
  selector: 'app-my-remuneration',
  standalone: true,
  imports: [
    DecimalPipe, FormsModule, IonHeader, IonToolbar, IonTitle, IonContent, IonButtons, IonBackButton,
    IonList, IonItem, IonLabel, IonButton,
  ],
  template: `
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/tabs/more"></ion-back-button>
        </ion-buttons>
        <ion-title>Ma rémunération</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content class="ion-padding">
      @if (offlineEstimate) {
        <p data-testid="e2e-payroll-estimate"><strong>Estimation</strong> — hors ligne, d'après les opérations encore sur ce téléphone. Le montant officiel arrive à la synchronisation.</p>
      }
      @if (todayFrozen) {
        <p data-testid="e2e-payroll-frozen"><strong>Figé</strong> — le gain du jour est figé après la clôture de journée.</p>
      }
      @if (summary) {
        <p>{{ summary.fullName }} · {{ summary.matricule }}</p>
        <p>Salaire de base : {{ summary.baseSalary | number:'1.0-0' }} F</p>
        <p>Variable du mois : {{ displayedMonthVariable | number:'1.0-0' }} F</p>
        <p>Gain du jour : {{ displayedToday | number:'1.0-0' }} F
          @if (todayStatus) { · {{ todayStatusLabel }} }
        </p>
      } @else {
        <p>Aucune rémunération synchronisée pour ce mois. Synchronisez lorsque vous avez du réseau.</p>
      }

      <h2>Gains du mois</h2>
      <ion-list>
        @for (day of daily; track day.id) {
          <ion-item>
            <ion-label>
              <h3>{{ day.netVariable | number:'1.0-0' }} F</h3>
              <p>{{ day.businessDate }} · {{ day.status === 'FROZEN' ? 'Figé' : 'Provisoire' }}</p>
              @if (day.pendingAmount) {
                <p>dont {{ day.pendingAmount | number:'1.0-0' }} F en attente du versement à la caisse</p>
              }
            </ion-label>
          </ion-item>
        }
      </ion-list>

      <h2>Mes bulletins</h2>
      <ion-list>
        @for (slip of payslips; track slip.id) {
          <ion-item>
            <ion-label>
              <h3>{{ slip.payrollMonth }} · {{ slip.netPayable | number:'1.0-0' }} F</h3>
              <p>{{ slip.authenticityCode }} · {{ slip.paymentStatus }}</p>
            </ion-label>
            <ion-button slot="end" fill="outline" (click)="openPdf(slip)" [attr.data-testid]="'e2e-payroll-payslip-' + slip.id">
              Ouvrir
            </ion-button>
          </ion-item>
        }
      </ion-list>
      @if (payslips.length === 0) {
        <p>Aucun bulletin validé pour le moment.</p>
      }

      <h2>Demander une avance</h2>
      <label>Montant
        <input type="number" [(ngModel)]="advanceAmount" />
      </label>
      <label>Motif
        <input type="text" [(ngModel)]="advanceReason" />
      </label>
      <ion-button expand="block" [disabled]="submittingAdvance" (click)="requestAdvance()">Soumettre la demande</ion-button>
      <ion-button fill="clear" (click)="refresh()">Actualiser</ion-button>
    </ion-content>
  `,
})
export class MyRemunerationPage implements OnInit {
  summary: PayrollSummaryCopy | null = null;
  daily: PayrollDailyEarningCopy[] = [];
  payslips: PayrollPayslipCopy[] = [];
  displayedToday = 0;
  displayedMonthVariable = 0;
  todayStatus = '';
  todayFrozen = false;
  offlineEstimate = false;
  advanceAmount = 25000;
  advanceReason = '';
  submittingAdvance = false;

  constructor(
    private readonly auth: AuthService,
    private readonly mirror: PayrollMirrorRepository,
    private readonly remuneration: RemunerationMirrorService,
    private readonly feedback: FeedbackService,
    private readonly exportLocation: ExportLocationService,
  ) {}

  get todayStatusLabel(): string {
    if (this.offlineEstimate) {
      return 'Estimation';
    }
    return this.todayStatus === 'FROZEN' ? 'Figé' : 'Provisoire';
  }

  async ngOnInit(): Promise<void> {
    await this.refresh();
  }

  async refresh(): Promise<void> {
    try {
      await this.remuneration.pull();
    } catch (error) {
      await this.loadLocal();
      if (!this.summary) {
        await this.feedback.error(error, { fallback: 'Impossible de charger votre rémunération.' });
      }
      return;
    }
    await this.loadLocal();
  }

  async requestAdvance(): Promise<void> {
    if (this.submittingAdvance) {
      return;
    }
    this.submittingAdvance = true;
    try {
      const result = await this.remuneration.requestAdvance(this.advanceAmount, this.advanceReason);
      await this.feedback.success(result === 'SENT'
        ? 'Demande d\'avance envoyée.'
        : 'Demande d\'avance gardée sur le téléphone. Elle partira à la synchronisation.');
      this.advanceReason = '';
      await this.loadLocal();
    } catch (error) {
      await this.feedback.error(error, { fallback: 'Demande d\'avance refusée.' });
    } finally {
      this.submittingAdvance = false;
    }
  }

  async openPdf(slip: PayrollPayslipCopy): Promise<void> {
    try {
      const path = await this.remuneration.openPayslipPdf(slip.id);
      await this.exportLocation.openExportLocation({
        folderPath: 'payroll',
        filePath: path,
        directory: Directory.Data,
        fileName: `bulletin-${slip.payrollMonth}.pdf`,
      });
    } catch (error) {
      await this.feedback.error(error, { fallback: 'Impossible d\'ouvrir le bulletin. Réessayez avec du réseau.' });
    }
  }

  private async loadLocal(): Promise<void> {
    const username = this.auth.currentUser?.username ?? '';
    const month = lomePayrollMonth();
    const today = lomeBusinessDate();
    this.summary = await this.mirror.getSummary(username, month);
    this.daily = (await this.mirror.listDailyEarnings(username)).filter(d => d.businessDate.startsWith(month));
    this.payslips = await this.mirror.listPayslips(username);
    const todayRow = await this.mirror.getDailyEarning(username, today);
    this.todayStatus = todayRow?.status ?? '';
    this.todayFrozen = todayRow?.status === 'FROZEN';
    this.displayedToday = todayRow?.netVariable ?? 0;
    this.displayedMonthVariable = this.summary?.variableEarningsMtd ?? 0;
    this.offlineEstimate = false;

    if (!this.todayFrozen) {
      const local = await this.mirror.localUnsyncedVolumes(username, today);
      if (local.hasUnsynced) {
        const rules = await this.mirror.listScaleRules(username);
        const day = combineDayVolumes(
          serverDayVolumes(this.summary?.dayVolumes, today),
          local,
          await this.mirror.localDayVolumes(username, today),
        );
        const estimated = this.mirror.estimateOfflineCommission(rules, day.volumes, day.counts)
          + (todayRow?.adjustmentsTotal ?? 0);
        this.offlineEstimate = true;
        this.displayedToday = estimated;
        const syncedToday = todayRow?.netVariable ?? 0;
        this.displayedMonthVariable = (this.summary?.variableEarningsMtd ?? 0) - syncedToday + estimated;
      }
    }
  }
}
