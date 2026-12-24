import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom, map } from 'rxjs';
import { DistributionRepository } from '../../repositories/distribution.repository';
import { DistributionRepositoryExtensions } from '../../repositories/distribution.repository.extensions';
import { AuthService } from '../auth.service';
import { SyncErrorService } from '../sync-error.service';
import { Distribution } from '../../../models/distribution.model';
import { DistributionItem } from '../../../models/distribution-item.model';
import { DistributionSyncRequest, DistributionSyncResponse } from '../../../models/sync.model';
import { ApiResponse } from '../../../models/api-response.model';
import { BaseSyncService } from './base-sync.service';
import { DateFilter } from '../../models/date-filter.model';
import { Store } from '@ngrx/store';
import * as DistributionActions from '../../../store/distribution/distribution.actions';

@Injectable({
    providedIn: 'root'
})
export class DistributionSyncService extends BaseSyncService<Distribution, DistributionRepository> {
    private failedClientIds: string[] = [];


    constructor(
        protected override http: HttpClient,
        protected override repository: DistributionRepository,
        protected override authService: AuthService,
        protected override syncErrorService: SyncErrorService,
        private readonly distributionRepositoryExtensions: DistributionRepositoryExtensions,
        private readonly store: Store
    ) {
        super(http, repository, authService, syncErrorService, 'distribution');
    }

    private syncConsentCode: string | undefined;

    setFailedClientIds(ids: string[]) {
        this.failedClientIds = ids;
    }

    setSyncConsentCode(code: string) {
        this.syncConsentCode = code;
    }

    /**
     * Synchronize a batch of unsynced distributions
     * Overridden to handle failedClientIds dependency
     */
    override async syncBatch(limit: number = 20, dateFilter?: DateFilter): Promise<{ success: number; errors: number; failedIds: string[] }> {
        const unsyncedDistributions = await this.fetchUnsynced(limit, dateFilter);

        let success = 0;
        let errors = 0;
        const failedIds: string[] = [];

        for (const distribution of unsyncedDistributions) {
            if (this.failedClientIds.includes(distribution.clientId)) {
                errors++;
                await this.syncErrorService.logSyncError(
                    'distribution',
                    distribution.id,
                    'SKIP',
                    new Error('Parent client failed sync'),
                    distribution,
                    `Distribution ${distribution.reference || distribution.id}`,
                    distribution
                );
                continue;
            }

            try {
                await this.syncSingle(distribution);
                success++;
            } catch (error) {
                errors++;
                failedIds.push(distribution.id);
                await this.handleError(distribution.id, 'CREATE', error, distribution, `Distribution ${distribution.reference || distribution.id}`);
                if (this.isBadRequest(error)) {
                    await this.repository.markAsRefused(distribution.id, this.refusalMessage(error));
                }
            }
        }

        return { success, errors, failedIds };
    }

    async syncSingle(item: Distribution): Promise<any> {
        return this.syncSingleDistribution(item);
    }

    /**
     * Crée une distribution sur le serveur sans modifier SQLite (online-first).
     */
    async postCreateDistribution(distribution: Distribution, items: DistributionItem[]): Promise<DistributionSyncResponse> {
        const syncRequest = await this.prepareDistributionSyncRequestFromItems(distribution, items);
        const headers = this.getAuthHeaders();

        const response = await firstValueFrom(
            this.http.post<DistributionSyncResponse>(`${this.baseUrl}/api/v2/sales/distributions`, syncRequest, { headers })
                .pipe(map((data) => ({ data } as ApiResponse<DistributionSyncResponse>)))
        );

        if (!response?.data) {
            throw new Error(response?.message || 'Invalid response from server for distribution sync');
        }

        return response.data;
    }

    protected override async fetchUnsynced(limit: number, dateFilter?: DateFilter): Promise<Distribution[]> {
        const commercialUsername = this.authService.currentUser?.username || '';
        if (!commercialUsername) return [];

        const page = await this.distributionRepositoryExtensions.findByCommercialPaginated(
            commercialUsername,
            0,
            limit,
            { isSync: false, isLocal: true }
        );
        return page.content;
    }

    private async syncSingleDistribution(distribution: Distribution): Promise<DistributionSyncResponse> {
        const syncRequest = await this.prepareDistributionSyncRequest(distribution);
        const headers = this.getAuthHeaders();

        const response = await firstValueFrom(
            this.http.post<DistributionSyncResponse>(`${this.baseUrl}/api/v2/sales/distributions`, syncRequest, { headers })
                .pipe(map((data) => ({ data } as ApiResponse<DistributionSyncResponse>)))
        );

        if (!response?.data) {
            throw new Error(response?.message || 'Invalid response from server for distribution sync');
        }

        const syncedDistribution = response.data;
        await this.repository.clearRefusal(distribution.id);
        const serverId = syncedDistribution.id.toString();

        await this.repository.saveIdMapping(distribution.id, serverId, 'distribution');
        await this.repository.markAsSynced(distribution.id, serverId);
        this.store.dispatch(DistributionActions.distributionSyncSuccess({
            localId: distribution.id,
            serverId
        }));

        return syncedDistribution;
    }

    private async prepareDistributionSyncRequest(distribution: Distribution): Promise<DistributionSyncRequest> {
        const items = await this.repository.getItemsForDistribution(distribution.id);
        return this.prepareDistributionSyncRequestFromItems(distribution, items);
    }

    private async prepareDistributionSyncRequestFromItems(
        distribution: Distribution,
        items: DistributionItem[]
    ): Promise<DistributionSyncRequest> {
        const clientServerId = await this.repository.getServerId(distribution.clientId, 'client');

        if (!items || items.length === 0) {
            throw new Error(`No items found for distribution ${distribution.id} (ref: ${distribution.reference}). Cannot sync.`);
        }

        if (!clientServerId) {
            throw new Error(`No server ID found for client ${distribution.clientId} of distribution ${distribution.id}. Sync client first.`);
        }

        return {
            articles: {
                articleEntries: items.map(item => ({
                    articleId: Number.parseInt(item.articleId),
                    quantity: item.quantity,
                    substitutedFromArticleId: item.substitutedFromArticleId ?? null
                }))
            },
            clientId: Number.parseInt(clientServerId),
            creditId: Number.parseInt(distribution.creditId || '0'),
            advance: distribution.advance || 0,
            dailyStake: distribution.dailyPayment || 0,
            startDate: distribution.startDate || new Date().toISOString(),
            endDate: distribution.endDate || new Date().toISOString(),
            totalAmount: distribution.totalAmount || 0,
            totalAmountPaid: distribution.paidAmount || 0,
            totalAmountRemaining: distribution.remainingAmount || 0,
            mobile: true,
            reference: distribution.reference || distribution.id,
            confirmedAmount: distribution.confirmedAmount ?? null,
            operationConsentCode: distribution.operationConsentCode ?? null,
            syncConsentCode: this.syncConsentCode ?? null,
            ...(distribution.creditPurpose ? { creditPurpose: distribution.creditPurpose } : {})
        };
    }

    private isBadRequest(error: unknown): boolean {
        return !!error && typeof error === 'object' && (error as { status?: number }).status === 400;
    }

    private refusalMessage(error: unknown): string {
        const body = error && typeof error === 'object' ? (error as { error?: { message?: string }; message?: string }) : null;
        return body?.error?.message || body?.message || 'Vente refusée';
    }
}
