import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, from, of, forkJoin, firstValueFrom } from 'rxjs';
import { catchError, map, switchMap, tap, take } from 'rxjs/operators';
import { DatabaseService } from './database.service';
import { environment } from 'src/environments/environment';
import { LoggerService } from './logger.service';
import { Store } from '@ngrx/store';
import { selectAuthUser, selectToken } from '../../store/auth/auth.selectors';
import { TontineMemberView } from 'src/app/models/tontine.model';
import { TontineCollectionRepository } from '../repositories/tontine-collection.repository';
import { TontineMemberRepositoryExtensions } from '../repositories/tontine-member.repository.extensions';
import { TontineCollectionRepositoryExtensions } from '../repositories/tontine-collection.repository.extensions';
import { TontineDeliveryRepositoryExtensions } from '../repositories/tontine-delivery.repository.extensions';
import { TontineDeliveryRepository } from '../repositories/tontine-delivery.repository';
import { TontineStockRepositoryExtensions } from '../repositories/tontine-stock.repository.extensions';
import { CommercialStockRepository } from '../repositories/commercial-stock.repository';
import { TontineMemberRepository } from '../repositories/tontine-member.repository';
import { TontineMemberAmountHistoryRepository } from '../repositories/tontine-member-amount-history.repository';
import { mapApiCollectionToLocal, mapApiMemberToLocal, shouldSkipPulledCollection } from './tontine-allocation.mapper';
import { hasPersistableTontineDeliveryId, resolvePulledTontineDeliveryStatus } from '../utils/tontine-delivery-status.util';
import { SyncOrchestratorService } from './sync/sync-orchestrator.service';
import { DataCleanerService } from './sync/data-cleaner.service';
import { ConnectivityService } from './connectivity.service';
import { HybridSyncPreferenceService } from './hybrid-sync-preference.service';
import { SyncOptions } from '../models/tontine-sync.models';

/**
 * Service de gestion des données Tontine
 *
 * MIGRATION NOTICE:
 * Ce service a été migré pour utiliser le nouveau système de synchronisation robuste (SyncOrchestratorService).
 *
 * Changements principaux:
 * - initializeTontine() utilise maintenant SyncOrchestratorService pour une synchronisation fiable
 * - Les anciennes méthodes (fetchAndSaveMembers, fetchAndSaveCollections, fetchAndSaveStocks) sont dépréciées
 * - Le nouveau système élimine les race conditions et garantit l'intégrité des données
 *
 * Avantages du nouveau système:
 * - Synchronisation séquentielle (pas de race conditions)
 * - Nettoyage préalable des données
 * - Validation d'intégrité post-synchronisation
 * - Gestion d'erreur robuste avec rollback
 * - Journalisation complète des opérations
 */

/** Session de tontine choisie sur ce téléphone, quand ce n'est pas l'annuelle en cours. */
const SELECTED_SESSION_KEY = 'elykia.tontine.selectedSession';

@Injectable({
    providedIn: 'root'
})
export class TontineService {
    private readonly apiUrl = environment.apiUrl + '/api/v1';
    private commercialUsername: string | undefined;

    constructor(
        private readonly http: HttpClient,
        private readonly dbService: DatabaseService,
        private readonly log: LoggerService,
        private readonly store: Store,
        private readonly collectionRepo: TontineCollectionRepository,
        private readonly tontineMemberRepositoryExtensions: TontineMemberRepositoryExtensions,
        private readonly tontineCollectionRepositoryExtensions: TontineCollectionRepositoryExtensions,
        private readonly tontineDeliveryRepositoryExtensions: TontineDeliveryRepositoryExtensions,
        private readonly deliveryRepo: TontineDeliveryRepository,
        private readonly tontineStockRepositoryExtensions: TontineStockRepositoryExtensions,
        private readonly memberRepo: TontineMemberRepository,
        private readonly historyRepo: TontineMemberAmountHistoryRepository,
        private readonly syncOrchestrator: SyncOrchestratorService,
        private readonly dataCleaner: DataCleanerService,
        private readonly connectivityService: ConnectivityService,
        private readonly hybridSyncPreference: HybridSyncPreferenceService,
        private readonly commercialStockRepository: CommercialStockRepository
    ) {
        this.store.select(selectAuthUser).subscribe(user => {
            this.commercialUsername = user?.username;
        });
    }

    private getHeaders(): Observable<HttpHeaders> {
        return this.store.select(selectToken).pipe(
            take(1),
            map(token => {
                let headers = new HttpHeaders();
                if (token) {
                    headers = headers.set('Authorization', `Bearer ${token}`);
                }
                return headers;
            })
        );
    }

