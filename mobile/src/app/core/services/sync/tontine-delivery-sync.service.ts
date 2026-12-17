import { Injectable } from '@angular/core';
import { LoggerService } from '../logger.service';
import { tontineLog, tontineLogError } from '../../utils/tontine-flow-log';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom, timeout } from 'rxjs';
import { TontineDeliveryRepository } from '../../repositories/tontine-delivery.repository';
import { TontineCollectionRepository } from '../../repositories/tontine-collection.repository';
import { TontineCollectionSyncService } from './tontine-collection-sync.service';
import { TontineCollection } from '../../../models/tontine.model';
import { AuthService } from '../auth.service';
import { SyncErrorService } from '../sync-error.service';
import { TontineDelivery, TontineDeliveryItem } from '../../../models/tontine.model';
import { TontineDeliverySyncRequest, TontineDeliverySyncResponse } from '../../../models/sync.model';
import { ApiResponse } from '../../../models/api-response.model';
import { BaseSyncService } from './base-sync.service';
import { DateFilter } from '../../models/date-filter.model';

@Injectable({
    providedIn: 'root'
})
export class TontineDeliverySyncService extends BaseSyncService<TontineDelivery, TontineDeliveryRepository> {
    private failedMemberIds: string[] = [];

    constructor(
        protected override http: HttpClient,
        protected override repository: TontineDeliveryRepository,
        protected override authService: AuthService,
        protected override syncErrorService: SyncErrorService,
        private readonly logger: LoggerService,
        private readonly collectionRepository: TontineCollectionRepository,
        private readonly collectionSync: TontineCollectionSyncService
    ) {
        super(http, repository, authService, syncErrorService, 'tontine-delivery');
    }

    private syncConsentCode: string | undefined;

    setFailedMemberIds(ids: string[]) {
        this.failedMemberIds = ids;
    }

    setSyncConsentCode(code: string) {
        this.syncConsentCode = code;
    }

    /** Commandes et mises à jour d'articles, sans la remise : le complément de solde part avant. */
    async syncOrders(limit: number = 50, dateFilter?: DateFilter): Promise<{ success: number; errors: number; failedIds: string[] }> {
        return this.syncBatch(limit, dateFilter, 'orders');
    }

    /** Remises en attente, une fois les compléments de solde transmis. */
    async syncHandovers(limit: number = 50, dateFilter?: DateFilter): Promise<{ success: number; errors: number; failedIds: string[] }> {
        return this.syncBatch(limit, dateFilter, 'handovers');
    }

    override async syncBatch(
        limit: number = 50,
        dateFilter?: DateFilter,
        phase: 'all' | 'orders' | 'handovers' = 'all'
    ): Promise<{ success: number; errors: number; failedIds: string[] }> {
        await this.repository.purgeSyncedOrphans();
        await this.repository.purgePhantomDeliveries();
        const unsyncedDeliveries = await this.fetchUnsynced(limit, dateFilter);
        tontineLog(this.logger, 'synchro commandes : début', { aEnvoyer: unsyncedDeliveries.length });

        let success = 0;
        let errors = 0;
        const failedIds: string[] = [];

        for (const delivery of unsyncedDeliveries) {
            if (this.failedMemberIds.includes(delivery.tontineMemberId)) {
                errors++;
                await this.syncErrorService.logSyncError(
                    'tontine-delivery',
                    delivery.id,
                    'SKIP',
                    new Error('Parent member failed sync'),
                    delivery,
                    `Livraison Tontine ${delivery.id}`,
                    delivery
                );
                continue;
            }

            try {
                const done = await this.syncSingleTontineDelivery(delivery, phase);
                if (done === 'skipped') {
                    continue;
                }
                success++;
            } catch (error) {
                errors++;
                failedIds.push(delivery.id);
                tontineLogError(this.logger, 'synchro commande : échec', error, {
                    deliveryId: delivery.id,
                    status: delivery.status,
                    needsDeliverSync: delivery.needsDeliverSync === true,
                    needsItemsSync: delivery.needsItemsSync === true
                });
                await this.handleError(delivery.id, 'CREATE', error, delivery, `Livraison Tontine ${delivery.id}`);
            }
        }

        tontineLog(this.logger, 'synchro commandes : fin', { success, errors });
        return { success, errors, failedIds };
    }

