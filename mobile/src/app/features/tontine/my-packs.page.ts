import { CommonModule } from '@angular/common';
import { Component } from '@angular/core';
import { RouterModule } from '@angular/router';
import {
  IonBackButton, IonBadge, IonButtons, IonContent, IonHeader, IonItem, IonLabel, IonList, IonTitle, IonToolbar
} from '@ionic/angular';
import { Store } from '@ngrx/store';
import { filter, firstValueFrom } from 'rxjs';
import { DatabaseService } from '../../core/services/database.service';
import { selectAuthUser } from '../../store/auth/auth.selectors';
import { PackSlotSource } from './member-packs';
import { buildMyPackRows, MyPackRow, packChoiceSummary } from './my-packs';

/** E07 : les packs des membres du commercial, en retard d'abord. Lecture SQLite, disponible hors ligne. */
@Component({
  selector: 'app-tontine-my-packs',
  standalone: true,
  imports: [CommonModule, RouterModule, IonBackButton, IonBadge, IonButtons, IonContent, IonHeader, IonItem, IonLabel,
    IonList, IonTitle, IonToolbar],
  template: `
    <ion-header>
      <ion-toolbar>
        <ion-buttons slot="start"><ion-back-button defaultHref="/tontine/dashboard"></ion-back-button></ion-buttons>
        <ion-title>Mes packs</ion-title>
      </ion-toolbar>
    </ion-header>
    <ion-content>
      <ion-list>
        <ion-item *ngFor="let row of rows" [routerLink]="['/tontine/member-detail', row.memberId]" data-testid="e2e-my-pack-row">
          <ion-label class="ion-text-wrap">
            <h2>{{ row.clientName }}</h2>
            <p>{{ row.packName }} · {{ row.available | number:'1.0-0' }} / {{ row.price | number:'1.0-0' }} FCFA</p>
            <p *ngIf="choiceSummaries[row.memberId]" data-testid="e2e-my-pack-choices">{{ choiceSummaries[row.memberId] }}</p>
            <p *ngIf="row.status === 'BEHIND'">Manque prévu : {{ row.shortfall | number:'1.0-0' }} FCFA</p>
          </ion-label>
          <ion-badge slot="end" [color]="row.status === 'BEHIND' ? 'danger' : row.status === 'REACHED' ? 'success' : 'primary'">
            {{ row.status === 'BEHIND' ? 'En retard' : row.status === 'REACHED' ? 'Atteint' : 'À jour' }}
          </ion-badge>
        </ion-item>
        <ion-item *ngIf="!loading && !rows.length">
          <ion-label class="ion-text-wrap">{{ error || 'Aucun membre en formule pack.' }}</ion-label>
        </ion-item>
      </ion-list>
    </ion-content>
  `
})
export class TontineMyPacksPage {
  rows: MyPackRow[] = [];
  choiceSummaries: Record<string, string> = {};
  loading = true;
  error = '';

  constructor(private readonly database: DatabaseService, private readonly store: Store) {}

  ionViewWillEnter(): void {
    void this.load();
  }

  async load(): Promise<void> {
    this.loading = true;
    this.error = '';
    try {
      const user = await firstValueFrom(this.store.select(selectAuthUser).pipe(filter(u => !!u)));
      const result = await this.database.query(
        `SELECT tm.id, tm.packName, tm.packPrice, tm.amount AS dailyStake, tm.availableContribution, tm.packsJson,
                c.fullName AS clientName, tm.registrationDate, s.startDate AS startDate, s.endDate AS endDate
         FROM tontine_members tm
         JOIN tontine_sessions s ON s.id = tm.tontineSessionId AND s.status = 'ACTIVE'
         LEFT JOIN clients c ON c.id = tm.clientId
         WHERE tm.commercialUsername = ?`,
        [user!.username]
      );
      const members = (result.values ?? []) as Array<Parameters<typeof buildMyPackRows>[0][number] & { startDate?: string; endDate?: string }>;
      this.rows = buildMyPackRows(members, members[0]?.startDate, members[0]?.endDate);
      const items = (await this.database.query('SELECT * FROM tontine_pack_items'))?.values ?? [];
      const itemsByPack = new Map<string, PackSlotSource[]>();
      for (const item of items as Array<PackSlotSource & { packId: string }>) {
        itemsByPack.set(item.packId, [...(itemsByPack.get(item.packId) ?? []), item]);
      }
      this.choiceSummaries = {};
      members.forEach(member => this.choiceSummaries[member.id] = packChoiceSummary(member, itemsByPack));
    } catch {
      this.rows = [];
      this.error = 'Impossible de lire les packs sur ce téléphone.';
    } finally {
      this.loading = false;
    }
  }
}