    /**
     * Initialize Tontine Data (Session, Members, Stocks, etc.)
     * Uses the new SyncOrchestrator for reliable data synchronization.
     *
     * Safe hybrid init:
     * - Offline → local session only (no wipe)
     * - Unsynced local tontine data → incremental sync (forceCleanup=false)
     * - Clean local state + online → full sync with cleanup
     */
    initializeTontine(commercialUsername?: string): Observable<boolean> {
        if (commercialUsername) {
            this.commercialUsername = commercialUsername;
        }

        if (!this.commercialUsername) {
            console.error('TontineService: No commercial username provided');
            return of(false);
        }

        console.log(`TontineService: Initializing tontine data for ${this.commercialUsername}...`);

        return from(this.resolveInitStrategy(this.commercialUsername)).pipe(
            switchMap((strategy) => {
                if (strategy.offlineLocalOnly) {
                    console.log('TontineService: Backend unreachable — using local tontine data only');
                    return from(this.dbService.getTontineSession()).pipe(
                        map((session) => {
                            const ok = !!session;
                            console.log(ok
                                ? 'TontineService: Local session available offline'
                                : 'TontineService: No local session offline');
                            return ok;
                        })
                    );
                }

                return this.fetchAndSaveSession().pipe(
                    switchMap(session => {
                        if (!session) {
                            console.log('TontineService: No active session found.');
                            return of(true);
                        }

                        console.log(
                            `TontineService: Session found, starting sync orchestrator ` +
                            `(forceCleanup=${strategy.forceCleanup})...`,
                            session.id
                        );

                        const syncOptions: SyncOptions = {
                            forceCleanup: strategy.forceCleanup,
                            sessionId: session.id,
                            commercialUsername: this.commercialUsername!,
                            batchSize: 500
                        };

                        return this.syncOrchestrator.startSync(syncOptions).pipe(
                            switchMap(result => {
                                if (result.success) {
                                    console.log('TontineService: Tontine initialization completed successfully.');
                                    console.log(`TontineService: Synced ${result.totalMembers} members, ${result.totalCollections} collections, ${result.totalStocks} stocks`);

                                    return this.fetchAndSaveAmountHistory(session.id).pipe(
                                        map(() => true),
                                        catchError(err => {
                                            console.error('TontineService: Error fetching amount history:', err);
                                            return of(true);
                                        })
                                    );
                                } else {
                                    console.error('TontineService: Sync failed with errors:', result.errors);
                                    this.log.log('TontineService: Sync failed: ' + JSON.stringify(result.errors));
                                    return of(false);
                                }
                            })
                        );
                    }),
                    catchError(error => {
                        console.error('TontineService: Error initializing tontine, falling back to local:', error);
                        this.log.log('TontineService: Error initializing tontine: ' + JSON.stringify(error));
                        return from(this.dbService.getTontineSession()).pipe(
                            map((session) => !!session)
                        );
                    })
                );
            })
        );
    }

    private async resolveInitStrategy(commercialUsername: string): Promise<{
        forceCleanup: boolean;
        offlineLocalOnly: boolean;
    }> {
        const reachable = await this.connectivityService.checkBackendReachable(true);
        if (!reachable) {
            return { forceCleanup: false, offlineLocalOnly: true };
        }

        const unsyncedCount = await this.dataCleaner.countUnsyncedTontineData(commercialUsername);
        if (unsyncedCount > 0) {
            void this.log.log(
                `TontineService: ${unsyncedCount} unsynced tontine record(s) — incremental init (no forceCleanup)`
            );
            return { forceCleanup: false, offlineLocalOnly: false };
        }

        return { forceCleanup: true, offlineLocalOnly: false };
    }

    /**
     * Mode hybride : quand le mode hybride est actif et que le backend répond, relit la session
     * sur le serveur et la réécrit en local. Hors ligne ou mode hybride désactivé, la session
     * locale reste la référence. N'échoue pas : en cas d'erreur, la session locale est conservée.
     *
     * @returns true si la session locale vient d'être rafraîchie depuis le serveur.
     */
    async refreshSessionFromServerIfOnline(): Promise<boolean> {
        try {
            const hybridEnabled = await this.hybridSyncPreference.isHybridSyncEnabled();
            if (!hybridEnabled) {
                return false;
            }
            const reachable = await this.connectivityService.checkBackendReachable();
            if (!reachable) {
                return false;
            }
            const session = await firstValueFrom(this.fetchAndSaveSession());
            return !!session;
        } catch (error) {
            void this.log.log('TontineService: session non rafraîchie depuis le serveur, session locale conservée: ' + String(error));
            return false;
        }
    }

