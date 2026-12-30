import { Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { Observable } from 'rxjs';
import { CarnetEcartService } from '../../services/carnet-ecart.service';
import {
  CarnetEcartBulkResult,
  CarnetEcartDomain,
  CarnetEcartItem,
  CarnetEcartQueue
} from '../../models/carnet-ecart.model';
import { UserService } from '@features/user/service/user.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import { AlertService } from '@shared/service/alert.service';

@Component({
  selector: 'app-carnet-ecart-list',
  templateUrl: './carnet-ecart-list.component.html',
  styleUrls: ['./carnet-ecart-list.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class CarnetEcartListComponent implements OnInit, OnDestroy {
  items: CarnetEcartItem[] = [];
  selected = new Set<string>();
  queue: CarnetEcartQueue = 'PENDING';
  domain: CarnetEcartDomain | '' = '';
  commercial = '';
  loading = false;
  acting = false;
  errorMessage = '';
  resultMessage = '';
  currentDate = new Date();
  lastUpdate = new Date();
  showReject = false;
  rejectNote = '';
  pendingKeys: string[] = [];
  showAccept = false;
  acceptPreviewAmount = 0;
  selectedTontineInverse = 0;
  selectedCreditInverse = 0;
  adhesionWarnings: string[] = [];
  stakeWarnings: string[] = [];

  private clock?: ReturnType<typeof setInterval>;

  readonly monthLabels = ['', 'Janvier', 'Février', 'Mars', 'Avril', 'Mai', 'Juin',
    'Juillet', 'Août', 'Septembre', 'Octobre', 'Novembre', 'Décembre'];

  constructor(
    private carnetEcartService: CarnetEcartService,
    private userService: UserService,
    private alertService: AlertService
  ) {}

  ngOnInit(): void {
    this.clock = setInterval(() => this.currentDate = new Date(), 1000);
    this.load();
  }

  ngOnDestroy(): void {
    if (this.clock) {
      clearInterval(this.clock);
    }
  }

  /** Le chef de recouvrement constate et escalade, il ne tranche pas (accepter/rejeter réservé au gestionnaire). */
  get isRecoveryManager(): boolean {
    return this.userService.hasProfile(UserProfile.RECOVERY_MANAGER) && !this.canFilterCommercial;
  }

  canEscalate(item: CarnetEcartItem): boolean {
    return this.isRecoveryManager && item.status === 'REJECTED' && !item.escalated && !!item.decisionId;
  }

  askEscalate(item: CarnetEcartItem): void {
    if (!this.canEscalate(item) || !item.decisionId) {
      return;
    }
    const decisionId = item.decisionId;
    const note = window.prompt('Motif de l\'escalade vers le gestionnaire (obligatoire) :', item.rejectionNote ? `Rejet : ${item.rejectionNote}` : '')?.trim();
    if (!note) {
      return;
    }
    this.acting = true;
    this.errorMessage = '';
    this.resultMessage = '';
    this.carnetEcartService.escalate(decisionId, note).subscribe({
      next: (outcome) => {
        this.acting = false;
        this.resultMessage = outcome?.message || 'Écart escaladé au gestionnaire.';
        this.load();
      },
      error: (err: { error?: { message?: string } }) => {
        this.acting = false;
        this.errorMessage = err?.error?.message || 'L\'escalade n\'a pas abouti.';
      }
    });
  }

  get canFilterCommercial(): boolean {
    return this.userService.hasProfile(UserProfile.GESTIONNAIRE)
      || this.userService.hasProfile(UserProfile.ADMIN)
      || this.userService.hasProfile(UserProfile.SUPER_ADMIN);
  }

  get pendingCount(): number {
    return this.items.filter(item => item.acceptableAmount > 0).length;
  }

  get acceptableTotal(): number {
    return this.items.reduce((sum, item) => sum + (item.acceptableAmount || 0), 0);
  }

  get allSelected(): boolean {
    return this.items.length > 0 && this.items.every(item => this.selected.has(item.key));
  }

  get selectedKeys(): string[] {
    return Array.from(this.selected);
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.selected.clear();
    const commercial = this.canFilterCommercial ? this.commercial.trim() : undefined;
    this.carnetEcartService.list(this.queue, this.domain, commercial).subscribe({
      next: items => {
        this.items = items || [];
        this.loading = false;
        this.lastUpdate = new Date();
      },
      error: () => {
        this.loading = false;
        this.errorMessage = 'La liste des écarts n’a pas pu être chargée.';
      }
    });
  }

  toggleAll(checked: boolean): void {
    this.selected.clear();
    if (checked) {
      this.items.forEach(item => this.selected.add(item.key));
    }
  }

  toggle(key: string, checked: boolean): void {
    if (checked) {
      this.selected.add(key);
    } else {
      this.selected.delete(key);
    }
  }

  get canRevertAlignment(): boolean {
    return this.userService.hasProfile(UserProfile.ADMIN)
      || this.userService.hasProfile(UserProfile.SUPER_ADMIN);
  }

  canAccept(item: CarnetEcartItem): boolean {
    if (item.domain === 'TONTINE') {
      return (item.acceptableAmount || 0) > 0 || (item.pendingInverseAmount || 0) > 0;
    }
    return (item.acceptableAmount || 0) > 0 || (item.pendingInverseAmount || 0) > 0;
  }

  canRevert(item: CarnetEcartItem): boolean {
    return this.canRevertAlignment
      && item.domain === 'CREDIT'
      && item.status === 'ACCEPTED'
      && item.direction === 'SYSTEM_ABOVE_NOTEBOOK'
      && !!item.decisionId;
  }

  askAccept(keys: string[]): void {
    if (!keys.length) {
      return;
    }
    this.pendingKeys = keys;
    const selected = this.items.filter(item => keys.includes(item.key));
    this.acceptPreviewAmount = selected.reduce((sum, item) => sum + (item.acceptableAmount || 0), 0);
    this.selectedTontineInverse = selected
      .filter(item => item.domain === 'TONTINE' && (item.pendingInverseAmount || 0) > 0)
      .length;
    this.selectedCreditInverse = selected
      .filter(item => item.domain === 'CREDIT' && (item.acceptableAmount || 0) <= 0 && (item.pendingInverseAmount || 0) > 0)
      .length;
    this.adhesionWarnings = selected
      .filter(item => !!item.adhesionWillMoveTo)
      .map(item => `${item.clientName || item.subjectReference || 'Ce membre'} : adhésion reculée au ${this.formatIsoDate(item.adhesionWillMoveTo)}`);
    this.stakeWarnings = selected.flatMap(item =>
      (item.months || [])
        .filter(month => month.status === 'PENDING' && month.declaredDailyAmount != null && month.declaredDailyAmount > 0)
        .map(month => `${this.monthLabel(month.month, month.year)} : mise ${Math.round(month.declaredDailyAmount || 0)} FCFA pour ${item.commercialUsername || 'le commercial'}`)
    );
    this.showAccept = true;
    this.showReject = false;
  }

  confirmAccept(): void {
    this.showAccept = false;
    this.run(this.carnetEcartService.accept(this.pendingKeys));
  }

  askRevert(item: CarnetEcartItem): void {
    if (!this.canRevert(item) || !item.decisionId) {
      return;
    }
    void this.alertService.showConfirmation(
      'Revenir en arrière',
      'Les recouvrements annulés seront rétablis et le montant réenregistré sera retiré. Continuer ?',
      'Oui',
      'Annuler'
    ).then((confirmed) => {
      if (!confirmed || !item.decisionId) {
        return;
      }
      this.acting = true;
      this.errorMessage = '';
      this.resultMessage = '';
      this.carnetEcartService.revert(item.decisionId).subscribe({
        next: (outcome) => {
          this.acting = false;
          this.resultMessage = outcome?.message || 'Alignement annulé.';
          this.load();
        },
        error: (err: { error?: { message?: string } }) => {
          this.acting = false;
          this.errorMessage = err?.error?.message || 'Le retour en arrière n’a pas abouti.';
        }
      });
    }).catch(() => {
      // Dialog fermé sans choix explicite.
    });
  }

  askReject(keys: string[]): void {
    if (!keys.length) {
      return;
    }
    this.pendingKeys = keys;
    this.rejectNote = '';
    this.showReject = true;
    this.showAccept = false;
  }

  confirmReject(): void {
    const note = this.rejectNote.trim();
    if (!note) {
      this.errorMessage = 'Indiquez le motif du rejet.';
      return;
    }
    this.showReject = false;
    this.run(this.carnetEcartService.reject(this.pendingKeys, note));
  }

  cancelDialog(): void {
    this.showAccept = false;
    this.showReject = false;
    this.pendingKeys = [];
  }

  private formatIsoDate(value: string | null | undefined): string {
    if (!value) {
      return '';
    }
    const [year, month, day] = value.split('-');
    if (!year || !month || !day) {
      return value;
    }
    return `${day}/${month}/${year}`;
  }

  domainLabel(item: CarnetEcartItem): string {
    return item.domain === 'TONTINE' ? 'Tontine' : 'Vente';
  }

  directionLabel(item: CarnetEcartItem): string {
    if (item.direction === 'SYSTEM_ABOVE_NOTEBOOK') {
      return 'Système supérieur';
    }
    if (item.direction === 'MIXED') {
      return 'Écarts des deux sens';
    }
    return 'Carnet supérieur';
  }

  monthLabel(month: number, year: number): string {
    return `${this.monthLabels[month] || month} ${year}`;
  }

  private run(request: Observable<CarnetEcartBulkResult>): void {
    this.acting = true;
    this.errorMessage = '';
    this.resultMessage = '';
    request.subscribe({
      next: (result: CarnetEcartBulkResult) => {
        this.acting = false;
        this.resultMessage = this.summarize(result);
        this.load();
      },
      error: (err: { error?: { message?: string } }) => {
        this.acting = false;
        this.errorMessage = err?.error?.message || 'Le traitement n’a pas abouti.';
      }
    });
  }

  private summarize(result: CarnetEcartBulkResult): string {
    const ok = result?.succeeded?.length || 0;
    const ignored = result?.ignored?.length || 0;
    const errors = result?.errors?.length || 0;
    const parts = [`${ok} traité(s)`];
    if (ignored) {
      parts.push(`${ignored} ignoré(s)`);
    }
    if (errors) {
      const first = result.errors[0]?.message;
      parts.push(`${errors} en erreur${first ? ' — ' + first : ''}`);
    }
    return parts.join(' · ');
  }
}
