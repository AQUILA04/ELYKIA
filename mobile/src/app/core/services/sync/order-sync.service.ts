import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { OrderRepository } from '../../repositories/order.repository';
import { OrderRepositoryExtensions } from '../../repositories/order.repository.extensions';
import { AuthService } from '../auth.service';
import { SyncErrorService } from '../sync-error.service';
import { Order } from '../../../models/order.model';
import { OrderItem } from '../../../models/order-item.model';
import { OrderSyncRequest, OrderSyncResponse } from '../../../models/sync.model';
import { ApiResponse } from '../../../models/api-response.model';
import { BaseSyncService } from './base-sync.service';
import { DateFilter } from '../../models/date-filter.model';
import { Store } from '@ngrx/store';
import * as OrderActions from '../../../store/order/order.actions';

@Injectable({
    providedIn: 'root'
})
export class OrderSyncService extends BaseSyncService<Order, OrderRepository> {
    private failedClientIds: string[] = [];


    constructor(
        protected override http: HttpClient,
        protected override repository: OrderRepository,
        protected override authService: AuthService,
        protected override syncErrorService: SyncErrorService,
        private readonly orderRepositoryExtensions: OrderRepositoryExtensions,
        private readonly store: Store
    ) {
        super(http, repository, authService, syncErrorService, 'order');
    }

    private syncConsentCode: string | undefined;

    setFailedClientIds(ids: string[]) {
        this.failedClientIds = ids;
    }

    setSyncConsentCode(code: string) {
        this.syncConsentCode = code;
    }

    /**
     * Synchronize a batch of unsynced orders
     * Overridden to handle failedClientIds dependency
     */
    override async syncBatch(limit: number = 20, dateFilter?: DateFilter): Promise<{ success: number; errors: number; failedIds: string[] }> {
        const unsyncedOrders = await this.fetchUnsynced(limit, dateFilter);

        let success = 0;
        let errors = 0;
        const failedIds: string[] = [];

        for (const order of unsyncedOrders) {
            if (this.failedClientIds.includes(order.clientId)) {
                errors++;
                await this.syncErrorService.logSyncError(
                    'order',
                    order.id,
                    'SKIP',
                    new Error('Parent client failed sync'),
                    order,
                    `Commande ${order.reference || order.id}`,
                    order
                );
                continue;
            }

            try {
                await this.syncSingle(order);
                success++;
            } catch (error) {
                errors++;
                failedIds.push(order.id);
                await this.handleError(order.id, 'CREATE', error, order, `Commande ${order.reference || order.id}`);
            }
        }

        return { success, errors, failedIds };
    }

    async syncSingle(item: Order): Promise<any> {
        return this.syncSingleOrder(item);
    }

    /**
     * Crée une commande sur le serveur sans modifier SQLite (online-first).
     */
    async postCreateOrder(order: Order, items: OrderItem[]): Promise<OrderSyncResponse> {
        const syncRequest = await this.prepareOrderSyncRequestFromItems(order, items);
        const headers = this.getAuthHeaders();

        const response = await firstValueFrom(
            this.http.post<ApiResponse<OrderSyncResponse>>(`${this.baseUrl}/api/v1/orders`, syncRequest, { headers })
        );

        if (!response?.data) {
            throw new Error(response?.message || 'Invalid response from server for order sync');
        }

        return response.data;
    }

    protected override async fetchUnsynced(limit: number, dateFilter?: DateFilter): Promise<Order[]> {
        const commercialUsername = this.authService.currentUser?.username || '';
        if (!commercialUsername) return [];

        const page = await this.orderRepositoryExtensions.findByCommercialPaginated(
            commercialUsername,
            0,
            limit,
            { isSync: false }
        );
        return page.content;
    }

    private async syncSingleOrder(order: Order): Promise<OrderSyncResponse> {
        const syncRequest = await this.prepareOrderSyncRequest(order);
        const headers = this.getAuthHeaders();

        const response = await firstValueFrom(
            this.http.post<ApiResponse<OrderSyncResponse>>(`${this.baseUrl}/api/v1/orders`, syncRequest, { headers })
        );

        if (!response?.data) {
            throw new Error(response?.message || 'Invalid response from server for order sync');
        }

        const syncedOrder = response.data;
        const serverId = syncedOrder.id.toString();

        await this.repository.saveIdMapping(order.id, serverId, 'order');
        await this.repository.markAsSynced(order.id, serverId);
        this.store.dispatch(OrderActions.orderSyncSuccess({
            localId: order.id,
            serverId
        }));

        return syncedOrder;
    }

    private async prepareOrderSyncRequest(order: Order): Promise<OrderSyncRequest> {
        const items = await this.repository.getItemsForOrder(order.id);
        return this.prepareOrderSyncRequestFromItems(order, items);
    }

    private async prepareOrderSyncRequestFromItems(order: Order, items: OrderItem[]): Promise<OrderSyncRequest> {
        const clientServerId = await this.repository.getServerId(order.clientId, 'client');

        if (!clientServerId) {
            throw new Error(`Impossible de trouver l'ID serveur pour le client local ${order.clientId}`);
        }

        return {
            clientId: Number.parseInt(clientServerId, 10),
            items: items.map(item => ({
                articleId: Number.parseInt(item.articleId, 10),
                quantity: item.quantity,
                substitutedFromArticleId: item.substitutedFromArticleId ?? null
            })),
            operationConsentCode: order.operationConsentCode ?? null,
            confirmedAmount: order.confirmedAmount ?? null,
            syncConsentCode: this.syncConsentCode ?? null
        };
    }
}