    /**
     * Ouverture de la fiche membre : relit le membre et son historique complet sur le serveur quand il répond.
     * L'historique local peut être partiel (synchro globale incomplète) : le solde affiché doit venir du serveur.
     * Rien n'est relu si des cotisations locales attendent leur synchronisation (le serveur ne les connaît pas encore).
     * @returns true si le membre local vient d'être rafraîchi.
     */
    async refreshMemberFromServerIfOnline(memberId: string): Promise<boolean> {
        try {
            if (!memberId || !/^\d+$/.test(memberId)) {
                return false;
            }
            const hybridEnabled = await this.hybridSyncPreference.isHybridSyncEnabled();
            if (!hybridEnabled) {
                return false;
            }
            const pending = (await this.collectionRepo.getByMemberId(memberId)).some(c => !c.isSync);
            if (pending) {
                return false;
            }
            const reachable = await this.connectivityService.checkBackendReachable();
            if (!reachable) {
                return false;
            }
            await firstValueFrom(this.refreshMemberAfterCollection(memberId));
            return true;
        } catch (error) {
            void this.log.log('TontineService: membre non rafraîchi depuis le serveur: ' + String(error));
            return false;
        }
    }

    /**
     * Fetch active session from API and save to DB
     */
    fetchAndSaveSession(): Observable<any> {
        console.log('TontineService: Fetching operational sessions...');
        return this.getHeaders().pipe(
            switchMap(headers => this.http.get<any>(`${this.apiUrl}/tontines/sessions/operational`, { headers }).pipe(
                map(response => response?.data || []),
                catchError(() => this.http.get<any>(`${this.apiUrl}/tontines/sessions/current`, { headers }).pipe(
                    map(response => response?.data ? [response.data] : [])
                ))
            )),
            switchMap(sessions => {
                // Les éditions passées ne sont pas chargées sur le téléphone.
                const year = new Date().getFullYear();
                const list = (Array.isArray(sessions) ? sessions : []).filter(session => session.year >= year);
                if (list.length === 0) {
                    return of(null);
                }
                return from(Promise.all(list.map(session => this.dbService.saveTontineSession(session)))).pipe(
                    map(() => this.pickAnnualSession(list)),
                    catchError(err => {
                      this.log.log('TontineService: Error saving session to DB: ' + JSON.stringify(err));
                        console.error('TontineService: Error saving session to DB:', err);
                        throw err;
                    })
                );
            }),
            catchError(error => {
              this.log.recordException('TontineService.fetchAndSaveSession' + JSON.stringify(error));
                console.error('TontineService: Error fetching tontine session:', error);
                return of(null);
            })
        );
    }

