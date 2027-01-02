import { Component, OnInit } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import {
  IonBackButton, IonButtons, IonContent, IonHeader, IonTitle, IonToolbar,
} from '@ionic/angular';
import { AuthService } from '../../core/services/auth.service';
import { RemunerationMirrorService } from '../../core/services/remuneration-mirror.service';
import { PayrollMirrorRepository, PayrollStaffProfileCopy } from '../../core/repositories/payroll-mirror.repository';
import { FeedbackService } from '../../core/services/feedback.service';
import { StatusFrPipe } from '../../shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-my-profile',
  standalone: true,
  imports: [StatusFrPipe, DecimalPipe, IonHeader, IonToolbar, IonTitle, IonContent, IonButtons, IonBackButton],
  template: `
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/tabs/more"></ion-back-button>
        </ion-buttons>
        <ion-title>Mon dossier</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content class="ion-padding">
      @if (profile) {
        <p data-testid="e2e-my-profile-name"><strong>{{ profile.fullName }}</strong></p>
        <p>Matricule : {{ profile.matricule }}</p>
        <p>Poste : {{ profile.jobRoleCode }}</p>
        <p>Statut : {{ profile.status | statusFr }}</p>
        @if (profile.phoneNumber) { <p>Téléphone : {{ profile.phoneNumber }}</p> }
        @if (profile.email) { <p>E-mail : {{ profile.email }}</p> }
        <h2>Contrat actif</h2>
        @if (profile.contractNumber) {
          <p>{{ profile.contractNumber }} · {{ profile.contractTypeCode }}</p>
          <p>Rémunération : {{ profile.remunerationMode }}</p>
          <p>Salaire de base : {{ profile.baseSalary | number:'1.0-0' }} F</p>
          <p>Du {{ profile.contractStartDate }}
            @if (profile.contractEndDate) { au {{ profile.contractEndDate }} }
          </p>
          <p>Statut du contrat : {{ profile.contractStatus | statusFr }}</p>
        } @else {
          <p>Aucun contrat actif enregistré.</p>
        }
      } @else {
        <p>Aucun dossier synchronisé. Synchronisez lorsque vous avez du réseau.</p>
      }
    </ion-content>
  `,
})
export class MyProfilePage implements OnInit {
  profile: PayrollStaffProfileCopy | null = null;

  constructor(
    private readonly auth: AuthService,
    private readonly mirror: PayrollMirrorRepository,
    private readonly remuneration: RemunerationMirrorService,
    private readonly feedback: FeedbackService,
  ) {}

  async ngOnInit(): Promise<void> {
    const username = this.auth.currentUser?.username ?? '';
    try {
      await this.remuneration.pull();
    } catch (error) {
      this.profile = await this.mirror.getStaffProfile(username);
      if (!this.profile) {
        await this.feedback.error(error, { fallback: 'Impossible de charger votre dossier.' });
      }
      return;
    }
    this.profile = await this.mirror.getStaffProfile(username);
  }
}