    async syncSingle(item: TontineDelivery): Promise<any> {
        return this.syncSingleTontineDelivery(item, 'all');
    }

    /**
     * Crée une commande (PENDING) ou une livraison directe (DELIVERED) sur le serveur.
     */
    async postCreateDelivery(
        delivery: TontineDelivery,
        items: TontineDeliveryItem[]
    ): Promise<TontineDeliverySyncResponse> {
        const syncRequest = await this.prepareTontineDeliverySyncRequest(delivery, items);
        const headers = this.getAuthHeaders();
        const isOrder = delivery.status === 'PENDING' || delivery.status === 'VALIDATED';
        const endpoint = isOrder
            ? `${this.baseUrl}/api/v1/tontines/deliveries`
            : `${this.baseUrl}/api/v1/tontines/deliveries/distribute`;

        const response = await firstValueFrom(
            this.http.post<ApiResponse<TontineDeliverySyncResponse>>(endpoint, syncRequest, { headers })
        );

        if (!response?.data) {
            throw new Error(response?.message || 'Invalid response from server for tontine delivery sync');
        }

        return this.normalizeSyncResponse(response.data);
    }

    /**
     * Marque une commande déjà créée sur le serveur comme livrée.
     */
    async postCancelOrder(serverDeliveryId: string): Promise<TontineDeliverySyncResponse> {
        const headers = this.getAuthHeaders();
        const response = await firstValueFrom(
            this.http.post<ApiResponse<TontineDeliverySyncResponse>>(
                `${this.baseUrl}/api/v1/tontines/deliveries/${serverDeliveryId}/cancel`,
                {},
                { headers }
            )
        );
        if (!response?.data) {
            throw new Error(response?.message || 'La commande n\'a pas pu être annulée');
        }
        return this.normalizeSyncResponse(response.data);
    }

    async postCancelDelivered(serverDeliveryId: string, reason: string): Promise<TontineDeliverySyncResponse> {
        const headers = this.getAuthHeaders();
        const response = await firstValueFrom(
            this.http.post<ApiResponse<TontineDeliverySyncResponse>>(
                `${this.baseUrl}/api/v1/tontines/deliveries/${serverDeliveryId}/cancel-delivered`,
                { reason },
                { headers }
            )
        );
        if (!response?.data) {
            throw new Error(response?.message || 'La livraison n\'a pas pu être annulée');
        }
        return this.normalizeSyncResponse(response.data);
    }

    async postMarkDelivered(serverDeliveryId: string): Promise<TontineDeliverySyncResponse> {
        const headers = this.getAuthHeaders();
        const response = await firstValueFrom(
            this.http.patch<ApiResponse<TontineDeliverySyncResponse>>(
                `${this.baseUrl}/api/v1/tontines/deliveries/${serverDeliveryId}/deliver`,
                {},
                { headers }
            )
        );

        if (!response?.data) {
            throw new Error(response?.message || 'Invalid response from server for tontine delivery mark-delivered');
        }

        return this.normalizeSyncResponse(response.data);
    }

    /**
     * Remplace les articles d'une commande déjà créée, tant qu'elle n'est pas livrée.
     */
    /**
     * Change seulement la date de livraison prévue. Les articles ne sont pas renvoyés,
     * donc le contrôle de prix de la modification de commande n'est pas rejoué.
     * La commande doit déjà être sur le serveur.
     */
    async patchPlannedDeliveryDate(delivery: TontineDelivery, plannedDeliveryDate: string): Promise<void> {
        const serverId = await this.resolveServerDeliveryId(delivery);
        if (!serverId) {
            throw new Error('Cette commande n\'est pas encore envoyée. Synchronisez-la avant de changer la date.');
        }
        const headers = this.getAuthHeaders();
        const response = await firstValueFrom(
            this.http.patch<ApiResponse<TontineDeliverySyncResponse>>(
                `${this.baseUrl}/api/v1/tontines/deliveries/${serverId}/planned-delivery-date`,
                { plannedDeliveryDate },
                { headers }
            )
        );
        if (!response?.data) {
            throw new Error(response?.message || 'La date de livraison n\'a pas pu être modifiée');
        }
    }

