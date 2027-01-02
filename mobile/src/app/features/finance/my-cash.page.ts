import { Component, OnInit } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { IonButton, IonContent, IonHeader, IonItem, IonLabel, IonList, IonTitle, IonToolbar } from '@ionic/angular';
import { AuthService } from '../../core/services/auth.service';
import { DatabaseService } from '../../core/services/database.service';
import { FinanceMirrorService } from '../../core/services/finance-mirror.service';
import { StatusFrPipe } from '../../shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-my-cash',
  standalone: true,
  imports: [StatusFrPipe, DecimalPipe, FormsModule, IonHeader, IonToolbar, IonTitle, IonContent, IonList, IonItem, IonLabel, IonButton],
  template: `
    <ion-header>
      <ion-toolbar>
        <ion-title>Ma journée</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content class="ion-padding">
      <p>À verser aujourd'hui, d'après les opérations de ce téléphone.</p>
      <p>Crédit : {{ credit | number:'1.0-0' }} F</p>
      <p>Tontine : {{ tontine | number:'1.0-0' }} F</p>
      <p>Avoir : {{ balance | number:'1.0-0' }} F</p>
      <h2>Versements reçus</h2>
      <ion-list>
        @for (deposit of deposits; track deposit.id) {
          <ion-item>
            <ion-label>
              <h3>{{ deposit.amount | number:'1.0-0' }} F</h3>
              <p>{{ deposit.businessDate }} · {{ deposit.receiptNumber }}</p>
              <p>{{ deposit.authenticityCode }}</p>
            </ion-label>
          </ion-item>
        }
      </ion-list>
      <h2>Écarts</h2>
      <ion-list>
        @for (gap of gaps; track gap.id) {
          <ion-item>
            <ion-label>
              <h3>{{ gap.remaining | number:'1.0-0' }} F · {{ gap.status | statusFr }}</h3>
              <p>{{ gap.businessDate }}</p>
              @if (gap.deferUntil) {
                <p>À verser avant le {{ gap.deferUntil }}</p>
              }
            </ion-label>
          </ion-item>
        }
      </ion-list>
      <label>Note
        <input [(ngModel)]="note" />
      </label>
      <ion-button expand="block" (click)="sign()">Signer la journée</ion-button>
      @if (message) {
        <p>{{ message }}</p>
      }
      <ion-button fill="clear" (click)="back()">Retour</ion-button>
    </ion-content>
  `,
})
export class MyCashPage implements OnInit {
  credit = 0;
  tontine = 0;
  balance = 0;
  deposits: any[] = [];
  gaps: any[] = [];
  note = '';
  message = '';

  constructor(
    private readonly auth: AuthService,
    private readonly database: DatabaseService,
    private readonly mirror: FinanceMirrorService,
    private readonly router: Router
  ) {}

  async ngOnInit(): Promise<void> {
    const username = this.auth.currentUser?.username ?? '';
    const now = new Date();
    const day = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
    const due = await this.database.localDue(username, day);
    this.credit = due.credit;
    this.tontine = due.tontine;
    this.balance = await this.database.financeCreditBalance(username);
    this.deposits = await this.database.listFinanceDeposits(username);
    this.gaps = await this.database.listFinanceGaps(username);
  }

  async sign(): Promise<void> {
    try {
      const result = await this.mirror.signToday(this.note);
      this.message = result === 'SENT'
        ? 'La journée est signée.'
        : 'La signature est gardée sur le téléphone. Elle partira à la prochaine synchronisation.';
    } catch (error) {
      this.message = error instanceof Error && error.message
        ? error.message
        : 'La journée n\'a pas pu être signée.';
    }
  }

  back(): void {
    this.router.navigate(['/tabs/dashboard']);
  }
}
