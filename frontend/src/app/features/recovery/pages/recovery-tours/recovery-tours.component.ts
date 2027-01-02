import { CommonModule, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { AlertService } from '@shared/service/alert.service';
import { RecoveryHubApiService } from '../../services/recovery-hub-api.service';
import { CollectorStatView, FieldDayPlanView, TourHistoryItemView } from '../../models/recovery.models';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-recovery-tours',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, FormsModule, RouterLink, DecimalPipe],
  styleUrls: ['../../styles/_recovery-hub.scss'],
  template: `
    <div class="recovery-page">
      <div class="breadcrumb-bar">
        <div>
          <a routerLink="/recovery">Cockpit Recouvrement</a> / <span>Mes tournées</span>
        </div>
      </div>

      <section class="page-header-card">
        <div class="header-top">
          <span class="header-surtitle">Recouvrement terrain · Planification bureau &amp; mobile</span>
        </div>
        <div class="header-main">
          <div>
            <h1 class="page-title">Tournées &amp; Plans du jour</h1>
            <p class="page-subtitle">
              Préparez la tournée du jour depuis le bureau (synchronisée sur le mobile) et suivez l'historique d'exécution.
            </p>
          </div>
          <div class="header-actions">
            <button type="button" class="btn-secondary" (click)="load()" [disabled]="loading()">Actualiser</button>
          </div>
        </div>
      </section>

      <section class="panel-card">
        <h2>Plan actif aujourd'hui</h2>
        @if (todayPlan()) {
          <p>
            <strong>Date :</strong> {{ todayPlan()!.planDate }} ·
            <span class="badge badge-success">{{ todayPlan()!.status | statusFr }}</span> ·
            <strong>Commerciaux :</strong> {{ todayPlan()!.commercialUsernames.join(', ') }}
          </p>
          <button type="button" class="btn-danger" (click)="closeTodayPlan()" [disabled]="submitting()">
            Clôturer la tournée du jour
          </button>
        } @else {
          <p>Aucune tournée active aujourd'hui. Sélectionnez 1 à 5 commerciaux ci-dessous pour préparer le plan du jour.</p>
        }

        <div class="form-grid" style="margin-top: 14px;">
          <label>
            Date du plan
            <input type="date" [(ngModel)]="planDate" />
          </label>
          <label>
            Localités (optionnel, séparées par virgules)
            <input type="text" [(ngModel)]="quartersInput" placeholder="Ex: Adidogomé, Tokoin" />
          </label>
        </div>

        @if (collectors().length) {
          <div class="toolbar">
            @for (col of collectors(); track col.commercialUsername) {
              <button
                type="button"
                class="btn-tab"
                [class.active]="selectedCommercials().includes(col.commercialUsername)"
                (click)="toggleCommercial(col.commercialUsername)"
              >
                {{ col.commercialUsername }} ({{ col.lateCount }} retards · {{ col.totalRemaining | number:'1.0-0' }} F)
              </button>
            }
          </div>
        }

        <button
          type="button"
          class="btn-primary"
          (click)="savePlan()"
          [disabled]="submitting() || selectedCommercials().length === 0"
        >
          Enregistrer le plan ({{ selectedCommercials().length }}/5 commerciaux)
        </button>
      </section>

      <section class="panel-card">
        <h2>Historique des tournées</h2>
        @if (history().length) {
          <table class="data-table">
            <thead>
              <tr>
                <th>Date</th>
                <th>Chef RM</th>
                <th>Statut</th>
                <th>Commerciaux</th>
                <th>Visites</th>
                <th>Clôtures</th>
                <th>Encaissé</th>
              </tr>
            </thead>
            <tbody>
              @for (item of history(); track item.planId) {
                <tr>
                  <td><strong>{{ item.planDate }}</strong></td>
                  <td>{{ item.recoveryManagerUsername }}</td>
                  <td><span class="badge">{{ item.status | statusFr }}</span></td>
                  <td>{{ item.commercialUsernames.join(', ') }}</td>
                  <td>{{ item.visitsCount }}</td>
                  <td>{{ item.operationsCount }}</td>
                  <td>{{ item.collectedAmount | number:'1.0-0' }} F</td>
                </tr>
              }
            </tbody>
          </table>
        } @else {
          <div class="empty-state">Aucun historique de tournée disponible.</div>
        }
      </section>
    </div>
  `,
})
export class RecoveryToursComponent implements OnInit {
  private readonly api = inject(RecoveryHubApiService);
  private readonly alert = inject(AlertService);
  private readonly route = inject(ActivatedRoute);

  readonly loading = signal(false);
  readonly submitting = signal(false);
  readonly todayPlan = signal<FieldDayPlanView | null>(null);
  readonly collectors = signal<CollectorStatView[]>([]);
  readonly selectedCommercials = signal<string[]>([]);
  readonly history = signal<TourHistoryItemView[]>([]);

  planDate = new Date().toISOString().slice(0, 10);
  quartersInput = '';

  ngOnInit(): void {
    const commercial = this.route.snapshot.queryParamMap.get('commercial');
    const quarter = this.route.snapshot.queryParamMap.get('quarter');
    if (commercial) {
      this.selectedCommercials.set([commercial]);
    }
    if (quarter) {
      this.quartersInput = quarter;
    }
    this.load();
  }

  load(): void {
    this.loading.set(true);
    forkJoin({
      today: this.api.getTodayPlan().pipe(catchError(() => of(null))),
      collectors: this.api.getCollectorStats().pipe(catchError(() => of([]))),
      history: this.api.getTourHistory(0, 20).pipe(catchError(() => of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 20 }))),
    }).subscribe({
      next: (res) => {
        this.todayPlan.set(res.today);
        this.collectors.set(res.collectors);
        this.history.set(res.history?.content ?? []);
        if (!this.selectedCommercials().length && res.today?.commercialUsernames?.length) {
          this.selectedCommercials.set([...res.today.commercialUsernames]);
        }
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.alert.showError('Erreur lors du chargement des tournées.');
      },
    });
  }

  toggleCommercial(username: string): void {
    const current = this.selectedCommercials();
    if (current.includes(username)) {
      this.selectedCommercials.set(current.filter((u) => u !== username));
    } else if (current.length < 5) {
      this.selectedCommercials.set([...current, username]);
    } else {
      this.alert.showWarning('Maximum 5 commerciaux par tournée.');
    }
  }

  savePlan(): void {
    const quarters = this.quartersInput
      .split(',')
      .map((q) => q.trim())
      .filter((q) => q.length > 0);
    this.submitting.set(true);
    this.api.createOrReplacePlan(this.planDate, this.selectedCommercials(), quarters).subscribe({
      next: () => {
        this.submitting.set(false);
        this.alert.showSuccess('Tournée enregistrée et prête pour le mobile.');
        this.load();
      },
      error: () => {
        this.submitting.set(false);
        this.alert.showError("Impossible d'enregistrer la tournée.");
      },
    });
  }

  closeTodayPlan(): void {
    const plan = this.todayPlan();
    if (!plan) return;
    this.submitting.set(true);
    this.api.closePlan(plan.id).subscribe({
      next: () => {
        this.submitting.set(false);
        this.alert.showSuccess('Tournée clôturée.');
        this.load();
      },
      error: () => {
        this.submitting.set(false);
        this.alert.showError('Impossible de clôturer la tournée.');
      },
    });
  }
}
