import { CommonModule } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { RouterModule } from '@angular/router';
import {
  AlertController, IonBackButton, IonButton, IonButtons, IonContent, IonHeader, IonItem, IonLabel, IonList,
  IonTitle, IonToolbar, ToastController
} from '@ionic/angular';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../models/api-response.model';

export interface PendingEnrolment {
  memberId: number;
  clientName: string;
  sessionName?: string;
  enrolledBy?: string;
  status: 'PENDING' | 'REJECTED' | 'ACKNOWLEDGED';
  rejectedReason?: string | null;
  dailyStake?: number | null;
}

/** V2-R1 : inscriptions faites par le chef de recouvrement, que le commercial prend en charge ou refuse. */
@Component({
  selector: 'app-tontine-enrolments',
  standalone: true,
  imports: [CommonModule, RouterModule, IonBackButton, IonButton, IonButtons, IonContent, IonHeader, IonItem,
    IonLabel, IonList, IonTitle, IonToolbar],
  template: `
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start"><ion-back-button defaultHref="/tontine/dashboard"></ion-back-button></ion-buttons>
        <ion-title>Prises en charge</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <ion-list>
        <ion-item *ngFor="let item of items" data-testid="e2e-enrolment-row">
          <ion-label class="ion-text-wrap">
            <h2>{{ item.clientName }}</h2>
            <p>Inscrit par {{ item.enrolledBy || '—' }} · {{ item.dailyStake || 0 | number:'1.0-0' }} FCFA par jour</p>
            <p *ngIf="item.status === 'REJECTED'">Refusée : {{ item.rejectedReason }}</p>
            <ng-container *ngIf="item.status === 'PENDING'">
              <ion-button size="small" [disabled]="busy" (click)="takeCharge(item)">Prendre en charge</ion-button>
              <ion-button size="small" fill="outline" color="danger" [disabled]="busy" (click)="askReason(item)">
                Refuser
              </ion-button>
            </ng-container>
          </ion-label>
        </ion-item>
        <ion-item *ngIf="!loading && !items.length">
          <ion-label class="ion-text-wrap">{{ error || 'Aucune inscription en attente.' }}</ion-label>
        </ion-item>
      </ion-list>
    </ion-content>
  `
})
export class TontineEnrolmentsPage implements OnInit {
  private readonly url = `${environment.apiUrl}/api/v2/tontine/rm-enrolments`;
  items: PendingEnrolment[] = [];
  loading = false;
  busy = false;
  error = '';

  constructor(
    private readonly http: HttpClient,
    private readonly alertCtrl: AlertController,
    private readonly toastCtrl: ToastController
  ) {}

  ngOnInit(): void {
    void this.load();
  }

  async load(): Promise<void> {
    this.loading = true;
    this.error = '';
    try {
      const response = await firstValueFrom(this.http.get<ApiResponse<PendingEnrolment[]>>(this.url));
      this.items = response.data ?? [];
    } catch {
      this.items = [];
      this.error = 'Liste indisponible : une connexion est nécessaire.';
    } finally {
      this.loading = false;
    }
  }

  async takeCharge(item: PendingEnrolment): Promise<void> {
    await this.decide(`${item.memberId}/take-charge`, {}, 'Inscription prise en charge.');
  }

  async askReason(item: PendingEnrolment): Promise<void> {
    const alert = await this.alertCtrl.create({
      header: 'Refuser l’inscription',
      inputs: [{ name: 'reason', type: 'textarea', placeholder: 'Motif' }],
      buttons: [
        { text: 'Annuler', role: 'cancel' },
        { text: 'Refuser', handler: (value: { reason?: string }) => { void this.reject(item, value.reason ?? ''); } }
      ]
    });
    await alert.present();
  }

  async reject(item: PendingEnrolment, reason: string): Promise<void> {
    if (!reason.trim()) {
      await this.toast('Le motif est obligatoire.');
      return;
    }
    await this.decide(`${item.memberId}/reject`, { reason: reason.trim() }, 'Inscription refusée.');
  }

  private async decide(path: string, body: object, done: string): Promise<void> {
    this.busy = true;
    try {
      await firstValueFrom(this.http.post(`${this.url}/${path}`, body));
      await this.toast(done);
      await this.load();
    } catch (error) {
      const message = error instanceof HttpErrorResponse ? error.error?.message : null;
      await this.toast(message || 'La décision n’a pas été enregistrée. Vérifiez la connexion.');
    } finally {
      this.busy = false;
    }
  }

  private async toast(message: string): Promise<void> {
    const toast = await this.toastCtrl.create({ message, duration: 3000, position: 'top' });
    await toast.present();
  }
}
