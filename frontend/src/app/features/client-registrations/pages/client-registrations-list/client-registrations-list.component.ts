import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component, HostListener, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { AlertService } from '@shared/service/alert.service';
import {
  ClientPhotoKind,
  ClientPhotoSize,
  ClientPhotoUrlService
} from '@shared/service/client-photo-url.service';
import {
  ClientRegistration,
  ClientRegistrationService
} from '../../services/client-registration.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-client-registrations-list',
  templateUrl: './client-registrations-list.component.html',
  styleUrls: ['./client-registrations-list.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [StatusFrPipe, CommonModule, ReactiveFormsModule, RouterModule],
})
export class ClientRegistrationsListComponent implements OnInit, OnDestroy {
  registrations: ClientRegistration[] = [];
  agents: any[] = [];
  loading = false;
  depositFilter: 'all' | 'with' | 'without' = 'all';
  selected: ClientRegistration | null = null;
  activateForm: FormGroup;
  currentDate = new Date();
  lastUpdate = new Date();
  photoPreviewUrl: string | null = null;
  photoPreviewSafeUrl: SafeResourceUrl | null = null;
  photoPreviewIsPdf = false;
  photoPreviewTitle = '';
  private photoPreviewObjectUrl: string | null = null;
  pageIndex = 0;
  pageSize = 20;
  totalElements = 0;
  totalPages = 1;
  private dateIntervalId?: ReturnType<typeof setInterval>;
  private readonly brokenPhotoUrls = new Set<string>();
  /** Signed URLs keyed by `${clientId}:${kind}:${size}` — never use raw MinIO DTO URLs in <img>. */
  private readonly signedUrls = new Map<string, string | null>();

  constructor(
    private registrationService: ClientRegistrationService,
    private alertService: AlertService,
    private fb: FormBuilder,
    private clientPhotoUrlService: ClientPhotoUrlService,
    private cdr: ChangeDetectorRef,
    private sanitizer: DomSanitizer,
  ) {
    this.activateForm = this.fb.group({
      collector: ['', Validators.required],
      tontineCollector: ['', Validators.required],
      validateInitialDeposit: [true],
      quarter: [''],
    });
  }