    /**
     * Fetch members for a session and save to DB with pagination support
     * @deprecated This method is deprecated. Use SyncOrchestratorService.startSync() instead for reliable synchronization.
     * Kept for backward compatibility and testing purposes.
     */
    fetchAndSaveMembers(sessionId: string, page: number = 0, size: number = 500): Observable<any> {
        console.log(`TontineService: Fetching members for session ${sessionId}, page ${page}...`);

        return forkJoin({
            headers: this.getHeaders(),
            unsyncedTotals: from(this.dbService.getUnsyncedCollectionsTotals())
        }).pipe(
            switchMap(({ headers, unsyncedTotals }) => {
                // Convert unsyncedTotals to Map for easy lookup
                const unsyncedMap = new Map<string, number>();
                unsyncedTotals.forEach((t: any) => unsyncedMap.set(String(t.tontineMemberId), t.total));

                return this.http.get<any>(`${this.apiUrl}/tontines/members?page=${page}&size=${size}`, { headers }).pipe(
                    switchMap(response => {
                        const pageData = response.data;
                        const members = pageData.content || [];
                        const currentPage = pageData.page.number || 0;
                        const totalPages = pageData.page.totalPages || 1;
                        const totalElements = pageData.page.totalElements || 0;

                        console.log(`TontineService: Page ${currentPage + 1}/${totalPages} - ${members.length} members found (Total: ${totalElements})`);

                        if (members.length === 0) {
                            console.log('TontineService: No members on this page.');
                            return of(null);
                        }

                        // Map API response to DB structure
                        const mappedMembers = members.map((m: any) => {
                            const memberIdStr = String(m.id);
                            const localUnsynced = unsyncedMap.get(memberIdStr) || 0;
                            return mapApiMemberToLocal(m, sessionId, this.commercialUsername, localUnsynced);
                        });

                        const deliveries: any[] = [];
                        members.forEach((m: any) => {
                            if (hasPersistableTontineDeliveryId(m.delivery?.id)) {
                                deliveries.push({
                                    id: m.delivery.id,
                                    reference: m.delivery.reference ?? null,
                                    authenticityCode: m.delivery.authenticityCode ?? null,
                                    plannedDeliveryDate: m.delivery.plannedDeliveryDate ?? null,
                                    tontineMemberId: m.id,
                                    commercialUsername: this.commercialUsername,
                                    requestDate: m.delivery.requestDate,
                                    deliveryDate: m.delivery.deliveryDate,
                                    totalAmount: m.delivery.totalAmount,
                                    status: resolvePulledTontineDeliveryStatus(m.delivery, m.deliveryStatus),
                                    isLocal: false,
                                    isSync: true,
                                    items: m.delivery.items ? m.delivery.items.map((i: any) => {
                                        // API returns 'articles' (plural) or 'article', and also 'articleId' directly
                                        const articleId = i.articleId || i.articles?.id || i.article?.id;

                                        return {
                                            id: i.id,
                                            tontineDeliveryId: m.delivery.id,
                                            articleId: articleId,
                                            quantity: i.quantity,
                                            unitPrice: i.unitPrice,
                                            totalPrice: i.totalPrice
                                        };
                                    }) : []
                                });
                            }
                        });

                        console.log(`TontineService: Saving ${mappedMembers.length} members and ${deliveries.length} deliveries from page ${currentPage + 1}...`);

                        // Save current batch immediately
                        return from(this.dbService.saveTontineMembers(mappedMembers)).pipe(
                            switchMap(() => {
                                if (deliveries.length > 0) {
                                    return from(this.dbService.saveTontineDeliveries(deliveries));
                                }
                                return of(void 0);
                            }),
                            tap(() => console.log(`TontineService: Page ${currentPage + 1}/${totalPages} saved successfully.`)),

                            switchMap(() => {
                                // Check if there are more pages to fetch
                                if (currentPage < totalPages - 1) {
                                    console.log(`TontineService: Fetching next page (${currentPage + 2}/${totalPages})...`);
                                    // Recursively fetch next page
                                    return this.fetchAndSaveMembers(sessionId, currentPage + 1, size);
                                } else {
                                    console.log(`TontineService: All ${totalPages} pages fetched and saved successfully.`);

                                    // DO NOT Recalculate totals here.
                                    // 1. It wipes out the server-provided total (which is authoritative).
                                    // 2. Collections are not yet fetched at this point!
                                    console.log('TontineService: Members sync completed. Preserving server totals.');
                                    return of(null);
                                }
                            }),
                            catchError(err => {
                                console.error(`TontineService: Error saving page ${currentPage + 1}:`, err);
                                this.log.log(`TontineService: Error saving page ${currentPage + 1}: ${JSON.stringify(err)}`);
                                throw err;
                            })
                        );
                    })
                );
            }),
            catchError(error => {
                console.error(`TontineService: Error fetching members page ${page}:`, error);
                this.log.log(`TontineService: Error fetching members page ${page}: ${JSON.stringify(error)}`);
                return of(null);
            })
        );
    }

    /**
     * Fetch amount history for members of the current session and commercial
     */
    fetchAndSaveAmountHistory(sessionId: string): Observable<any> {
        console.log(`TontineService: Fetching amount history for session ${sessionId}...`);

        return this.getHeaders().pipe(
            switchMap(headers => this.http.get<any>(`${this.apiUrl}/tontines/members/history?commercial=${this.commercialUsername}`, { headers })),
            switchMap(response => {
                const history = response.data || [];
                if (history.length === 0) return of(null);

                const mappedHistory = history.map((h: any) => ({
                    id: h.id,
                    tontineMemberId: h.tontineMember?.id,
                    amount: h.amount,
                    startDate: h.startDate,
                    endDate: h.endDate,
                    creationDate: h.creationDate,
                    syncHash: h.syncHash
                }));

                return from(this.historyRepo.saveAll(mappedHistory));
            }),
            catchError(error => {
                console.warn('TontineService: Could not fetch history.', error);
                this.log.recordException('TontineService.fetchAndSaveAmountHistory' + JSON.stringify(error));
                return of(null);
            })
        );
    }

