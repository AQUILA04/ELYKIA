import { CommonModule, DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import {
  AlertController,
  IonBackButton,
  IonBadge,
  IonButton,
  IonButtons,
  IonCard,
  IonCardContent,
  IonCardHeader,
  IonCardSubtitle,
  IonCardTitle,
  IonContent,
  IonHeader,
  IonInput,
  IonItem,
  IonLabel,
  IonList,
  IonNote,
  IonSegment,
  IonSegmentButton,
  IonSelect,
  IonSelectOption,
  IonTextarea,
  IonTitle,
  IonToolbar,
  ToastController,
} from '@ionic/angular';
import { Subject, Subscription } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import {
  RmCarnetGapItem,
  RmHubApiService,
  RmPendingCashView,
  RmPendingPromiseItem,
  RmTontineEnrolmentItem,
} from '../../../core/services/rm/rm-hub-api.service';
import {
  RmCarnetGapQueue,
  RmHubCacheService,
  RmLocalVisitEntry,
} from '../../../core/services/rm/rm-hub-cache.service';

@Component({
  selector: 'app-rm-hub',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    DecimalPipe,
    DatePipe,
    IonBackButton,
    IonBadge,
    IonButton,
    IonButtons,
    IonCard,
    IonCardContent,
    IonCardHeader,
    IonCardSubtitle,
    IonCardTitle,
    IonContent,
    IonHeader,
    IonInput,
    IonItem,
    IonLabel,
    IonList,
    IonNote,
    IonSegment,
    IonSegmentButton,
    IonSelect,
    IonSelectOption,
    IonTextarea,
    IonTitle,
    IonToolbar,
  ],
  template: `
    <ion-header>
      <ion-toolbar color="primary">
        <ion-buttons slot="start">
          <ion-back-button defaultHref="/rm-tabs/more"></ion-back-button>
        </ion-buttons>
        <ion-title>Espace RM Complet</ion-title>
        <ion-buttons slot="end">
          <ion-button (click)="refreshCurrentSegment()" [disabled]="loading">Actualiser</ion-button>
        </ion-buttons>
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
      @if (offlineFallback) {
        <ion-card color="light">
          <ion-card-content>
            <strong>Mode hors ligne</strong> — affichage du miroir SQLite local
            @if (lastSyncAt) {
              (dernière synchro : {{ lastSyncAt | date:'dd/MM/yyyy HH:mm' }})
            }
          </ion-card-content>
        </ion-card>
      }

      @if (loadError) {
        <ion-card color="danger">
          <ion-card-content>
            <strong>Erreur serveur</strong> — {{ loadError }}
          </ion-card-content>
        </ion-card>
      }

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
            <ion-button expand="block" class="ion-margin-top" (click)="saveVisit()" [disabled]="!visitCreditId || savingVisit">
              {{ savingVisit ? 'Enregistrement…' : 'Enregistrer la visite (Sync v2)' }}
            </ion-button>
          </ion-card-content>
        </ion-card>

        @if (localVisits.length > 0) {
          <ion-card>
            <ion-card-header>
              <ion-card-title>Visites saisies localement ({{ localVisits.length }})</ion-card-title>
            </ion-card-header>
            <ion-list>
              @for (v of localVisits; track v.localId) {
                <ion-item>
                  <ion-label>
                    <h3>Crédit #{{ v.creditId }} · {{ v.outcome }}</h3>
                    <p>{{ v.createdAt | date:'dd/MM HH:mm' }} · {{ v.channel }}@if (v.promisedAmount) { · {{ v.promisedAmount | number:'1.0-0' }} F }</p>
                    @if (v.note) {
                      <p>{{ v.note }}</p>
                    }
                  </ion-label>
                  <ion-badge slot="end" [color]="v.status === 'online' ? 'success' : 'warning'">
                    {{ v.status === 'online' ? 'Sync' : 'Hors ligne' }}
                  </ion-badge>
                </ion-item>
              }
            </ion-list>
          </ion-card>
        }

        @if (pendingPromises.length > 0) {
          <ion-card>
            <ion-card-header>
              <ion-card-title>Promesses en cours ({{ pendingPromises.length }})</ion-card-title>
            </ion-card-header>
            <ion-list>
              @for (p of pendingPromises; track p.id) {
                <ion-item button (click)="prefillCredit(p.creditId)">
                  <ion-label>
                    <h3>{{ p.clientName }} ({{ p.creditReference }})</h3>
                    <p>Échéance {{ p.dueDate }} · {{ p.promisedAmount | number:'1.0-0' }} FCFA</p>
                  </ion-label>
                  <ion-badge slot="end" color="warning">{{ p.status }}</ion-badge>
                </ion-item>
              }
            </ion-list>
          </ion-card>
        }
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
              <ion-button expand="block" class="ion-margin-top" (click)="submitRemittance()" [disabled]="submittingRemittance">
                {{ submittingRemittance ? 'Envoi…' : 'Soumettre le bordereau à la caisse' }}
              </ion-button>
            }
          </ion-card-content>
        </ion-card>

        @if ((pendingCash?.operations?.length ?? 0) > 0) {
          <ion-card>
            <ion-card-header>
              <ion-card-title>Encaissements non remis &amp; Reçus</ion-card-title>
            </ion-card-header>
            <ion-list>
              @for (op of pendingCash!.operations; track op.id) {
                <ion-item>
                  <ion-label>
                    <h3>{{ op.clientName }} — {{ op.amountCollected | number:'1.0-0' }} F</h3>
                    <p>{{ op.operationDate }} · {{ op.commercialUsername }} · {{ op.receiptNumber || op.reference }}</p>
                    @if (op.authenticityCode) {
                      <p>Code reçu : <strong>{{ op.authenticityCode }}</strong></p>
                    }
                  </ion-label>
                  <ion-button slot="end" fill="outline" size="small" (click)="downloadReceipt(op.id)">Reçu</ion-button>
                  <ion-button slot="end" fill="clear" color="danger" size="small" (click)="requestCancel(op.id)">Annuler</ion-button>
                </ion-item>
              }
            </ion-list>
          </ion-card>
        }
      }

      @if (activeSegment === 'gaps') {
        <ion-segment [(ngModel)]="gapQueue" (ionChange)="loadGaps()" class="ion-margin-bottom">
          <ion-segment-button value="PENDING"><ion-label>Attente</ion-label></ion-segment-button>
          <ion-segment-button value="REJECTED"><ion-label>Rejetés</ion-label></ion-segment-button>
          <ion-segment-button value="ESCALATED"><ion-label>Escaladés</ion-label></ion-segment-button>
          <ion-segment-button value="ACCEPTED"><ion-label>Acceptés</ion-label></ion-segment-button>
        </ion-segment>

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
              @if (gap.status === 'REJECTED' && !gap.escalated && gap.decisionId) {
                <ion-button slot="end" size="small" color="warning" (click)="escalateGap(gap)">
                  Escalader
                </ion-button>
              } @else {
                <ion-badge slot="end" [color]="gap.status === 'REJECTED' ? 'danger' : 'warning'">
                  {{ gap.escalated ? 'ESCALADÉ' : gap.status }}
                </ion-badge>
              }
            </ion-item>
          } @empty {
            <ion-item><ion-label>Aucun écart de carnet à afficher.</ion-label></ion-item>
          }
        </ion-list>
      }

      @if (activeSegment === 'tontine') {
        <ion-card>
          <ion-card-header>
            <ion-card-title>Nouvelle inscription tontine (RM)</ion-card-title>
          </ion-card-header>
          <ion-card-content>
            <ion-item>
              <ion-input label="ID Client" labelPlacement="stacked" type="number" [(ngModel)]="tontineClientId"></ion-input>
            </ion-item>
            <ion-item>
              <ion-input label="Commercial destinataire" labelPlacement="stacked" [(ngModel)]="tontineCommercial"></ion-input>
            </ion-item>
            <ion-item>
              <ion-input label="Mise journalière (FCFA)" labelPlacement="stacked" type="number" [(ngModel)]="tontineDailyStake"></ion-input>
            </ion-item>
            <ion-item>
              <ion-input label="Note" labelPlacement="stacked" [(ngModel)]="tontineNote"></ion-input>
            </ion-item>
            <ion-button
              expand="block"
              class="ion-margin-top"
              (click)="createEnrolment()"
              [disabled]="!tontineClientId || !tontineCommercial || !tontineDailyStake || submittingEnrolment"
            >
              {{ submittingEnrolment ? 'Enregistrement…' : 'Inscrire et transmettre au commercial' }}
            </ion-button>
          </ion-card-content>
        </ion-card>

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
export class RmHubPage implements OnInit, OnDestroy {
  activeSegment: 'visit' | 'cash' | 'gaps' | 'tontine' = 'visit';
  gapQueue: RmCarnetGapQueue = 'PENDING';
  loading = false;
  offlineFallback = false;
  loadError: string | null = null;
  lastSyncAt: string | null = null;

  savingVisit = false;
  submittingRemittance = false;
  submittingEnrolment = false;

  visitCreditId: number | null = null;
  visitChannel: 'FIELD_VISIT' | 'PHONE_CALL' | 'WHATSAPP' | 'SMS' = 'FIELD_VISIT';
  visitOutcome: 'PROMISE_TO_PAY' | 'ABSENT' | 'UNREACHABLE' | 'REFUSAL' | 'DISPUTE' | 'MOVED' = 'PROMISE_TO_PAY';
  promisedAmount: number | null = null;
  promiseDueDate = new Date().toISOString().slice(0, 10);
  visitNote = '';

  tontineClientId: number | null = null;
  tontineCommercial = '';
  tontineDailyStake: number | null = null;
  tontineNote = '';

  localVisits: RmLocalVisitEntry[] = [];
  pendingPromises: RmPendingPromiseItem[] = [];
  pendingCash: RmPendingCashView | null = null;
  gaps: RmCarnetGapItem[] = [];
  enrolments: RmTontineEnrolmentItem[] = [];

  private readonly destroy$ = new Subject<void>();
  private activeLoadSub: Subscription | null = null;
  private loadSeq = 0;
  private destroyed = false;

  constructor(
    private readonly api: RmHubApiService,
    private readonly cache: RmHubCacheService,
    private readonly route: ActivatedRoute,
    private readonly alertCtrl: AlertController,
    private readonly toastCtrl: ToastController
  ) {
    this.cache.watchRestore(async () => {
      if (!this.destroyed) {
        await this.loadSegment();
      }
    });
  }

  ngOnInit(): void {
    this.route.queryParamMap.pipe(takeUntil(this.destroy$)).subscribe((params) => {
      const seg = params.get('segment');
      if (seg === 'visit' || seg === 'cash' || seg === 'gaps' || seg === 'tontine') {
        this.activeSegment = seg;
      }
      const creditId = Number(params.get('creditId'));
      if (Number.isFinite(creditId) && creditId > 0) {
        this.visitCreditId = creditId;
      }
      void this.loadSegment();
    });
  }

  ionViewWillEnter(): void {
    void this.loadSegment();
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.cancelActiveLoad();
    this.destroy$.next();
    this.destroy$.complete();
  }

  onSegmentChange(): void {
    void this.loadSegment();
  }

  refreshCurrentSegment(): void {
    void this.loadSegment();
  }

  prefillCredit(creditId: number): void {
    this.visitCreditId = creditId;
  }

  async loadGaps(): Promise<void> {
    const seq = this.beginLoad();
    const queue = this.gapQueue;
    const cached = await this.cache.loadCarnetGaps(queue);
    if (!this.isCurrentLoad(seq)) return;
    if (cached) {
      this.gaps = cached.data;
      this.lastSyncAt = cached.updatedAt;
    } else {
      this.gaps = [];
    }
    this.activeLoadSub = this.api.getMyCarnetGaps(queue).subscribe({
      next: async (res) => {
        if (!this.isCurrentLoad(seq)) return;
        const items = res ?? [];
        this.gaps = items;
        this.loading = false;
        this.offlineFallback = false;
        this.loadError = null;
        const saved = await this.cache.saveCarnetGaps(queue, items);
        if (this.isCurrentLoad(seq)) {
          this.lastSyncAt = saved.updatedAt;
        }
      },
      error: (err) => this.handleLoadError(seq, err, 'Impossible de charger les écarts de carnet.'),
    });
  }

  async loadSegment(): Promise<void> {
    if (this.activeSegment === 'gaps') {
      await this.loadGaps();
      return;
    }
    const seq = this.beginLoad();
    if (this.activeSegment === 'visit') {
      const [visits, cached] = await Promise.all([
        this.cache.loadLocalVisits(),
        this.cache.loadPendingPromises(),
      ]);
      if (!this.isCurrentLoad(seq)) return;
      this.localVisits = visits;
      if (cached) {
        this.pendingPromises = cached.data;
        this.lastSyncAt = cached.updatedAt;
      } else {
        this.pendingPromises = [];
      }
      this.activeLoadSub = this.api.listPendingPromises().subscribe({
        next: async (res) => {
          if (!this.isCurrentLoad(seq)) return;
          const items = res ?? [];
          this.pendingPromises = items;
          this.loading = false;
          this.offlineFallback = false;
          this.loadError = null;
          const saved = await this.cache.savePendingPromises(items);
          if (this.isCurrentLoad(seq)) {
            this.lastSyncAt = saved.updatedAt;
          }
        },
        error: (err) => this.handleLoadError(seq, err, 'Impossible de charger les promesses en cours.'),
      });
    } else if (this.activeSegment === 'cash') {
      const cached = await this.cache.loadPendingCash();
      if (!this.isCurrentLoad(seq)) return;
      if (cached) {
        this.pendingCash = cached.data;
        this.lastSyncAt = cached.updatedAt;
      } else {
        this.pendingCash = null;
      }
      this.activeLoadSub = this.api.getPendingCash().subscribe({
        next: async (res) => {
          if (!this.isCurrentLoad(seq)) return;
          this.pendingCash = res;
          this.loading = false;
          this.offlineFallback = false;
          this.loadError = null;
          const saved = await this.cache.savePendingCash(res);
          if (this.isCurrentLoad(seq)) {
            this.lastSyncAt = saved.updatedAt;
          }
        },
        error: (err) => this.handleLoadError(seq, err, 'Impossible de charger le solde caisse RM.'),
      });
    } else if (this.activeSegment === 'tontine') {
      const cached = await this.cache.loadTontineEnrolments();
      if (!this.isCurrentLoad(seq)) return;
      if (cached) {
        this.enrolments = cached.data;
        this.lastSyncAt = cached.updatedAt;
      } else {
        this.enrolments = [];
      }
      this.activeLoadSub = this.api.listTontineEnrolments().subscribe({
        next: async (res) => {
          if (!this.isCurrentLoad(seq)) return;
          const items = res ?? [];
          this.enrolments = items;
          this.loading = false;
          this.offlineFallback = false;
          this.loadError = null;
          const saved = await this.cache.saveTontineEnrolments(items);
          if (this.isCurrentLoad(seq)) {
            this.lastSyncAt = saved.updatedAt;
          }
        },
        error: (err) => this.handleLoadError(seq, err, 'Impossible de charger les inscriptions tontine RM.'),
      });
    }
  }

  async saveVisit(): Promise<void> {
    if (!this.visitCreditId || this.savingVisit) return;
    this.savingVisit = true;
    const localId = `visit_${this.visitCreditId}_${crypto.randomUUID()}`;
    const today = new Date();
    const visitDate = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
    const payload = {
      creditId: this.visitCreditId,
      visitDate,
      channel: this.visitChannel,
      outcome: this.visitOutcome,
      note: this.visitNote || undefined,
      promisedAmount: this.visitOutcome === 'PROMISE_TO_PAY' && this.promisedAmount ? this.promisedAmount : undefined,
      promiseDueDate: this.visitOutcome === 'PROMISE_TO_PAY' ? this.promiseDueDate : undefined,
    };
    try {
      const outcome = await this.api.recordFieldVisitOfflineFirst(localId, payload);
      this.localVisits = await this.cache.appendLocalVisit({
        localId,
        creditId: payload.creditId,
        channel: payload.channel,
        outcome: payload.outcome,
        promisedAmount: payload.promisedAmount,
        promiseDueDate: payload.promiseDueDate,
        note: payload.note,
        status: outcome.status === 'online' ? 'online' : 'offline',
        createdAt: new Date().toISOString(),
      });
      this.visitNote = '';
      await this.showToast(
        outcome.status === 'online'
          ? 'Visite synchronisée avec le serveur.'
          : 'Visite enregistrée hors ligne (file Sync v2).'
      );
      void this.loadSegment();
    } catch {
      await this.showToast("Erreur lors de l'enregistrement de la visite.");
    } finally {
      this.savingVisit = false;
    }
  }

  submitRemittance(): void {
    if (!this.pendingCash || this.submittingRemittance) return;
    this.submittingRemittance = true;
    const declaredAmount = this.pendingCash.totalCashInHand;
    void this.api.submitCashRemittance(declaredAmount, 'Soumis depuis mobile RM').then(async (outcome) => {
      this.submittingRemittance = false;
      await this.cache.persistRemittance(
        outcome.mutationId || `remit_${declaredAmount}`,
        { declaredAmount, note: 'Soumis depuis mobile RM' },
        outcome.status === 'online' ? 'online' : 'offline'
      );
      await this.showToast(
        outcome.status === 'online'
          ? 'Bordereau soumis à la caisse agence.'
          : 'Bordereau enregistré hors ligne (file Sync v2).'
      );
      void this.loadSegment();
    }).catch(async (err) => {
      this.submittingRemittance = false;
      await this.showToast(err?.message || 'Impossible de soumettre le bordereau.');
    });
  }

  downloadReceipt(operationId: number): void {
    this.api.downloadOperationReceiptPdf(operationId).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `recu_recouvrement_${operationId}.pdf`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: () => {
        void this.showToast('Impossible de télécharger le reçu PDF.');
      },
    });
  }

  async requestCancel(operationId: number): Promise<void> {
    const alert = await this.alertCtrl.create({
      header: "Demande d'annulation",
      inputs: [{ name: 'reason', type: 'text', placeholder: 'Motif obligatoire' }],
      buttons: [
        { text: 'Fermer', role: 'cancel' },
        {
          text: 'Envoyer',
          handler: (data) => {
            const reason = String(data?.reason ?? '').trim();
            if (!reason) return false;
            this.api.requestOperationCancel(operationId, reason).subscribe({
              next: () => {
                void this.showToast("Demande d'annulation transmise au gestionnaire.");
                void this.loadSegment();
              },
              error: (err) => {
                void this.showToast(err?.error?.message || "Impossible d'envoyer la demande d'annulation.");
              },
            });
            return true;
          },
        },
      ],
    });
    await alert.present();
  }

  async escalateGap(gap: RmCarnetGapItem): Promise<void> {
    if (!gap.decisionId) return;
    const decisionId = gap.decisionId;
    const alert = await this.alertCtrl.create({
      header: 'Escalader au gestionnaire',
      inputs: [{ name: 'note', type: 'text', placeholder: "Motif de l'escalade (obligatoire)" }],
      buttons: [
        { text: 'Annuler', role: 'cancel' },
        {
          text: 'Escalader',
          handler: (data) => {
            const note = String(data?.note ?? '').trim();
            if (!note) return false;
            this.api.escalateCarnetGap(decisionId, note).subscribe({
              next: () => {
                void this.showToast('Écart escaladé au gestionnaire.');
                void this.loadGaps();
              },
              error: (err) => {
                void this.showToast(err?.error?.message || "L'escalade a échoué.");
              },
            });
            return true;
          },
        },
      ],
    });
    await alert.present();
  }

  createEnrolment(): void {
    if (!this.tontineClientId || !this.tontineCommercial.trim() || !this.tontineDailyStake || this.submittingEnrolment) {
      return;
    }
    this.submittingEnrolment = true;
    void this.api
      .createTontineEnrolment({
        clientId: this.tontineClientId,
        commercialUsername: this.tontineCommercial.trim(),
        dailyStake: this.tontineDailyStake,
        note: this.tontineNote.trim() || undefined,
      })
      .then(async (outcome) => {
        this.submittingEnrolment = false;
        await this.cache.persistEnrolment(
          outcome.mutationId || `enrol_${this.tontineClientId}`,
          {
            clientId: this.tontineClientId,
            commercialUsername: this.tontineCommercial.trim(),
            dailyStake: this.tontineDailyStake,
            note: this.tontineNote.trim() || undefined,
          },
          outcome.status === 'online' ? 'online' : 'offline'
        );
        this.tontineClientId = null;
        this.tontineDailyStake = null;
        this.tontineNote = '';
        await this.showToast(
          outcome.status === 'online'
            ? 'Inscription tontine transmise au commercial.'
            : 'Inscription tontine enregistrée hors ligne (file Sync v2).'
        );
        void this.loadSegment();
      })
      .catch(async (err) => {
        this.submittingEnrolment = false;
        await this.showToast(err?.message || "Impossible d'enregistrer l'inscription tontine.");
      });
  }

  private beginLoad(): number {
    this.cancelActiveLoad();
    this.loadSeq += 1;
    this.loading = true;
    this.offlineFallback = false;
    this.loadError = null;
    this.lastSyncAt = null;
    return this.loadSeq;
  }

  private isCurrentLoad(seq: number): boolean {
    return !this.destroyed && seq === this.loadSeq;
  }

  private cancelActiveLoad(): void {
    if (this.activeLoadSub) {
      this.activeLoadSub.unsubscribe();
      this.activeLoadSub = null;
    }
  }

  private handleLoadError(seq: number, err: unknown, fallbackMessage: string): void {
    if (!this.isCurrentLoad(seq)) return;
    this.loading = false;
    if (this.isNetworkOfflineError(err)) {
      this.offlineFallback = true;
      this.loadError = null;
    } else {
      this.offlineFallback = false;
      const serverMsg = (err as { error?: { message?: string } })?.error?.message;
      this.loadError = serverMsg || fallbackMessage;
    }
  }

  private isNetworkOfflineError(err: unknown): boolean {
    const status = (err as { status?: number })?.status;
    if (status === 0) {
      return true;
    }
    return typeof navigator !== 'undefined' && navigator.onLine === false;
  }

  private async showToast(message: string): Promise<void> {
    const toast = await this.toastCtrl.create({ message, duration: 2500, position: 'bottom' });
    await toast.present();
  }
}
