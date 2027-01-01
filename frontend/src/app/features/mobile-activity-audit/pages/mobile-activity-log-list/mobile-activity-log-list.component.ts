import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { AlertService } from '@shared/service/alert.service';
import {
  MOBILE_AUDIT_CATEGORY_LABELS,
  MOBILE_AUDIT_ENTITY_OPTIONS,
  MOBILE_AUDIT_EVENT_OPTIONS,
  MOBILE_AUDIT_SOURCE_LABELS,
  MobileAuditCategory,
  MobileAuditSource,
  isMobileFailureEvent,
  mobileAuditEventLabel,
  mobileAuditProfilLabel,
} from '../../constants/mobile-audit-taxonomy';
import {
  MobileActivityAuditService,
  MobileActivityLog,
  MobileActivityLogFilters,
  MobileActivityLogSummary,
} from '../../services/mobile-activity-audit.service';

type AuditRange = 'today' | '24h' | '7d' | '30d';

const RANGE_HOURS: Record<Exclude<AuditRange, 'today'>, number> = { '24h': 24, '7d': 24 * 7, '30d': 24 * 30 };

@Component({
  selector: 'app-mobile-activity-log-list',
  templateUrl: './mobile-activity-log-list.component.html',
  styleUrls: ['./mobile-activity-log-list.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, MatPaginatorModule],
})
export class MobileActivityLogListComponent implements OnInit, OnDestroy {
  rows: MobileActivityLog[] = [];
  summary: MobileActivityLogSummary | null = null;
  loading = false;
  selected: MobileActivityLog | null = null;
  sessionEvents: MobileActivityLog[] = [];
  sessionLoading = false;
  showSessionPanel = false;
  currentDate = new Date();
  lastUpdate = new Date();
  pageIndex = 0;
  pageSize = 50;
  totalElements = 0;

  readonly categoryLabels = MOBILE_AUDIT_CATEGORY_LABELS;
  readonly sourceLabels = MOBILE_AUDIT_SOURCE_LABELS;
  readonly eventOptions = MOBILE_AUDIT_EVENT_OPTIONS;
  readonly entityOptions = MOBILE_AUDIT_ENTITY_OPTIONS;
  readonly eventLabel = mobileAuditEventLabel;
  readonly profilLabel = mobileAuditProfilLabel;
  readonly isFailureEvent = isMobileFailureEvent;

  private range: AuditRange = '7d';
  filters: MobileActivityLogFilters = this.defaultFilters();
  offlineFilter: '' | 'true' | 'false' = '';
  selectedEventTypes: string[] = [];
  singleEventType = '';

  private dateIntervalId?: ReturnType<typeof setInterval>;

  constructor(
    private readonly auditService: MobileActivityAuditService,
    private readonly alertService: AlertService,
  ) {}

  ngOnInit(): void {
    this.dateIntervalId = setInterval(() => (this.currentDate = new Date()), 1000);
    this.load();
  }

  ngOnDestroy(): void {
    clearInterval(this.dateIntervalId);
  }

  load(): void {
    this.loading = true;
    const query = this.buildFilters();
    this.auditService.search(query, this.pageIndex, this.pageSize).subscribe({
      next: (page) => {
        this.rows = page.content ?? [];
        this.totalElements = page.totalElements ?? 0;
        this.lastUpdate = new Date();
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.alertService.showError('Impossible de charger le journal mobile terrain.');
      },
    });
    this.auditService.summary(query).subscribe({
      next: (res) => (this.summary = res),
      error: () => (this.summary = null),
    });
  }

  /** Relance la recherche sur une fenêtre qui se termine maintenant : « Filtrer » et « Actualiser ». */
  applyFilters(): void {
    this.slideWindow();
    this.pageIndex = 0;
    this.load();
  }

  clearFilters(): void {
    this.resetFilterState();
    this.applyFilters();
  }

  private slideWindow(): void {
    const now = new Date();
    const from =
      this.range === 'today'
        ? new Date(now.getFullYear(), now.getMonth(), now.getDate(), 0, 0, 0, 0)
        : new Date(now.getTime() - RANGE_HOURS[this.range] * 3600 * 1000);
    this.filters.from = from.toISOString();
    this.filters.to = now.toISOString();
  }

  private resetFilterState(): void {
    this.range = '7d';
    this.filters = this.defaultFilters();
    this.offlineFilter = '';
    this.selectedEventTypes = [];
    this.singleEventType = '';
  }

  onSingleEventTypeChange(value: string): void {
    this.singleEventType = value;
    this.selectedEventTypes = value ? [value] : [];
  }

  applyPreset(preset: 'promoters' | 'rm' | 'offline' | 'syncErrors' | 'authFail'): void {
    this.resetFilterState();
    this.range = '24h';

    if (preset === 'promoters') {
      this.filters.actorProfil = 'PROMOTER';
    } else if (preset === 'rm') {
      this.filters.actorProfil = 'RECOVERY_MANAGER';
    } else if (preset === 'offline') {
      this.offlineFilter = 'true';
    } else if (preset === 'syncErrors') {
      this.filters.outcome = 'FAILURE';
    } else if (preset === 'authFail') {
      this.selectedEventTypes = [
        'LOGIN_FAILED',
        'TOKEN_REFRESH_FAILED',
        'SESSION_EXPIRED',
        'SESSION_EXPIRED_KEPT_DATA',
        'DEVICE_NOT_AUTHORIZED',
      ];
    }
    this.applyFilters();
  }

  setRangePreset(range: AuditRange): void {
    this.range = range;
    this.applyFilters();
  }

  onPage(event: PageEvent): void {
    this.pageIndex = event.pageIndex;
    this.pageSize = event.pageSize;
    this.load();
  }

  openDetail(row: MobileActivityLog): void {
    this.resetDrawer(row);
  }

  closeDetail(): void {
    this.resetDrawer(null);
  }

  openSession(row: MobileActivityLog): void {
    if (!row.sessionId) {
      this.alertService.showError('Aucune session associée à cet événement.');
      return;
    }
    this.resetDrawer(row, true);
    this.sessionLoading = true;
    this.auditService.sessionTimeline(row.sessionId, this.filters.from, this.filters.to).subscribe({
      next: (events) => {
        this.sessionEvents = events;
        this.sessionLoading = false;
      },
      error: () => {
        this.sessionLoading = false;
        this.alertService.showError('Impossible de charger la timeline de session.');
      },
    });
  }

  filterByUsername(row: MobileActivityLog): void {
    this.applyQuickFilter('username', row.username);
  }

  filterByDevice(row: MobileActivityLog): void {
    this.applyQuickFilter('deviceId', row.deviceId);
  }

  filterBySession(row: MobileActivityLog): void {
    this.applyQuickFilter('sessionId', row.sessionId);
  }

  private applyQuickFilter(
    field: 'username' | 'deviceId' | 'sessionId',
    value: string | null | undefined,
  ): void {
    if (!value) {
      return;
    }
    this.filters[field] = value;
    this.closeDetail();
    this.applyFilters();
  }

  private resetDrawer(row: MobileActivityLog | null, showSession = false): void {
    this.selected = row;
    this.showSessionPanel = showSession;
    this.sessionEvents = [];
  }

  copyText(value: string | null | undefined): void {
    if (!value) {
      return;
    }
    navigator.clipboard?.writeText(value).then(
      () => this.alertService.showSuccess('Copié dans le presse-papiers.'),
      () => this.alertService.showError('Copie impossible.'),
    );
  }

  exportCsv(): void {
    const maxRows = 5000;
    const filters = this.buildFilters();
    this.loading = true;
    this.auditService
      .search(filters, 0, Math.min(maxRows, Math.max(this.totalElements, this.pageSize)))
      .subscribe({
        next: (page) => {
          const rows = page.content ?? [];
          const truncated = (page.totalElements ?? 0) > rows.length;
          const csv = this.toCsv(rows);
          this.downloadCsv(csv, `journal-mobile-terrain-${new Date().toISOString().slice(0, 10)}.csv`);
          this.loading = false;
          if (truncated) {
            this.alertService.showError(
              `Export limité à ${rows.length} lignes sur ${page.totalElements}. Affinez les filtres.`,
            );
          } else {
            this.alertService.showSuccess(`Export de ${rows.length} événement(s).`);
          }
        },
        error: () => {
          this.loading = false;
          this.alertService.showError('Export CSV impossible.');
        },
      });
  }

  categoryLabel(category: string | null | undefined): string {
    if (!category) {
      return '—';
    }
    return this.categoryLabels[category as MobileAuditCategory] ?? category;
  }

  sourceLabel(source: string | null | undefined): string {
    if (!source) {
      return '—';
    }
    return this.sourceLabels[source as MobileAuditSource] ?? source;
  }

  prettyMetadata(metadata: Record<string, unknown> | null | undefined): string {
    if (!metadata) {
      return '—';
    }
    try {
      return JSON.stringify(metadata, null, 2);
    } catch {
      return String(metadata);
    }
  }

  private defaultFilters(): MobileActivityLogFilters {
    const now = new Date();
    const from = new Date(now.getTime() - 7 * 24 * 3600 * 1000);
    return {
      from: from.toISOString(),
      to: now.toISOString(),
      username: '',
      actorProfil: '',
      category: '',
      source: '',
      outcome: '',
      platform: '',
      appVersion: '',
      deviceId: '',
      entityType: '',
      entityUid: '',
      q: '',
    };
  }

  private buildFilters(): MobileActivityLogFilters {
    let offline: boolean | null = null;
    if (this.offlineFilter === 'true') {
      offline = true;
    } else if (this.offlineFilter === 'false') {
      offline = false;
    }
    return {
      ...this.filters,
      offline,
      eventType: this.selectedEventTypes.length ? this.selectedEventTypes : undefined,
    };
  }

  private toCsv(rows: MobileActivityLog[]): string {
    const header = [
      'Date action (GMT)',
      'Date réception (GMT)',
      'Agent',
      'Profil',
      'Agence ID',
      'Hors ligne',
      'Source',
      'Catégorie',
      'Événement',
      'Entité',
      'UID Entité',
      'Écran',
      'HTTP',
      'Message',
      'Appareil',
      'Session',
      'Plateforme',
      'Version',
    ];
    const escape = (val: unknown): string => {
      const s = val === null || val === undefined ? '' : String(val);
      return `"${s.replace(/"/g, '""')}"`;
    };
    const lines = [header.map(escape).join(';')];
    for (const r of rows) {
      lines.push(
        [
          r.occurredAt,
          r.receivedAt,
          r.username,
          r.actorProfil,
          r.agencyId,
          r.offline ? 'OUI' : 'NON',
          r.source,
          r.category,
          r.eventType,
          r.entityType,
          r.entityUid,
          r.screen,
          r.httpStatus,
          r.message,
          r.deviceId,
          r.sessionId,
          r.platform,
          r.appVersion,
        ]
          .map(escape)
          .join(';'),
      );
    }
    return '\uFEFF' + lines.join('\n');
  }

  private downloadCsv(content: string, filename: string): void {
    const blob = new Blob([content], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    URL.revokeObjectURL(url);
  }
}