    /**
     * Fetch collections for a specific member and save to DB with pagination support
     */
    fetchAndSaveMemberCollections(memberId: string, page: number = 0, size: number = 500): Observable<any> {
        console.log(`TontineService: Fetching collections for member ${memberId}, page ${page}...`);

        return this.getHeaders().pipe(
            switchMap(headers => this.http.get<any>(`${this.apiUrl}/tontines/members/${memberId}/collections?page=${page}&size=${size}`, { headers })),
            switchMap(response => {
                const pageData = response.data;
                const collections = pageData.content || [];
                const currentPage = pageData.page.number || 0;
                const totalPages = pageData.page.totalPages || 1;

                console.log(`TontineService: Member ${memberId} - Page ${currentPage + 1}/${totalPages} - ${collections.length} collections found`);

                if (collections.length === 0) {
                    console.log(`TontineService: No collections for member ${memberId}.`);
                    return of(null);
                }

                return from(this.collectionRepo.getUnsyncedLocalIds()).pipe(
                    switchMap(unsyncedIds => {
                const mappedCollections = collections
                    .filter((c: any) => !shouldSkipPulledCollection(c, unsyncedIds))
                    .map((c: any) => mapApiCollectionToLocal(c, this.commercialUsername, memberId));

                if (mappedCollections.length === 0) {
                    if (currentPage < totalPages - 1) {
                        return this.fetchAndSaveMemberCollections(memberId, currentPage + 1, size);
                    }
                    return of(null);
                }

                console.log(`TontineService: Saving ${mappedCollections.length} collections for member ${memberId}...`);

                return from(this.collectionRepo.saveAll(mappedCollections, false)).pipe(
                    tap(() => console.log(`TontineService: Collections page ${currentPage + 1}/${totalPages} saved for member ${memberId}.`)),
                    switchMap(() => {
                        if (currentPage < totalPages - 1) {
                            console.log(`TontineService: Fetching next collections page (${currentPage + 2}/${totalPages}) for member ${memberId}...`);
                            return this.fetchAndSaveMemberCollections(memberId, currentPage + 1, size);
                        } else {
                            console.log(`TontineService: All collections fetched for member ${memberId}.`);
                            return of(null);
                        }
                    }),
                    catchError(err => {
                        console.error(`TontineService: Error saving collections for member ${memberId}:`, err);
                        this.log.log(`TontineService: Error saving collections for member ${memberId}: ${JSON.stringify(err)}`);
                        return of(null);
                    })
                );
                    })
                );
            }),
            catchError(error => {
                console.error(`TontineService: Error fetching collections for member ${memberId}:`, error);
                this.log.log(`TontineService: Error fetching collections for member ${memberId}: ${JSON.stringify(error)}`);
                return of(null);
            })
        );
    }

    /**
     * Rehydrate member, collections and amount history from the server after a successful collection write.
     */
    refreshMemberAfterCollection(memberId: string): Observable<any> {
        if (!memberId || !/^\d+$/.test(memberId)) {
            return of(null);
        }

        return this.getHeaders().pipe(
            switchMap(headers => this.http.get<any>(`${this.apiUrl}/tontines/members/${memberId}`, { headers })),
            switchMap(response => {
                const member = response.data;
                if (!member) {
                    return of(null);
                }
                const sessionId = String(member.tontineSession?.id || member.tontineSessionId || '');
                const mapped = mapApiMemberToLocal(member, sessionId, this.commercialUsername, 0);
                return from(this.memberRepo.saveAll([mapped])).pipe(
                    switchMap(() => this.saveMemberDeliveryFromApi(member)),
                    switchMap(() => this.fetchAndSaveMemberCollections(memberId)),
                    switchMap(() => this.fetchAndSaveMemberAmountHistory(memberId))
                );
            }),
            catchError(error => {
                console.warn('TontineService: Could not refresh member after collection.', error);
                return of(null);
            })
        );
    }

