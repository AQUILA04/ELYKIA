import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineMemberRow, TontineV2Service, apiMessage, downloadBlob, fcfa } from '../../tontine-v2.service';
import { TontineMemberPackView, TontinePackV2Service } from '../../services/tontine-pack-v2.service';

@Component({
  selector: 'app-tontine-collection-form',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, RouterLink, ElyPageHeaderComponent, ElyPillComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Cotisations · Saisie bureau"
        title="Saisir une collecte"
        subtitle="La référence d'idempotence est générée sur le poste : un second envoi ne double jamais la collecte."
        icon="add_card"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/collections">Retour aux collectes</a>
          <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="saving()" (click)="submit()">
            Enregistrer la collecte
          </button>
        </div>
      </ely-page-header>

      <section class="tontine-split">
        <div class="tontine-card">
          <h2>Collecte</h2>
          <div class="tontine-grid2">
            <label class="tontine-field">
              <span>Membre</span>
              <input class="tontine-input" data-testid="e2e-tontine-collection-member" [ngModel]="memberQuery"
                (ngModelChange)="onMemberQuery($event)" placeholder="Nom, téléphone ou commercial" />
              @if (selectedMember(); as m) {
                <span class="tontine-muted">{{ m.clientName }} · {{ m.sessionName }} · mise {{ money(m.dailyStake) }}</span>
              }
            </label>
            <label class="tontine-field">
              <span>Montant (F CFA)</span>
              <input class="tontine-input tontine-mono" type="number" min="100" step="100" [(ngModel)]="amount" />
            </label>
            <label class="tontine-field">
              <span>Jour d'encaissement (registre Finance)</span>
              <input class="tontine-input tontine-mono" type="date" [(ngModel)]="receivedOn" />
            </label>
            <label class="tontine-field">
              <span>Jour de cotisation soldé</span>
              <input class="tontine-input tontine-mono" type="date" [(ngModel)]="cotisationDate" />
            </label>
          </div>
          @if (memberResults().length > 0) {
            <div class="tontine-note">
              @for (m of memberResults(); track m.id) {
                <button type="button" class="tontine-btn" (click)="chooseMember(m)">
                  {{ m.clientName }} · {{ m.clientPhone }} · {{ m.commercialUsername }} · {{ m.sessionName }}
                </button>
              }
            </div>
          }
          @if (memberPacks().length > 1) {
            <fieldset class="tontine-note" data-testid="e2e-tontine-collection-packs">
              <legend>Packs couverts par ce versement (aucun coché : tous)</legend>
              @for (pack of memberPacks(); track pack.packId) {
                <label>
                  <input type="checkbox" [checked]="coveredPackIds().includes(pack.packId)" (change)="togglePack(pack.packId)" />
                  {{ pack.packName }} · {{ money(pack.dailyStake) }} par jour
                </label>
              }
            </fieldset>
          }
          <label class="tontine-field">
            <span>Observations (optionnel)</span>
            <input class="tontine-input" [(ngModel)]="notes" placeholder="Ex. Rattrapage validé par le chef de recouvrement" />
          </label>
          <label class="tontine-actions">
            <input type="checkbox" [(ngModel)]="balanceTopUp" />
            <span class="tontine-muted">Complément de solde (exempt de part société)</span>
          </label>
          @if (isCatchup()) {
            <div class="tontine-note">
              <ely-pill tone="info">Rattrapage</ely-pill>
              <span>Le jour de cotisation est antérieur au jour d'encaissement (limite configurée dans les paramètres Tontine).</span>
            </div>
          }
        </div>

        <aside class="tontine-card">
          <h2>Effet sur Finance et reçu</h2>
          <dl class="tontine-kv">
            <div class="tontine-kv__row"><dt>Montant saisi</dt><dd>{{ money(amount) }}</dd></div>
            <div class="tontine-kv__row"><dt>Jour « à verser » Finance</dt><dd>{{ receivedOn }}</dd></div>
            <div class="tontine-kv__row"><dt>Catégorie registre</dt><dd>TONTINE</dd></div>
            <div class="tontine-kv__row"><dt>Référence idempotente</dt><dd>{{ reference }}</dd></div>
          </dl>
          @if (lastCreatedId(); as cid) {
            <div class="tontine-note">
              <ely-pill tone="ok">Enregistrée</ely-pill>
              <span>Collecte #{{ cid }} créée.</span>
            </div>
            <button type="button" class="tontine-btn tontine-btn--primary" (click)="downloadReceipt(cid)">
              Télécharger le reçu PDF (à la demande)
            </button>
          }
        </aside>
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineCollectionFormComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly route = inject(ActivatedRoute);
  private readonly packApi = inject(TontinePackV2Service);
  private readonly alerts = inject(AlertService);

  readonly saving = signal(false);
  readonly lastCreatedId = signal<number | null>(null);
  readonly memberPacks = signal<TontineMemberPackView[]>([]);
  readonly coveredPackIds = signal<number[]>([]);

  readonly selectedMember = signal<TontineMemberRow | null>(null);
  readonly memberResults = signal<TontineMemberRow[]>([]);

  memberId: number | null = null;
  memberQuery = '';
  amount = 1000;
  receivedOn = new Date().toISOString().slice(0, 10);
  cotisationDate = new Date().toISOString().slice(0, 10);
  notes = '';
  balanceTopUp = false;
  reference = this.nextReference();

  ngOnInit(): void {
    const mid = this.route.snapshot.queryParamMap.get('memberId');
    if (mid) {
      this.onMemberChange(Number(mid));
      this.api.member(Number(mid)).subscribe({
        next: (m) => {
          if (this.memberId !== m.id) return;
          this.selectedMember.set(m);
          this.memberQuery = m.clientName;
        },
        error: (err) => this.alerts.showError(apiMessage(err, 'Membre introuvable.')),
      });
    }
  }

  onMemberQuery(value: string): void {
    this.memberQuery = value;
    // Toute nouvelle saisie annule le choix : la collecte ne part jamais sur un membre qui n'est plus affiché.
    this.selectedMember.set(null);
    this.onMemberChange(null);
    const term = value.trim();
    if (term.length < 2) {
      this.memberResults.set([]);
      return;
    }
    this.api.members({ search: term, page: 0, size: 10 }).subscribe({
      next: (page) => {
        if (this.memberQuery.trim() === term) this.memberResults.set(page.content);
      },
      error: () => this.memberResults.set([]),
    });
  }

  chooseMember(member: TontineMemberRow): void {
    this.selectedMember.set(member);
    this.memberQuery = member.clientName;
    this.memberResults.set([]);
    this.onMemberChange(member.id);
  }

  onMemberChange(memberId: number | null): void {
    this.memberId = memberId;
    this.memberPacks.set([]);
    this.coveredPackIds.set([]);
    if (!memberId || memberId <= 0) return;
    this.packApi.memberPacks(memberId).subscribe({
      next: (packs) => {
        // Une réponse tardive pour un autre membre est ignorée.
        if (this.memberId === memberId) this.memberPacks.set(packs);
      },
      error: () => this.memberPacks.set([]),
    });
  }

  togglePack(packId: number): void {
    const current = this.coveredPackIds();
    this.coveredPackIds.set(
      current.includes(packId) ? current.filter((id) => id !== packId) : [...current, packId],
    );
  }

  isCatchup(): boolean {
    return Boolean(this.cotisationDate && this.receivedOn && this.cotisationDate < this.receivedOn);
  }

  submit(): void {
    if (!this.memberId || this.memberId <= 0 || !this.amount || this.amount <= 0) {
      this.alerts.showWarning('Renseignez un membre et un montant strictement positif.');
      return;
    }
    this.saving.set(true);
    this.api
      .recordCollection({
        memberId: this.memberId,
        amount: this.amount,
        coveredPackIds: this.coveredPackIds().length > 0 ? this.coveredPackIds() : undefined,
        cotisationDate: this.cotisationDate,
        receivedOn: this.receivedOn,
        reference: this.reference,
        notes: this.notes.trim() || undefined,
        balanceTopUp: this.balanceTopUp,
      })
      .subscribe({
        next: (res) => {
          this.saving.set(false);
          const created = res as { id?: number };
          this.lastCreatedId.set(created?.id ?? null);
          this.reference = this.nextReference();
          this.alerts.showSuccess('Collecte enregistrée.');
        },
        error: (err) => {
          this.saving.set(false);
          this.alerts.showError(apiMessage(err, 'Collecte refusée.'));
        },
      });
  }

  downloadReceipt(id: number): void {
    this.api.collectionReceiptPdf(id).subscribe({
      next: (blob) => downloadBlob(blob, `recu-cotisation-${id}.pdf`),
      error: (err) => this.alerts.showError(apiMessage(err, 'Téléchargement impossible.')),
    });
  }

  money(v: number): string {
    return fcfa(v);
  }

  private nextReference(): string {
    return `WEB-${Date.now().toString(36).toUpperCase()}`;
  }
}
