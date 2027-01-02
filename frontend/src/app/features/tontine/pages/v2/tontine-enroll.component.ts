import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { Client, ClientService } from '@features/client/service/client.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineSessionRow, TontineV2Service, apiMessage } from '../../tontine-v2.service';
import { TontinePackV2Service, TontinePackView } from '../../services/tontine-pack-v2.service';
import { NotebookMonth, TontineRmEnrolmentService } from '../../services/tontine-rm-enrolment.service';
import { NgxPermissionsService } from 'ngx-permissions';
import { DecimalPipe } from '@angular/common';
import { packShortfall } from '../../services/tontine-pack-sheet';
import { TontineChoice, TontineChoiceSlot, TontinePackChoicesComponent } from './tontine-pack-choices.component';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-tontine-enroll',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, DecimalPipe, FormsModule, RouterLink, ElyPageHeaderComponent, TontinePackChoicesComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Sessions & membres"
        title="Nouvelle adhésion"
        subtitle="Un client n'a qu'un seul membre par session ; il peut adhérer à plusieurs sessions distinctes."
        icon="person_add"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/members">Annuler</a>
          <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="saving()" (click)="submit()">
            Inscrire le membre
          </button>
        </div>
      </ely-page-header>

      <section class="tontine-split">
        <div class="tontine-card">
          <h2>Client et mise</h2>
          <label class="tontine-field">
            <span>Rechercher un client actif (RG-30)</span>
            <input
              class="tontine-input"
              [ngModel]="clientSearch()"
              (ngModelChange)="onClientSearch($event)"
              placeholder="Nom, prénom, téléphone ou numéro de pièce…"
              data-testid="e2e-tontine-enroll-client-search"
            />
          </label>
          @if (clientResults().length > 0) {
            <div class="tontine-client-picker">
              @for (c of clientResults(); track c.id) {
                <div class="tontine-client-row">
                  <span>
                    <strong>{{ c.lastname }} {{ c.firstname }}</strong>
                    · {{ c.phone || '—' }} · {{ c.tontineCollector || c.collector || 'sans commercial' }}
                  </span>
                  <button type="button" class="tontine-btn" (click)="pickClient(c)">Choisir</button>
                </div>
              }
            </div>
          }
          @if (selectedClient(); as picked) {
            <div class="tontine-note">
              <span>Client sélectionné : <strong>{{ picked.lastname }} {{ picked.firstname }}</strong> (#{{ picked.id }}, {{ picked.phone }})</span>
            </div>
          }

          <div class="tontine-grid2">
            <label class="tontine-field">
              <span>Session</span>
              <select class="tontine-input" [ngModel]="sessionId" (ngModelChange)="onSessionChange($event)">
                @for (s of sessions(); track s.id) {
                  <option [ngValue]="s.id">{{ s.name }} ({{ s.status | statusFr }})</option>
                }
              </select>
            </label>
            <label class="tontine-field">
              <span>Fréquence</span>
              <select class="tontine-input" [(ngModel)]="frequency">
                <option value="DAILY">Quotidienne</option>
                <option value="WEEKLY">Hebdomadaire</option>
                <option value="MONTHLY">Mensuelle</option>
              </select>
            </label>
            <label class="tontine-field">
              <span>Mise par jour (F CFA)</span>
              <input class="tontine-input tontine-mono" type="number" min="100" step="100" [(ngModel)]="amount"
                [readonly]="selectedPackIds().length > 0" data-testid="e2e-tontine-enroll-amount" />
            </label>
          </div>
          @if (packs().length > 0) {
            <fieldset class="tontine-packs" data-testid="e2e-tontine-enroll-packs">
              <legend>Packs (aucun : formule libre)</legend>
              @for (pack of packs(); track pack.id) {
                <label>
                  <input type="checkbox" [checked]="selectedPackIds().includes(pack.id)" (change)="togglePack(pack.id)" />
                  {{ pack.name }} · {{ pack.associatedDailyStake }} F CFA par jour
                  @if (selectedPackIds().includes(pack.id) && shortfall(pack) > 0) {
                    <strong class="tontine-muted" data-testid="e2e-tontine-enroll-shortfall">
                      · manque prévu à la fin de session : {{ shortfall(pack) | number:'1.0-0' }} F CFA, à compléter plus tard
                    </strong>
                  }
                </label>
                @if (selectedPackIds().includes(pack.id)) {
                  <app-tontine-pack-choices [packName]="pack.name" [slots]="choiceSlots(pack)"
                    (chosen)="setChoices(pack.id, $event)" />
                }
              }
              @if (selectedPackIds().length > 0) {
                <span class="tontine-muted">La mise est celle des packs choisis.</span>
              }
            </fieldset>
          }
          @if (isClosedSession()) {
            <fieldset class="tontine-packs" data-testid="e2e-tontine-enroll-notebook">
              <legend>Contrôle de carnet (obligatoire après la clôture)</legend>
              @for (row of notebook; track $index) {
                <div class="tontine-client-row">
                  <input class="tontine-input" type="month" [(ngModel)]="row.period" aria-label="Mois" />
                  <input class="tontine-input" [(ngModel)]="row.commercialUsername" placeholder="Commercial" />
                  <input class="tontine-input tontine-mono" type="number" min="0" [(ngModel)]="row.notebookAmount"
                    placeholder="Montant au carnet" />
                </div>
              }
              <button type="button" class="tontine-btn" (click)="addNotebookRow()">Ajouter un mois</button>
            </fieldset>
          }
          <div class="tontine-note">
            <span>{{ staffFeeLabel() }}</span>
          </div>
          @if (staffFee() > 0) {
            <label class="tontine-field">
              <span>
                <input type="checkbox" [(ngModel)]="feeConfirmed" />
                J'ai encaissé le droit d'entrée de {{ staffFee() }} F CFA
              </span>
            </label>
          }
          <label class="tontine-field">
            <span>Observations (optionnel)</span>
            <input class="tontine-input" [(ngModel)]="notes" placeholder="Note conservée sur la première période de mise" />
          </label>
        </div>

        <aside class="tontine-card">
          <h2>Règles d'adhésion</h2>
          <div class="tontine-note"><span>Seuls les clients <strong>actifs</strong> peuvent adhérer à une nouvelle session (RG-30 / RG-31). Client dormant ? <a routerLink="/client/list">Renouveler sa fiche</a>.</span></div>
          <div class="tontine-note"><span>Le client doit être rattaché à un commercial tontine actif dans l'agence.</span></div>
          <div class="tontine-note"><span>Part société V3 : une mise par mois entamé, puis une par bloc de 31 jours.</span></div>
          <div class="tontine-note"><span>La session doit être ouverte et dans ses dates effectives.</span></div>
        </aside>
      </section>
    </div>
  `,
  styles: [
    TONTINE_PAGE_STYLES,
    `
      .tontine-packs {
        display: flex; flex-direction: column; gap: 6px; margin: 0 0 10px; padding: 8px 10px;
        border: 1px solid var(--ely-border); border-radius: var(--ely-radius-sm); font-size: 13px;
      }
      .tontine-client-picker { display: flex; flex-direction: column; gap: 6px; margin-bottom: 10px; }
      .tontine-client-row {
        display: flex; justify-content: space-between; align-items: center; gap: 8px;
        padding: 8px 10px; border: 1px solid var(--ely-border); border-radius: var(--ely-radius-sm);
        background: var(--ely-surface-page); font-size: 13px;
      }
    `,
  ],
})
export class TontineEnrollComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly packApi = inject(TontinePackV2Service);
  private readonly clientService = inject(ClientService);
  private readonly router = inject(Router);
  private readonly alerts = inject(AlertService);

  readonly sessions = signal<TontineSessionRow[]>([]);
  readonly saving = signal(false);
  readonly clientSearch = signal('');
  readonly clientResults = signal<Client[]>([]);
  readonly selectedClient = signal<Client | null>(null);
  readonly packs = signal<TontinePackView[]>([]);
  readonly selectedPackIds = signal<number[]>([]);
  private readonly choices = signal<Record<number, TontineChoice[]>>({});

  private readonly rmApi = inject(TontineRmEnrolmentService);
  private readonly permissions = inject(NgxPermissionsService);
  notebook: Array<{ period: string; commercialUsername: string; notebookAmount: number | null }> = [];
  private readonly notebookReference = `RM-WEB-${Date.now()}-${crypto.getRandomValues(new Uint32Array(1))[0]}`;

  sessionId: number | null = null;
  frequency = 'DAILY';
  amount = 1000;
  notes = '';
  feeConfirmed = false;

  /** Chef de recouvrement et gestionnaire : route dédiée, sessions clôturées comprises (RG-33). */
  usesRmRoute(): boolean {
    const granted = this.permissions.getPermissions();
    return !!(granted['ROLE_TONTINE_RM_ENROL'] || granted['ROLE_ADMIN']);
  }

  isClosedSession(): boolean {
    return this.sessions().find((row) => row.id === this.sessionId)?.status === 'CLOSED';
  }

  addNotebookRow(): void {
    this.notebook = [
      ...this.notebook,
      { period: '', commercialUsername: this.selectedClient()?.tontineCollector ?? '', notebookAmount: null },
    ];
  }

  private notebookMonths(): NotebookMonth[] {
    return this.notebook
      .filter((row) => row.period && row.commercialUsername && row.notebookAmount !== null)
      .map((row) => ({
        year: Number(row.period.slice(0, 4)),
        month: Number(row.period.slice(5, 7)),
        commercialUsername: row.commercialUsername.trim(),
        notebookAmount: Number(row.notebookAmount),
      }));
  }

  staffFee(): number {
    const session = this.sessions().find((row) => row.id === this.sessionId);
    return Number(session?.membershipFeeStaff ?? 0);
  }

  staffFeeLabel(): string {
    const fee = this.staffFee();
    return fee > 0
      ? `Droit d'entrée — inscription interne : ${fee} F CFA. Distinct de la mise.`
      : 'Adhésion gratuite pour l’inscription interne.';
  }

  ngOnInit(): void {
    this.api.sessions({ status: 'ACTIVE', page: 0, size: 50 }).subscribe({
      next: (page) => {
        this.sessions.update((closed) => [...page.content, ...closed]);
        if (page.content.length > 0) {
          this.onSessionChange(page.content[0].id);
        }
      },
    });
    if (this.usesRmRoute()) {
      this.api.sessions({ status: 'CLOSED', page: 0, size: 20 }).subscribe({
        next: (page) => {
          this.sessions.update((open) => [...open, ...page.content]);
          if (this.sessionId === null && page.content.length > 0) {
            this.onSessionChange(page.content[0].id);
          }
        },
      });
    }
  }

  onSessionChange(sessionId: number | null): void {
    this.sessionId = sessionId;
    this.packs.set([]);
    this.selectedPackIds.set([]);
    this.choices.set({});
    if (!sessionId) return;
    this.packApi.listPublished(sessionId).subscribe({
      next: (packs) => this.packs.set(packs),
      error: (err) => this.alerts.showError(apiMessage(err, 'Les packs de la session ne sont pas disponibles.')),
    });
  }

  shortfall(pack: { packPrice: number; associatedDailyStake: number }): number {
    const session = this.sessions().find((row) => row.id === this.sessionId);
    return packShortfall(Number(pack.packPrice), Number(pack.associatedDailyStake), session?.endDate, new Date());
  }

  togglePack(packId: number): void {
    const current = this.selectedPackIds();
    const next = current.includes(packId) ? current.filter((id) => id !== packId) : [...current, packId];
    this.selectedPackIds.set(next);
    if (next.length > 0) {
      this.amount = this.packs()
        .filter((pack) => next.includes(pack.id))
        .reduce((total, pack) => total + Number(pack.associatedDailyStake), 0);
    }
  }

  /** Postes d'une offre avec l'article retenu à l'écran. */
  choiceSlots(pack: TontinePackView): TontineChoiceSlot[] {
    const chosen = this.choices()[pack.id] ?? [];
    return pack.items.map((item) => ({
      packItemId: item.id,
      slotLabel: item.slotLabel || item.articleName,
      articleId: chosen.find((c) => c.packItemId === item.id)?.articleId ?? item.articleId,
      defaultArticleId: item.articleId,
      variants: item.variants ?? [],
    }));
  }

  setChoices(packId: number, choices: TontineChoice[]): void {
    this.choices.update((all) => ({ ...all, [packId]: choices }));
  }

  /** Choix des seuls packs cochés ; sans personnalisation le serveur retient les défauts. */
  private packChoices(): Array<{ packId: number; packItemId: number; articleId: number }> | undefined {
    const rows = this.selectedPackIds().flatMap((packId) =>
      (this.choices()[packId] ?? []).map((c) => ({ packId, ...c })),
    );
    return rows.length ? rows : undefined;
  }

  onClientSearch(query: string): void {
    this.clientSearch.set(query);
    const trimmed = query.trim();
    if (trimmed.length < 2) {
      this.clientResults.set([]);
      return;
    }
    this.clientService.getClients(0, 10, 'id,desc', '', trimmed, false, undefined, 'ALL', true, 'ACTIVE').subscribe({
      next: (resp) => {
        this.clientResults.set(resp?.data?.content ?? []);
      },
      error: () => {
        this.clientResults.set([]);
      },
    });
  }

  pickClient(client: Client): void {
    this.selectedClient.set(client);
    this.clientResults.set([]);
    this.clientSearch.set(`${client.lastname} ${client.firstname}`);
  }

  submit(): void {
    const clientId = this.selectedClient()?.id;
    if (!clientId || clientId <= 0 || !this.amount || this.amount < 100) {
      this.alerts.showWarning("Choisissez un client dans la recherche et indiquez une mise d'au moins 100 FCFA par jour.");
      return;
    }
    if (this.staffFee() > 0 && !this.feeConfirmed) {
      this.alerts.showWarning("Confirmez l'encaissement du droit d'entrée.");
      return;
    }
    const months = this.isClosedSession() ? this.notebookMonths() : [];
    if (this.isClosedSession() && months.length === 0) {
      this.alerts.showWarning('Après la clôture, saisissez au moins un mois du carnet.');
      return;
    }
    const member = {
      clientId,
      sessionId: this.sessionId,
      frequency: this.frequency,
      amount: this.amount,
      tontinePackIds: this.selectedPackIds().length > 0 ? this.selectedPackIds() : undefined,
      packChoices: this.packChoices(),
      notes: this.notes.trim() || undefined,
      membershipFeeAmount: this.staffFee(),
      membershipFeeConfirmed: this.staffFee() > 0 ? this.feeConfirmed : false,
    };
    const request: Observable<unknown> = this.usesRmRoute()
      ? this.rmApi.enrol({
          member,
          fieldControl: months.length > 0 ? { reference: this.notebookReference, months } : undefined,
        })
      : this.api.enrollMember(member);
    this.saving.set(true);
    request
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.alerts.showSuccess('Membre inscrit dans la session.');
          this.router.navigate(['/tontine/members']);
        },
        error: (err) => {
          this.saving.set(false);
          this.alerts.showError(apiMessage(err, "Impossible d'inscrire ce membre."));
        },
      });
  }
}