    /**
     * Recopie la commande ouverte du serveur. S'il n'en reste plus, la copie locale encore ouverte
     * passe à annulée pour qu'une nouvelle commande puisse être saisie.
     */
    private saveMemberDeliveryFromApi(member: any): Observable<void> {
        const memberId = member?.id;
        if (!memberId) {
            return of(void 0);
        }
        const delivery = member.delivery;
        if (hasPersistableTontineDeliveryId(delivery?.id)
                && !String(delivery?.orderStatus || delivery?.status || '').toUpperCase().includes('CANCEL')) {
            const mapped = {
                id: delivery.id,
                reference: delivery.reference ?? null,
                authenticityCode: delivery.authenticityCode ?? null,
                plannedDeliveryDate: delivery.plannedDeliveryDate ?? null,
                tontineMemberId: memberId,
                commercialUsername: this.commercialUsername,
                requestDate: delivery.requestDate,
                deliveryDate: delivery.deliveryDate,
                totalAmount: delivery.totalAmount,
                status: resolvePulledTontineDeliveryStatus(delivery, member.deliveryStatus),
                isLocal: false,
                isSync: true,
                items: Array.isArray(delivery.items) ? delivery.items.map((i: any) => ({
                    id: i.id,
                    tontineDeliveryId: delivery.id,
                    articleId: i.articleId || i.articles?.id || i.article?.id,
                    quantity: i.quantity,
                    unitPrice: i.unitPrice,
                    totalPrice: i.totalPrice
                })) : []
            };
            return from(this.dbService.saveTontineDeliveries([mapped]));
        }
        return from(this.markLocalOpenDeliveriesCancelled(String(memberId)));
    }

    private async markLocalOpenDeliveriesCancelled(memberId: string): Promise<void> {
        const username = this.commercialUsername;
        if (!username) {
            return;
        }
        const deliveries = await this.deliveryRepo.getByMemberAndCommercial(memberId, username);
        for (const delivery of deliveries) {
            const status = String(delivery.status || '').toUpperCase();
            if (status !== 'CANCELLED' && status !== 'CANCELED') {
                await this.deliveryRepo.setStatus(String(delivery.id), 'CANCELLED');
            }
        }
    }

    fetchAndSaveMemberAmountHistory(memberId: string): Observable<any> {
        return this.getHeaders().pipe(
            switchMap(headers => this.http.get<any>(`${this.apiUrl}/tontines/members/${memberId}/amount-history`, { headers })),
            switchMap(response => {
                const history = Array.isArray(response.data) ? response.data : (response.data?.content || []);
                if (!history.length) {
                    return of(null);
                }
                const mappedHistory = history.map((h: any) => ({
                    id: h.id,
                    tontineMemberId: memberId,
                    amount: h.amount,
                    startDate: h.startDate,
                    endDate: h.endDate,
                    creationDate: h.creationDate,
                    isSync: true
                }));
                return from(this.historyRepo.saveAll(mappedHistory));
            }),
            catchError(error => {
                console.warn('TontineService: Could not fetch member amount history.', error);
                return of(null);
            })
        );
    }

    /**
     * Fetch all collections and save to DB with pagination support
     * @deprecated This method is deprecated. Use SyncOrchestratorService.startSync() instead for reliable synchronization.
     * Kept for backward compatibility and testing purposes.
     */
    fetchAndSaveCollections(page: number = 0, size: number = 500): Observable<any> {
        console.log(`TontineService: Fetching all collections, page ${page}...`);

        return this.getHeaders().pipe(
            switchMap(headers => this.http.get<any>(`${this.apiUrl}/tontines/collections?page=${page}&size=${size}`, { headers })),
            switchMap(response => {
                const pageData = response.data;
                const collections = pageData.content || [];
                const currentPage = pageData.page.number || 0;
                const totalPages = pageData.page.totalPages || 1;
                const totalElements = pageData.page.totalElements || 0;

                console.log(`TontineService: Collections Page ${currentPage + 1}/${totalPages} - ${collections.length} collections found (Total: ${totalElements})`);

                if (collections.length === 0) {
                    console.log('TontineService: No collections found on page.');
                    return of(null);
                }

                // Map API response to DB structure
                const mappedCollections = collections.map((c: any) => mapApiCollectionToLocal(c, this.commercialUsername));

                console.log(`TontineService: Saving ${mappedCollections.length} collections from page ${currentPage + 1}...`);

                // Save current batch immediately
                return from(this.dbService.saveTontineCollections(mappedCollections)).pipe(
                    tap(() => console.log(`TontineService: Collections page ${currentPage + 1}/${totalPages} saved successfully.`)),
                    switchMap(() => {
                        // Check if there are more pages to fetch
                        if (currentPage < totalPages - 1) {
                            console.log(`TontineService: Fetching next collections page (${currentPage + 2}/${totalPages})...`);
                            // Recursively fetch next page
                            return this.fetchAndSaveCollections(currentPage + 1, size);
                        } else {
                            console.log(`TontineService: All ${totalPages} collections pages fetched and saved successfully.`);
                            // DO NOT Recalculate totals here.
                            // The member total is already correctly set (Server Total + Unsynced Local Delta) in fetchAndSaveMembers.
                            // Re-summing local collections can be inaccurate if the device doesn't hold the full history.
                            return of(null);
                        }
                    }),
                    catchError(err => {
                        console.error(`TontineService: Error saving collections page ${currentPage + 1}:`, err);
                        this.log.log(`TontineService: Error saving collections page ${currentPage + 1}: ${JSON.stringify(err)}`);
                        throw err;
                    })
                );
            }),
            catchError(error => {
                console.error(`TontineService: Error fetching collections page ${page}:`, error);
                this.log.log(`TontineService: Error fetching collections page ${page}: ${JSON.stringify(error)}`);
                return of(null);
            })
        );
    }

