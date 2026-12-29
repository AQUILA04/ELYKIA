import { Component, Optional } from '@angular/core';
import { Router } from '@angular/router';
import { Store } from '@ngrx/store';
import { from, Observable } from 'rxjs';
import { take } from 'rxjs/operators';
import { SyncError } from '../../../../models/sync.model';
import { SyncErrorService } from '../../../../core/services/sync-error.service';
import { syncEntityLabel } from '../../../../core/services/rm/rm-sync-failure';
import { selectAuthUser } from '../../../../store/auth/auth.selectors';
import { hasRecoveryManagerProfil } from '../../../../core/utils/rm-user.util';
import { AuthService } from '../../../../core/services/auth.service';
import { SyncOutboxRepository } from '../../../../core/sync-v2/sync-outbox.repository';
import { SyncEngineService } from '../../../../core/sync-v2/sync-engine.service';
import { OutboxMutation, SyncConflictRecord } from '../../../../core/sync-v2/sync-v2.models';
import { RmPendingSyncCoordinator } from '../../../../core/services/rm/rm-pending-sync.coordinator';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../../../environments/environment';

@Component({
  selector: 'app-sync-error-list',
  templateUrl: './sync-error-list.page.html',
  styleUrls: ['./sync-error-list.page.scss'],
  standalone: false
})
export class SyncErrorListPage {

  syncErrors$!: Observable<SyncError[]>;
  outboxErrors: OutboxMutation[] = [];
  conflictNotices: SyncConflictRecord[] = [];
  tontineRejections: Array<{ id: number; itemType: string; errorMessage: string; rejectedAt: string; mobileReference?: string | null }> = [];
  tontineRejectionsError = '';
  backHref = '/tabs/more';
  private currentUsername = '';

  constructor(
    private syncErrorService: SyncErrorService,
    private router: Router,
    private store: Store,
    @Optional() private authService?: AuthService,
    @Optional() private outboxRepo?: SyncOutboxRepository,
    @Optional() private syncEngine?: SyncEngineService,
    @Optional() private rmPendingSync?: RmPendingSyncCoordinator,
    @Optional() private http?: HttpClient
  ) { }

  ionViewWillEnter() {
    this.store.select(selectAuthUser).pipe(take(1)).subscribe(user => {
      this.backHref = hasRecoveryManagerProfil(user) ? '/rm/more' : '/tabs/more';
      this.currentUsername = user?.username || this.authService?.currentUser?.username || '';
      void this.loadOutboxAndConflicts();
      void this.loadTontineRejections();
    });
    this.loadErrors();
  }

  private async loadTontineRejections(): Promise<void> {
    if (!this.http) {
      return;
    }
    try {
      const page = await firstValueFrom(this.http.get<{
        content?: Array<{ id: number; itemType: string; errorMessage: string; rejectedAt: string; mobileReference?: string | null }>;
        data?: { content?: Array<{ id: number; itemType: string; errorMessage: string; rejectedAt: string; mobileReference?: string | null }> };
      }>(
        `${environment.apiUrl}/api/v2/tontine/sync-rejections?unresolvedOnly=true&size=50`
      ));
      this.tontineRejections = page.content ?? page.data?.content ?? [];
      this.tontineRejectionsError = '';
    } catch (error: unknown) {
      this.tontineRejections = [];
      this.tontineRejectionsError = error instanceof Error ? error.message : 'Impossible de charger les rejets tontine.';
    }
  }

  entityLabel(entityType: string): string {
    return syncEntityLabel(entityType);
  }

  loadErrors(event?: any) {
    this.syncErrors$ = from(this.syncErrorService.getSyncErrors());
    void this.loadOutboxAndConflicts();
    this.syncErrors$.subscribe(() => {
      if (event) {
        event.target.complete();
      }
    });
  }

  private async loadOutboxAndConflicts(): Promise<void> {
    if (!this.outboxRepo || !this.currentUsername) {
      return;
    }
    try {
      const [failed, conflicts] = await Promise.all([
        this.outboxRepo.listAllForCommercial(this.currentUsername, ['FAILED_PERMANENT', 'BLOCKED_BY_PARENT', 'CONFLICT']),
        this.outboxRepo.listConflicts(this.currentUsername)
      ]);
      this.outboxErrors = failed;
      this.conflictNotices = conflicts;
    } catch {
      this.outboxErrors = [];
      this.conflictNotices = [];
    }
  }

  async retryOutboxItem(item: OutboxMutation): Promise<void> {
    if (!this.outboxRepo || !this.currentUsername) {
      return;
    }
    await this.outboxRepo.retryMutationAndChildren(item.mutationId, this.currentUsername);
    if (item.aggregateType.startsWith('RM_') && this.rmPendingSync) {
      await this.rmPendingSync.syncNow('retry-outbox');
    } else if (this.syncEngine) {
      await this.syncEngine.syncNow({ commercialUsername: this.currentUsername, reason: 'retry-outbox' });
    }
    await this.loadOutboxAndConflicts();
  }

  async reattachToExistingClient(item: OutboxMutation): Promise<void> {
    if (!this.outboxRepo || !item.existingEntityUid || !this.currentUsername) {
      return;
    }
    await this.outboxRepo.reattachChildrenToExistingClient(item.aggregateUid, item.existingEntityUid, this.currentUsername);
    if (this.syncEngine) {
      await this.syncEngine.syncNow({ commercialUsername: this.currentUsername, reason: 'reattach-client' });
    }
    await this.loadOutboxAndConflicts();
  }

  async dismissConflict(conflict: SyncConflictRecord): Promise<void> {
    if (!this.outboxRepo) {
      return;
    }
    await this.outboxRepo.markConflictResolved(conflict.conflictId);
    this.conflictNotices = this.conflictNotices.filter(c => c.conflictId !== conflict.conflictId);
  }

  goToDetails(id: string) {
    this.router.navigate(['/sync-errors', id]);
  }

  handleRefresh(event: any) {
    this.loadErrors(event);
  }

  isValidDate(dateValue?: string | Date): boolean {
    if (!dateValue) return false;
    const date = dateValue instanceof Date ? dateValue : new Date(dateValue);
    return !isNaN(date.getTime());
  }
}