    async postReplaceItems(
        serverDeliveryId: string,
        items: TontineDeliveryItem[],
        options?: { plannedDeliveryDate: string | null }
    ): Promise<TontineDeliverySyncResponse> {
        const headers = this.getAuthHeaders();
        const response = await firstValueFrom(
            this.http.put<ApiResponse<TontineDeliverySyncResponse>>(
                `${this.baseUrl}/api/v1/tontines/deliveries/${serverDeliveryId}/items`,
                {
                    // Date envoyée seulement si elle a changé : un ancien envoi ne l'efface jamais.
                    ...(options ? { updatePlannedDate: true, plannedDeliveryDate: options.plannedDeliveryDate } : {}),
                    items: items.map(item => ({
                        articleId: Number.parseInt(item.articleId, 10),
                        quantity: item.quantity,
                        unitPrice: item.unitPrice,
                        salePackMode: item.salePackMode,
                        packCount: item.packCount,
                        unitsPerPack: item.unitsPerPack
                    }))
                },
                { headers }
            )
        );

        if (!response?.data) {
            throw new Error(response?.message || 'La commande n\'a pas pu être modifiée');
        }

        return this.normalizeSyncResponse(response.data);
    }

    /**
     * Phrase qui annonce les demandes de stock annulées ou allégées par la modification de la commande.
     * Vide quand aucune n'est touchée. Une information : hors ligne ou trop lent, on répond « rien à dire »
     * et la modification reste possible (le serveur applique la même règle à la synchronisation).
     */
    async getStockRequestImpactMessage(serverDeliveryId: string): Promise<string> {
        try {
            const response = await firstValueFrom(
                this.http.get<ApiResponse<{ message?: string }>>(
                    `${this.baseUrl}/api/v1/tontines/deliveries/${serverDeliveryId}/stock-request-impact`,
                    { headers: this.getAuthHeaders() }
                ).pipe(timeout(4000))
            );
            return response?.data?.message ?? '';
        } catch {
            return '';
        }
    }

    protected override async fetchUnsynced(limit: number, dateFilter?: DateFilter): Promise<TontineDelivery[]> {
        const commercialUsername = this.authService.currentUser?.username || '';
        if (!commercialUsername) return [];

        return this.repository.findUnsynced(commercialUsername, limit, 0, dateFilter);
    }

    override async getUnsyncedCount(): Promise<number> {
        const commercialUsername = this.authService.currentUser?.username || '';
        if (!commercialUsername) return 0;
        const all = await this.repository.findUnsynced(commercialUsername, 500, 0);
        return all.length;
    }

    private async syncSingleTontineDelivery(
        delivery: TontineDelivery,
        phase: 'all' | 'orders' | 'handovers'
    ): Promise<TontineDeliverySyncResponse | 'skipped'> {
        const serverIdAlready = await this.resolveServerDeliveryId(delivery);
        if (phase === 'handovers' && !delivery.needsDeliverSync) {
            return 'skipped';
        }
        if (phase === 'orders' && delivery.needsDeliverSync && serverIdAlready && !delivery.needsItemsSync) {
            return 'skipped';
        }
        tontineLog(this.logger, 'synchro commande', {
            deliveryId: delivery.id,
            status: delivery.status,
            isLocal: delivery.isLocal === true,
            needsDeliverSync: delivery.needsDeliverSync === true,
            needsItemsSync: delivery.needsItemsSync === true
        });
        if (delivery.needsItemsSync) {
            // Articles ou date prévue modifiés hors ligne : ils partent avant une éventuelle remise.
            const serverId = await this.resolveServerDeliveryId(delivery);
            if (!serverId) {
                throw new Error(`Impossible de trouver l'ID serveur pour la commande tontine ${delivery.id}`);
            }
            const items = await this.repository.getItems(delivery.id);
            const replaced = await this.postReplaceItems(
                serverId,
                items,
                delivery.plannedDeliveryDate ? { plannedDeliveryDate: delivery.plannedDeliveryDate } : undefined
            );
            await this.repository.markItemsSynced(delivery.id);
            if (!delivery.needsDeliverSync || phase === 'orders') {
                return replaced;
            }
        }
        if (delivery.needsDeliverSync && phase !== 'orders') {
            const serverId = await this.resolveServerDeliveryId(delivery);
            if (!serverId) {
                throw new Error(`Impossible de trouver l'ID serveur pour la livraison tontine ${delivery.id}`);
            }
            const synced = await this.postMarkDelivered(serverId);
            await this.repository.markDeliverSynced(delivery.id);
            return synced;
        }

        await this.sendMemberCollectionsFirst(delivery);
        const items = delivery.items || await this.repository.getItems(delivery.id);
        const deferHandover = phase === 'orders' && delivery.status === 'DELIVERED';
        const toCreate = deferHandover
            ? {
                ...delivery,
                status: 'PENDING' as const,
                plannedDeliveryDate: delivery.plannedDeliveryDate || new Date().toISOString().substring(0, 10)
            }
            : delivery;
        const syncedDelivery = await this.postCreateDelivery(toCreate, items);
        if (syncedDelivery.mergedIntoExisting) {
            await this.applyMergedOrder(delivery, syncedDelivery);
            return syncedDelivery;
        }
        const serverId = syncedDelivery.id.toString();
        await this.repository.saveIdMapping(delivery.id, serverId, 'tontine-delivery');
        await this.repository.markAsSynced(delivery.id, serverId);
        // Validation automatique côté serveur : la commande saisie hors ligne arrive « Validée ».
        if (delivery.status === 'PENDING'
            && String(syncedDelivery.deliveryStatus || syncedDelivery.status || '').toUpperCase() === 'VALIDATED') {
            await this.repository.setStatus(serverId, 'VALIDATED');
        }
        if (deferHandover) {
            await this.repository.updateDeliveryStatusFields(serverId, {
                status: 'DELIVERED',
                needsDeliverSync: true,
                isSync: true,
                isLocal: false
            });
        }
        return syncedDelivery;
    }