    /**
     * Get session from local DB
     */
    getSession(): Observable<any> {
        return from(this.resolveSession());
    }

    /** Garde la session choisie par le commercial : les écrans y reviennent au lieu de l'annuelle. */
    selectSession(session: { id: string | number; kind?: string | null; year?: number | string | null }): void {
        const isCurrentAnnual = session.kind === 'ANNUAL' && Number(session.year) === new Date().getFullYear();
        if (isCurrentAnnual) {
            // Rien à retenir : l'annuelle de l'année est le choix par défaut, y compris l'an prochain.
            localStorage.removeItem(SELECTED_SESSION_KEY);
        } else {
            localStorage.setItem(SELECTED_SESSION_KEY, String(session.id));
        }
    }

    /** La fiche d'un membre d'une autre session rend cette session courante. */
    async selectSessionOfMember(member: { tontineSessionId?: string | null }): Promise<any | null> {
        const current = await this.resolveSession();
        if (!member.tontineSessionId || String(current?.id) === String(member.tontineSessionId)) {
            return null;
        }
        const own = (await this.dbService.listTontineSessions())
            .find(session => String(session.id) === String(member.tontineSessionId));
        if (own) {
            this.selectSession(own);
        }
        return own ?? null;
    }

    private async resolveSession(): Promise<any> {
        const selected = localStorage.getItem(SELECTED_SESSION_KEY);
        if (selected) {
            const found = (await this.dbService.listTontineSessions()).find(session => String(session.id) === selected);
            if (found) {
                return found;
            }
        }
        return this.dbService.getTontineSession();
    }

    listLocalSessions(): Promise<any[]> {
        return this.dbService.listTontineSessions();
    }

    private pickAnnualSession(sessions: any[]): any {
        const year = new Date().getFullYear();
        return sessions.find(session => session.kind === 'ANNUAL' && session.year === year)
            || sessions.find(session => session.status === 'ACTIVE')
            || sessions[0];
    }

    /**
     * Get members from local DB
     */
    getMembers(sessionId: string): Observable<TontineMemberView[]> {
        if (!this.commercialUsername) return of([]);

        return from(this.dbService.getTontineMembers(sessionId, this.commercialUsername)) as Observable<TontineMemberView[]>;
    }

    /**
     * Get collections from local DB
     */
    getCollections(commercialUsername?: string): Observable<any[]> {
        const username = commercialUsername || this.commercialUsername;
        console.log('TontineService.getCollections: commercialUsername =', username);
        if (!username) {
            console.log('TontineService.getCollections: No commercialUsername - returning empty array');
            return of([]);
        }
        console.log('TontineService.getCollections: Calling dbService.getTontineCollectionsByCommercial');
        return from(this.dbService.getTontineCollectionsByCommercial(username)).pipe(
            tap(collections => {
                console.log('TontineService.getCollections: Retrieved', collections?.length || 0, 'collections');
            })
        );
    }

    /**
     * Sync local changes to server
     */
    syncTontine(): Observable<void> {
        // Implement sync logic here (upload local members, collections, etc.)
        return of(void 0);
    }

