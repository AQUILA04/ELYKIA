import { Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { Subject, Subscription } from 'rxjs';
import { debounceTime, distinctUntilChanged } from 'rxjs/operators';
import { TontineDeliveryBoardService } from '../../services/tontine-delivery-board.service';
import { AlertService } from 'src/app/shared/service/alert.service';
import {
  BOARD_PDF_SECTIONS,
  BOARD_STAGE_LABELS,
  BOARD_STALE_DAYS,
  BoardFilters,
  BoardMemberFilter,
  BoardPdfSection,
  BoardStage,
  BoardStageStat,
  TontineDeliveryBoardMember,
  TontineDeliveryBoardSummary
} from '../../models/tontine-delivery-board.model';

export type BoardView = 'board' | 'kanban' | 'prepare' | 'warehouse';

/** Liste paginée d'un filtre d'étape, chargée au défilement. */
export interface BoardMemberList {
  items: TontineDeliveryBoardMember[];
  total: number;
  page: number;
  loading: boolean;
  failed: boolean;
}

export interface KanbanColumn {
  stage: BoardStage;
  title: string;
  hint: string;
  tone: string;
}

const PAGE_SIZE = 20;
const VIEW_KEY = 'tontineDeliveryBoardView';

@Component({
  selector: 'app-tontine-delivery-board',
  templateUrl: './tontine-delivery-board.component.html',
  styleUrls: ['./tontine-delivery-board.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class TontineDeliveryBoardComponent implements OnInit, OnDestroy {
  readonly pdfSections = BOARD_PDF_SECTIONS;
  readonly staleDays = BOARD_STALE_DAYS;

  readonly kanbanColumns: KanbanColumn[] = [
    { stage: 'NO_ORDER', title: 'Pas de commande', hint: 'Solde disponible', tone: 'orange' },
    { stage: 'ORDERED', title: 'Commandé', hint: 'Stock pas encore demandé', tone: 'grey' },
    { stage: 'REQUESTED', title: 'Stock demandé', hint: 'Demande créée ou validée', tone: 'cyan' },
    { stage: 'WITH_COMMERCIAL', title: 'Chez le commercial', hint: 'Sorti du magasin, à remettre', tone: 'navy' },
    { stage: 'DELIVERED', title: 'Livré', hint: 'Remis au membre', tone: 'green' }
  ];

  readonly remainingChips: BoardMemberFilter[] =
    ['REMAINING', 'WITH_COMMERCIAL', 'REQUESTED', 'ORDERED', 'NO_ORDER', 'DELIVERED', 'DIRECT'];

  view: BoardView = 'board';
  currentDate = new Date();
  lastUpdate = new Date();

  filters: BoardFilters = { commercial: null, locality: null, search: '', plannedFrom: null, plannedTo: null };
  searchInput = '';

  summary: TontineDeliveryBoardSummary | null = null;
  summaryLoading = true;
  summaryFailed = false;

  remainingFilter: BoardMemberFilter = 'REMAINING';
  remaining: BoardMemberList = this.emptyList();
  kanban: Record<string, BoardMemberList> = {};

  pdfMenuOpen = false;
  pdfBusy: string | null = null;

  private clockId?: ReturnType<typeof setInterval>;
  private search$ = new Subject<string>();
  private subscriptions = new Subscription();
  /** Incrémenté à chaque rechargement : les réponses d'une génération périmée sont ignorées. */
  private generation = 0;
  private summaryGeneration = 0;

  constructor(
    private boardService: TontineDeliveryBoardService,
    private alertService: AlertService
  ) { }

  ngOnInit(): void {
    const saved = sessionStorage.getItem(VIEW_KEY);
    this.view = saved === 'kanban' || saved === 'prepare' || saved === 'warehouse' ? saved : 'board';
    this.clockId = setInterval(() => this.currentDate = new Date(), 1000);
    this.subscriptions.add(this.search$.pipe(debounceTime(350), distinctUntilChanged()).subscribe(value => {
      this.filters = { ...this.filters, search: value.trim() };
      this.reloadLists();
    }));
    this.refresh();
  }

  ngOnDestroy(): void {
    if (this.clockId) {
      clearInterval(this.clockId);
    }
    this.subscriptions.unsubscribe();
  }

  // ------------------------------------------------------------------ chargement

  refresh(): void {
    this.loadSummary();
    this.reloadLists();
  }

  private loadSummary(): void {
    const generation = ++this.summaryGeneration;
    this.summaryLoading = true;
    this.summaryFailed = false;
    this.boardService.getSummary(this.filters).subscribe({
      next: summary => {
        if (generation !== this.summaryGeneration) {
          return;
        }
        this.summary = summary;
        this.summaryLoading = false;
        this.lastUpdate = new Date();
      },
      error: () => {
        if (generation !== this.summaryGeneration) {
          return;
        }
        this.summaryLoading = false;
        this.summaryFailed = true;
        this.alertService.toastError('Le board des livraisons n\'a pas pu être chargé.', 'Erreur');
      }
    });
  }

  /** Remet les listes à zéro et charge leur première page. */
  private reloadLists(): void {
    if (this.view === 'prepare' || this.view === 'warehouse') {
      return;
    }
    this.generation++;
    this.remaining = this.emptyList();
    this.kanban = {};
    this.kanbanColumns.forEach(column => this.kanban[column.stage] = this.emptyList());
    if (this.view === 'kanban') {
      this.kanbanColumns.forEach(column => this.loadMore(this.kanban[column.stage], column.stage));
    } else {
      this.loadMore(this.remaining, this.remainingFilter);
    }
  }

  loadMore(list: BoardMemberList, stage: BoardMemberFilter): void {
    if (list.loading || list.failed || (list.page > 0 && list.items.length >= list.total)) {
      return;
    }
    const generation = this.generation;
    list.loading = true;
    this.boardService.getMembers(stage, this.filters, list.page, PAGE_SIZE).subscribe({
      next: page => {
        if (generation !== this.generation) {
          return;
        }
        list.items = [...list.items, ...page.content];
        list.total = page.totalElements;
        list.page += 1;
        list.loading = false;
      },
      error: () => {
        if (generation !== this.generation) {
          return;
        }
        list.loading = false;
        list.failed = true;
      }
    });
  }

  retry(list: BoardMemberList, stage: BoardMemberFilter): void {
    list.failed = false;
    this.loadMore(list, stage);
  }

  hasMore(list: BoardMemberList): boolean {
    return list.page === 0 || list.items.length < list.total;
  }

  // ------------------------------------------------------------------ filtres et vues

  setView(view: BoardView): void {
    if (this.view === view) {
      return;
    }
    this.view = view;
    sessionStorage.setItem(VIEW_KEY, view);
    this.reloadLists();
  }

  onCommercialSelected(username: string | null): void {
    if ((username || null) === this.filters.commercial) {
      return;
    }
    this.filters = { ...this.filters, commercial: username || null };
    this.refresh();
  }

  filterByCommercial(username: string): void {
    this.onCommercialSelected(username);
  }

  onLocalityChange(locality: string): void {
    this.filters = { ...this.filters, locality: locality || null };
    this.refresh();
  }

  /** Jour de livraison prévue (ou début de période) ; vide = pas de filtre. */
  onPlannedFromChange(value: string): void {
    this.setPlanned(value || null, this.filters.plannedTo ?? null);
  }

  onPlannedToChange(value: string): void {
    this.setPlanned(this.filters.plannedFrom ?? null, value || null);
  }

  /** Raccourcis : aujourd'hui, demain, cette semaine (lundi au dimanche). */
  setPlannedPreset(preset: 'today' | 'tomorrow' | 'week'): void {
    const today = new Date();
    if (preset === 'today') {
      this.setPlanned(this.toIsoDay(today), this.toIsoDay(today));
    } else if (preset === 'tomorrow') {
      const tomorrow = this.addDays(today, 1);
      this.setPlanned(this.toIsoDay(tomorrow), this.toIsoDay(tomorrow));
    } else {
      const monday = this.addDays(today, -((today.getDay() + 6) % 7));
      this.setPlanned(this.toIsoDay(monday), this.toIsoDay(this.addDays(monday, 6)));
    }
  }

  clearPlanned(): void {
    this.setPlanned(null, null);
  }

  get hasPlannedFilter(): boolean {
    return !!(this.filters.plannedFrom || this.filters.plannedTo);
  }

  private setPlanned(from: string | null, to: string | null): void {
    if (from === (this.filters.plannedFrom ?? null) && to === (this.filters.plannedTo ?? null)) {
      return;
    }
    this.filters = { ...this.filters, plannedFrom: from, plannedTo: to };
    // La date prévue ne change pas les indicateurs du résumé : seules les listes se rechargent.
    this.reloadLists();
  }

  private addDays(date: Date, days: number): Date {
    const copy = new Date(date.getFullYear(), date.getMonth(), date.getDate());
    copy.setDate(copy.getDate() + days);
    return copy;
  }

  /** AAAA-MM-JJ en heure locale (toISOString décalerait le jour selon le fuseau). */
  private toIsoDay(date: Date): string {
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${date.getFullYear()}-${month}-${day}`;
  }

  onSearchInput(value: string): void {
    this.searchInput = value;
    this.search$.next(value);
  }

  clearSearch(): void {
    this.onSearchInput('');
  }

  selectRemainingFilter(filter: BoardMemberFilter): void {
    this.remainingFilter = filter;
    this.remaining = this.emptyList();
    this.generation++;
    this.loadMore(this.remaining, filter);
  }

  // ------------------------------------------------------------------ chiffres

  stat(stage: BoardStage, direct = false): BoardStageStat | undefined {
    return this.summary?.stages.find(s => s.stage === stage && (stage !== 'DELIVERED' || s.direct === direct));
  }

  count(stage: BoardStage, direct = false): number {
    return this.stat(stage, direct)?.count ?? 0;
  }

  amount(stage: BoardStage, direct = false): number {
    return this.stat(stage, direct)?.amount ?? 0;
  }

  /** Nombre de membres derrière une pastille de la liste « Qui reste ». */
  chipCount(filter: BoardMemberFilter): number {
    if (!this.summary) {
      return 0;
    }
    switch (filter) {
      case 'REMAINING': return this.summary.totals.members - this.summary.totals.membersDelivered;
      case 'DELIVERED': return this.summary.totals.membersDelivered;
      case 'DIRECT': return this.summary.totals.membersDeliveredDirect;
      default: return this.count(filter);
    }
  }

  stageLabel(filter: BoardMemberFilter): string {
    return BOARD_STAGE_LABELS[filter];
  }

  percent(part: number, total: number): number {
    return total > 0 ? Math.round(part * 100 / total) : 0;
  }

  /** Largeur d'un segment de la barre des étapes, en pourcentage des membres. */
  segmentWidth(stage: BoardStage, direct = false): number {
    const members = this.summary?.totals.members ?? 0;
    return members > 0 ? this.count(stage, direct) * 100 / members : 0;
  }

  get remainingMembers(): number {
    return this.summary ? this.summary.totals.members - this.summary.totals.membersDelivered : 0;
  }

  get deliveredViaRequest(): number {
    return this.count('DELIVERED', false);
  }

  get rhythmMax(): number {
    return Math.max(1, ...(this.summary?.rhythm.days.map(d => d.delivered) ?? [1]));
  }

  articleShare(sortedOut: number, part: number): number {
    return sortedOut > 0 ? part * 100 / sortedOut : 0;
  }

  isStale(member: TontineDeliveryBoardMember): boolean {
    return member.stage === 'WITH_COMMERCIAL' && (member.daysWithCommercial ?? 0) > this.staleDays;
  }

  requestStatusLabel(status: string | null): string {
    switch (status) {
      case 'CREATED': return 'À valider';
      case 'VALIDATED': return 'Validée';
      case 'DELIVERED': return 'Sortie du magasin';
      default: return '—';
    }
  }

  // ------------------------------------------------------------------ PDF

  togglePdfMenu(): void {
    this.pdfMenuOpen = !this.pdfMenuOpen;
  }

  downloadPdf(section: BoardPdfSection): void {
    if (this.pdfBusy) {
      return;
    }
    this.pdfMenuOpen = false;
    this.pdfBusy = section;
    this.boardService.downloadPdf(section, this.filters).subscribe({
      next: blob => {
        this.pdfBusy = null;
        const url = window.URL.createObjectURL(blob);
        const anchor = document.createElement('a');
        anchor.href = url;
        anchor.download = `livraisons-tontine-${section.toLowerCase().replace(/_/g, '-')}.pdf`;
        anchor.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => {
        this.pdfBusy = null;
        this.alertService.toastError('Le PDF n\'a pas pu être téléchargé.', 'Erreur');
      }
    });
  }

  trackByMember(_: number, member: TontineDeliveryBoardMember): number {
    return member.memberId;
  }

  private emptyList(): BoardMemberList {
    return { items: [], total: 0, page: 0, loading: false, failed: false };
  }
}