    private async resolveServerDeliveryId(delivery: TontineDelivery): Promise<string | null> {
        if (/^\d+$/.test(delivery.id)) {
            return delivery.id;
        }
        return this.repository.getServerId(delivery.id, 'tontine-delivery');
    }

    /**
     * Le serveur a ajouté cette commande à celle déjà saisie sur un autre téléphone (même compte).
     * La ligne locale est remplacée par la commande serveur complète : même ID, total et articles du serveur.
     */
    async applyMergedOrder(local: TontineDelivery, response: TontineDeliverySyncResponse): Promise<TontineDelivery> {
        const serverId = String(response.id);
        const status = String(response.deliveryStatus || response.status || '').toUpperCase() === 'VALIDATED'
            ? 'VALIDATED'
            : 'PENDING';
        const items: TontineDeliveryItem[] = (response.items || []).map((item, index) => ({
            id: `tdi-${serverId}-${item.articleId}-${index}`,
            tontineDeliveryId: serverId,
            articleId: String(item.articleId),
            quantity: item.quantity,
            unitPrice: item.unitPrice,
            totalPrice: item.totalPrice,
            articleName: item.articleName
        }));
        const merged: TontineDelivery = {
            ...local,
            id: serverId,
            reference: response.reference || local.reference,
            authenticityCode: response.authenticityCode || local.authenticityCode,
            requestDate: response.requestDate || local.requestDate,
            totalAmount: response.totalAmount,
            status,
            isLocal: false,
            isSync: true,
            needsDeliverSync: false,
            syncDate: new Date().toISOString(),
            items
        };
        await this.repository.saveIdMapping(local.id, serverId, 'tontine-delivery');
        await this.repository.saveAll([{ ...merged, items: [] }]);
        await this.repository.replaceItems(serverId, items, merged.totalAmount);
        if (local.id !== serverId) {
            await this.repository.deleteLocalTwin(local.id);
        }
        return { ...merged, mergedIntoExisting: true };
    }

    private normalizeSyncResponse(data: any): TontineDeliverySyncResponse {
        return {
            id: data.id,
            tontineMemberId: data.tontineMemberId,
            reference: data.reference,
            authenticityCode: data.authenticityCode,
            totalAmount: data.totalAmount,
            status: data.status || data.deliveryStatus,
            requestDate: data.requestDate,
            deliveryDate: data.deliveryDate,
            deliveryStatus: data.deliveryStatus || data.status,
            mergedIntoExisting: data.mergedIntoExisting === true,
            items: Array.isArray(data.items) ? data.items : undefined,
            societyShareAdjustment: data.societyShareAdjustment ?? null
        };
    }