    /**
     * Fetch and save tontine stocks from API
     * @deprecated This method is deprecated. Use SyncOrchestratorService.startSync() instead for reliable synchronization.
     * Kept for backward compatibility and testing purposes.
     */
    fetchAndSaveStocks(sessionId?: string): Observable<any> {
        console.log('TontineService: Fetching tontine stocks...');

        return this.getHeaders().pipe(
            switchMap(headers => this.http.get<any[]>(`${environment.apiUrl}/api/v2/commercial-stocks/positions`, {
                headers,
                params: { commercialUsername: this.commercialUsername || '', activityType: 'TONTINE', onlyPositive: 'false' }
            })),
            switchMap(response => {
                const stocks = Array.isArray(response) ? response : [];

                // Ensure stocks is an array before checking length or mapping
                if (!Array.isArray(stocks)) {
                    return of(null);
                }

                console.log(`TontineService: ${stocks.length} stocks found`);

                if (stocks.length === 0) {
                    return of(null);
                }

                // Map API response to DB structure
                const mappedStocks = stocks.map((s: any) => ({
                    articleId: String(s.articleId),
                    quantityRemaining: s.quantityOnHand || 0,
                    creditSalePrice: s.currentSaleUnitPrice || 0
                }));

                console.log('TontineService: Saving stocks to DB...');
                return from(this.commercialStockRepository.saveWithCommercialUsername(mappedStocks, this.commercialUsername || '', 'TONTINE')).pipe(
                    tap(() => console.log('TontineService: Stocks saved successfully')),
                    map(() => null)
                );
            }),
            catchError(error => {
                console.error('TontineService: Error fetching stocks:', error);
                this.log.log('TontineService: Error fetching stocks: ' + JSON.stringify(error));
                return of(null);
            })
        );
    }

    private generateUuid(): string {
        return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
            const r = Math.random() * 16 | 0;
            const v = c === 'x' ? r : (r & 0x3 | 0x8);
            return v.toString(16);
        });
    }

    /**
     * Get paginated tontine members (Native Views)
     *
     * @param sessionId Tontine Session ID
     * @param page Page number
     * @param size Page size
     * @param filters Optional filters
     * @returns Page of TontineMemberView
     */
    getTontineMembersPaginated(
        sessionId: string,
        page: number,
        size: number,
        filters?: any
    ): Observable<any> {
        if (!this.commercialUsername) {
            return of({ content: [], totalElements: 0, totalPages: 0, page, size });
        }
        return from(this.tontineMemberRepositoryExtensions.findBySessionAndCommercialPaginated(
            sessionId,
            this.commercialUsername,
            page,
            size,
            filters
        )).pipe(
            catchError(error => {
                console.error('Failed to load paginated tontine members:', error);
                return of({ content: [], totalElements: 0, totalPages: 0, page, size });
            })
        );
    }
    /**
     * Get paginated tontine collections (Native Views)
     *
     * @param commercialUsername Username (optional, defaults to current user)
     * @param page Page number
     * @param size Page size
     * @param filters Optional filters
     * @returns Page of TontineCollectionView
     */
    getTontineCollectionsPaginated(
        page: number,
        size: number,
        filters?: any
    ): Observable<any> {
        if (!this.commercialUsername) {
            return of({ content: [], totalElements: 0, totalPages: 0, page, size });
        }
        return from(this.tontineCollectionRepositoryExtensions.findViewsByCommercialPaginated(
            this.commercialUsername,
            page,
            size,
            filters
        )).pipe(
            catchError(error => {
                console.error('Failed to load paginated tontine collections:', error);
                return of({ content: [], totalElements: 0, totalPages: 0, page, size });
            })
        );
    }

    /**
     * Get paginated tontine deliveries (Native Views)
     *
     * @param page Page number
     * @param size Page size
     * @param filters Optional filters
     * @returns Page of TontineDeliveryView
     */
    getTontineDeliveriesPaginated(
        page: number,
        size: number,
        filters?: any
    ): Observable<any> {
        if (!this.commercialUsername) {
            return of({ content: [], totalElements: 0, totalPages: 0, page, size });
        }
        return from(this.tontineDeliveryRepositoryExtensions.findViewsByCommercialPaginated(
            this.commercialUsername,
            page,
            size,
            filters
        )).pipe(
            catchError(error => {
                console.error('Failed to load paginated tontine deliveries:', error);
                return of({ content: [], totalElements: 0, totalPages: 0, page, size });
            })
        );
    }

    /**
     * Get paginated tontine stocks
     *
     * @param sessionId Session ID
     * @param page Page number
     * @param size Page size
     * @param filters Optional filters
     * @returns Page of TontineStock
     */
    getTontineStocksPaginated(
        sessionId: string,
        page: number,
        size: number,
        filters?: any
    ): Observable<any> {
        if (!this.commercialUsername) {
            return of({ content: [], totalElements: 0, totalPages: 0, page, size });
        }
        return from(this.tontineStockRepositoryExtensions.findAvailableStocksByCommercialPaginated(
            this.commercialUsername,
            sessionId,
            page,
            size,
            filters
        )).pipe(
            catchError(error => {
                console.error('Failed to load paginated tontine stocks:', error);
                return of({ content: [], totalElements: 0, totalPages: 0, page, size });
            })
        );
    }
}