  ngOnInit(): void {
    this.dateIntervalId = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);
    this.registrationService.getAgents().subscribe({
      next: (agents) => { this.agents = agents ?? []; },
      error: () => { this.agents = []; }
    });
    this.load();
  }

  ngOnDestroy(): void {
    if (this.dateIntervalId) {
      clearInterval(this.dateIntervalId);
    }
  }

  get withDepositCount(): number {
    return this.registrations.filter((r) => r.hasInitialDeposit).length;
  }

  get canGoPrev(): boolean {
    return this.pageIndex > 0;
  }

  get canGoNext(): boolean {
    return this.pageIndex + 1 < this.totalPages;
  }

  get pageLabel(): string {
    if (this.totalElements === 0) {
      return '0 inscription';
    }
    const from = this.pageIndex * this.pageSize + 1;
    const to = Math.min((this.pageIndex + 1) * this.pageSize, this.totalElements);
    return `${from}–${to} sur ${this.totalElements}`;
  }

  setDepositFilter(filter: 'all' | 'with' | 'without'): void {
    this.depositFilter = filter;
    this.pageIndex = 0;
    this.load();
  }

  goToPrevPage(): void {
    if (!this.canGoPrev) {
      return;
    }
    this.pageIndex -= 1;
    this.load();
  }

  goToNextPage(): void {
    if (!this.canGoNext) {
      return;
    }
    this.pageIndex += 1;
    this.load();
  }

  load(): void {
    this.loading = true;
    const hasDeposit =
      this.depositFilter === 'with' ? true :
      this.depositFilter === 'without' ? false :
      null;
    this.registrationService.list('PENDING', hasDeposit, this.pageIndex, this.pageSize).subscribe({
      next: (page) => {
        this.registrations = page.content;
        this.totalElements = page.totalElements;
        this.totalPages = Math.max(1, page.totalPages);
        this.pageIndex = page.number;
        this.pageSize = page.size || this.pageSize;
        this.loading = false;
        this.lastUpdate = new Date();
        this.prefetchProfilThumbs(page.content);
      },
      error: () => {
        this.loading = false;
        this.alertService.showError('Impossible de charger les inscriptions.');
      }
    });
  }

  openDetail(row: ClientRegistration): void {
    this.selected = row;
    const quarter = this.activateForm.get('quarter');
    if (row.customQuarter) {
      quarter?.setValidators([
        Validators.required,
        Validators.maxLength(100),
        ClientRegistrationsListComponent.requiredTrimmed,
        ClientRegistrationsListComponent.notOtherLabel,
      ]);
    } else {
      quarter?.clearValidators();
    }
    quarter?.updateValueAndValidity();
    this.activateForm.reset({
      collector: row.collector || '',
      tontineCollector: row.tontineCollector || '',
      validateInitialDeposit: true,
      quarter: row.customQuarter ? (row.quarter || '') : '',
    });
    this.ensureSignedUrl(row.clientId, 'PROFIL', 'THUMB', !!(row.profilPhotoThumbUrl || row.profilPhotoUrl));
    this.ensureSignedUrl(row.clientId, 'CARD', 'THUMB', !!(row.cardPhotoThumbUrl || row.cardPhotoUrl));
  }

  closeDetail(): void {
    this.selected = null;
    this.closePhotoPreview();
  }

  openPhotoPreview(kind: ClientPhotoKind, row: ClientRegistration | null, title: string): void {
    if (!row) {
      return;
    }
    const hasPhoto = kind === 'PROFIL'
      ? !!(row.profilPhotoUrl || row.profilPhotoThumbUrl)
      : !!(row.cardPhotoUrl || row.cardPhotoThumbUrl);
    if (!hasPhoto) {
      return;
    }
    const cached = this.signedSrc(row.clientId, kind, 'ORIGINAL')
      || this.signedSrc(row.clientId, kind, 'THUMB');
    if (cached) {
      this.photoPreviewUrl = cached;
      this.photoPreviewTitle = title;
      this.photoPreviewIsPdf = false;
      this.photoPreviewSafeUrl = null;
    }
    this.clientPhotoUrlService.getUrl(row.clientId, kind, 'ORIGINAL').subscribe({
      next: (entry) => {
        const url = entry?.url || this.signedSrc(row.clientId, kind, 'THUMB');
        if (!url || this.brokenPhotoUrls.has(url)) {
          return;
        }
        this.signedUrls.set(this.signedKey(row.clientId, kind, 'ORIGINAL'), entry?.url ?? null);
        this.photoPreviewUrl = url;
        this.photoPreviewTitle = title;
        this.photoPreviewIsPdf = false;
        this.photoPreviewSafeUrl = null;
      }
    });
  }

  closePhotoPreview(): void {
    if (this.photoPreviewObjectUrl) {
      URL.revokeObjectURL(this.photoPreviewObjectUrl);
      this.photoPreviewObjectUrl = null;
    }
    this.photoPreviewUrl = null;
    this.photoPreviewSafeUrl = null;
    this.photoPreviewIsPdf = false;
    this.photoPreviewTitle = '';
  }

  openDepositProof(row: ClientRegistration | null): void {
    if (!row?.initialDepositId || !row.initialDepositHasProof) {
      return;
    }
    this.registrationService.downloadDepositProof(row.initialDepositId).subscribe({
      next: (blob) => {
        this.closePhotoPreview();
        const type = row.initialDepositProofContentType || blob.type || '';
        this.photoPreviewIsPdf = type.includes('pdf');
        this.photoPreviewObjectUrl = URL.createObjectURL(blob);
        this.photoPreviewUrl = this.photoPreviewObjectUrl;
        // blob: from authenticated API stream — required for iframe[src] PDF preview
        this.photoPreviewSafeUrl = this.sanitizer.bypassSecurityTrustResourceUrl(this.photoPreviewObjectUrl); // NOSONAR
        this.photoPreviewTitle = `Justificatif dépôt — ${row.fullName || row.clientId}`;
        this.cdr.markForCheck();
      },
      error: () => this.alertService.toastError('Impossible d\'ouvrir le justificatif du dépôt.'),
    });
  }

  /** Miniature pour liste / vignette (URL signée uniquement). */
  listPhotoSrc(row: ClientRegistration): string | null {
    if (!(row.profilPhotoThumbUrl || row.profilPhotoUrl)) {
      return null;
    }
    return this.firstLoadable(this.signedSrc(row.clientId, 'PROFIL', 'THUMB'));
  }

  /** Miniature détail profil. */
  profilThumbSrc(row: ClientRegistration): string | null {
    if (!(row.profilPhotoThumbUrl || row.profilPhotoUrl)) {
      return null;
    }
    return this.firstLoadable(this.signedSrc(row.clientId, 'PROFIL', 'THUMB'));
  }

  /** Thumb pièce (URL signée). */
  cardThumbSrc(row: ClientRegistration): string | null {
    if (!(row.cardPhotoThumbUrl || row.cardPhotoUrl)) {
      return null;
    }
    return this.firstLoadable(this.signedSrc(row.clientId, 'CARD', 'THUMB'));
  }

  /** Image injoignable : bascule sur les initiales. */
  onPhotoError(url: string | null | undefined): void {
    if (!url) {
      return;
    }
    this.brokenPhotoUrls.add(url);
    if (this.photoPreviewUrl === url) {
      this.closePhotoPreview();
    }
  }

  private prefetchProfilThumbs(rows: ClientRegistration[]): void {
    const ids = rows
      .filter((r) => !!(r.profilPhotoThumbUrl || r.profilPhotoUrl))
      .map((r) => r.clientId);
    if (ids.length === 0) {
      return;
    }
    this.clientPhotoUrlService.getUrls(ids, 'PROFIL', 'THUMB').subscribe({
      next: (entries) => {
        for (const entry of entries) {
          this.signedUrls.set(this.signedKey(entry.clientId, 'PROFIL', 'THUMB'), entry.url);
        }
        this.cdr.markForCheck();
      }
    });
  }

  private ensureSignedUrl(
    clientId: number,
    kind: ClientPhotoKind,
    size: ClientPhotoSize,
    hasStoredUrl: boolean
  ): void {
    if (!hasStoredUrl || this.signedUrls.has(this.signedKey(clientId, kind, size))) {
      return;
    }
    this.clientPhotoUrlService.getUrl(clientId, kind, size).subscribe({
      next: (entry) => {
        this.signedUrls.set(this.signedKey(clientId, kind, size), entry?.url ?? null);
        this.cdr.markForCheck();
      }
    });
  }

  private signedSrc(clientId: number, kind: ClientPhotoKind, size: ClientPhotoSize): string | null {
    return this.signedUrls.get(this.signedKey(clientId, kind, size)) ?? null;
  }

  private signedKey(clientId: number, kind: ClientPhotoKind, size: ClientPhotoSize): string {
    return `${clientId}:${kind}:${size}`;
  }

  private firstLoadable(...urls: (string | null | undefined)[]): string | null {
    return urls.find((url): url is string => !!url && !this.brokenPhotoUrls.has(url)) ?? null;
  }

  getInitials(row: ClientRegistration | null | undefined): string {
    if (!row) {
      return '?';
    }
    const first = (row.firstname || '').trim().charAt(0);
    const last = (row.lastname || '').trim().charAt(0);
    const pair = `${first}${last}`.toUpperCase();
    if (pair.trim()) {
      return pair;
    }
    const fromFull = (row.fullName || '').trim().replace(/\s+/g, ' ');
    if (!fromFull) {
      return '?';
    }
    const parts = fromFull.split(' ');
    if (parts.length >= 2) {
      return `${parts[0].charAt(0)}${parts[1].charAt(0)}`.toUpperCase();
    }
    return fromFull.slice(0, 2).toUpperCase();
  }

  /** Teinte stable d’avatar (0–5) dérivée du nom. */
  avatarTone(row: ClientRegistration | null | undefined): number {
    const key = `${row?.firstname || ''}|${row?.lastname || ''}|${row?.fullName || ''}`;
    let hash = 0;
    for (let i = 0; i < key.length; i++) {
      hash = (hash * 31 + key.charCodeAt(i)) >>> 0;
    }
    return hash % 6;
  }

  private static requiredTrimmed(control: { value: unknown }): { required: true } | null {
    return String(control.value ?? '').trim() ? null : { required: true };
  }

  private static notOtherLabel(control: { value: unknown }): { otherLabel: true } | null {
    const value = String(control.value ?? '').trim().replace(/\s+/g, ' ').toLowerCase();
    return value === 'autres (à préciser)' ? { otherLabel: true } : null;
  }

  @HostListener('document:keydown.escape')
  onEscapeKey(): void {
    if (this.photoPreviewUrl) {
      this.closePhotoPreview();
    }
  }

  activate(): void {
    if (!this.selected || this.activateForm.invalid) {
      this.activateForm.markAllAsTouched();
      return;
    }
    const body = this.activateForm.value;
    const payload: {
      collector: string;
      tontineCollector: string;
      validateInitialDeposit: boolean;
      quarter?: string;
    } = {
      collector: body.collector,
      tontineCollector: body.tontineCollector,
      validateInitialDeposit: !!body.validateInitialDeposit,
    };
    if (this.selected.customQuarter) {
      payload.quarter = String(body.quarter ?? '').trim().replace(/\s+/g, ' ');
    }
    this.registrationService.activate(this.selected.clientId, payload).subscribe({
      next: () => {
        this.alertService.showSuccess('Inscription validée.');
        this.selected = null;
        this.load();
      },
      error: (err) => {
        this.alertService.showError(err?.error?.message || 'Échec de la validation.');
      }
    });
  }

  reject(): void {
    if (!this.selected) return;
    const reason = window.prompt('Motif du refus :');
    if (!reason || !reason.trim()) {
      return;
    }
    this.registrationService.reject(this.selected.clientId, reason.trim()).subscribe({
      next: () => {
        this.alertService.showSuccess('Inscription refusée.');
        this.selected = null;
        this.load();
      },
      error: (err) => {
        this.alertService.showError(err?.error?.message || 'Échec du refus.');
      }
    });
  }

  agentLabel(agent: any): string {
    const name = `${agent?.firstname || ''} ${agent?.lastname || ''}`.trim();
    return name ? `${name} (${agent?.username})` : (agent?.username || '');
  }
}