    /**
     * Cotisations et compléments encore locaux de ce membre, complément lié à la commande d'abord.
     * Tant qu'une collecte n'est pas confirmée, la commande ne part pas : le plafond serveur
     * ne la verrait pas, et l'erreur ne serait pas celle d'une collecte en attente.
     */
    private async sendMemberCollectionsFirst(delivery: TontineDelivery): Promise<void> {
        if (!delivery.tontineMemberId) {
            return;
        }
        const rows = await this.collectionRepository.getByMemberId(delivery.tontineMemberId);
        const pending = rows.filter(collection => isUnsyncedLocal(collection));
        pending.sort((left, right) => {
            const leftLinked = isLinkedTopUp(left, delivery) ? 0 : 1;
            const rightLinked = isLinkedTopUp(right, delivery) ? 0 : 1;
            return leftLinked - rightLinked;
        });
        for (const collection of pending) {
            try {
                await this.collectionSync.syncSingle(collection);
            } catch (error) {
                const amount = Math.round(collection.amount || 0).toLocaleString('fr-FR');
                const kind = isLinkedTopUp(collection, delivery)
                    ? 'Le complément de solde'
                    : 'Une collecte';
                console.error('Collecte non envoyée, commande laissée en attente', error);
                throw new Error(
                    `${kind} (${amount} FCFA) de ce membre n'a pas pu être envoyé. `
                    + 'La commande reste en attente : relancez la synchronisation. Elle partira après la collecte.'
                );
            }
        }
    }

    /** Compléments de cette commande, synchronisés ou pas : le serveur les ajoute au plafond s'ils n'y sont pas. */
    private async declaredTopUp(delivery: TontineDelivery): Promise<number> {
        if (!delivery.reference || !delivery.tontineMemberId) {
            return 0;
        }
        const rows = await this.collectionRepository.getByMemberId(delivery.tontineMemberId);
        return rows
            .filter(collection => collection.isDeliveryCollection
                && collection.linkedDeliveryReference === delivery.reference)
            .reduce((sum, collection) => sum + (collection.amount || 0), 0);
    }

    private async prepareTontineDeliverySyncRequest(
        delivery: TontineDelivery,
        items?: TontineDeliveryItem[]
    ): Promise<TontineDeliverySyncRequest> {
        const deliveryItems = items ?? await this.repository.getItems(delivery.id);
        let serverMemberId = await this.repository.getServerId(delivery.tontineMemberId, 'tontine-member');
        if (!serverMemberId && /^\d+$/.test(delivery.tontineMemberId)) {
            serverMemberId = delivery.tontineMemberId;
        }

        if (!serverMemberId) {
            throw new Error(`Impossible de trouver l'ID serveur pour le membre de tontine local ${delivery.tontineMemberId}`);
        }

        return {
            tontineMemberId: Number.parseInt(serverMemberId, 10),
            reference: delivery.reference ?? null,
            authenticityCode: delivery.authenticityCode ?? null,
            requestDate: delivery.requestDate,
            plannedDeliveryDate: delivery.plannedDeliveryDate ?? null,
            items: deliveryItems.map(item => ({
                articleId: Number.parseInt(item.articleId, 10),
                quantity: item.quantity,
                unitPrice: item.unitPrice,
                salePackMode: item.salePackMode,
                packCount: item.packCount,
                unitsPerPack: item.unitsPerPack
            })),
            operationConsentCode: delivery.operationConsentCode ?? null,
            syncConsentCode: this.syncConsentCode ?? null,
            declaredDeliveryTopUp: await this.declaredTopUp(delivery),
            societyShareAdjustment: delivery.declaredSocietyShare != null && delivery.societyShareReference
                ? {
                    reference: delivery.societyShareReference,
                    declaredSocietyShare: delivery.declaredSocietyShare,
                    comment: delivery.societyShareComment ?? null,
                    source: 'DELIVERY_CREATION'
                }
                : null
        };
    }
}

function isOn(value: unknown): boolean {
    return value === true || value === 1 || value === '1';
}

function isUnsyncedLocal(collection: TontineCollection): boolean {
    return isOn(collection.isLocal) && !isOn(collection.isSync);
}

function isLinkedTopUp(collection: TontineCollection, delivery: TontineDelivery): boolean {
    return !!collection.isDeliveryCollection
        && !!delivery.reference
        && collection.linkedDeliveryReference === delivery.reference;
}
