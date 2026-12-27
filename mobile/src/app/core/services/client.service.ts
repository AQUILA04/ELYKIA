import { Injectable, Optional } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, from, of, concatMap, BehaviorSubject, throwError, firstValueFrom } from 'rxjs';
import {switchMap, catchError, map} from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { DatabaseService } from './database.service';
import { Client } from '../../models/client.model';
import { Account } from '../../models/account.model';
import { ApiResponse } from '../../models/api-response.model';
import { HealthCheckService } from './health-check.service';
import { LoggerService } from './logger.service';
import { PhotoSyncService } from './photo-sync.service';
import { Store } from '@ngrx/store';
import { selectAuthUser } from '../../store/auth/auth.selectors';
import { ClientRepositoryFilters, ClientRepositoryExtensions } from '../repositories/client.repository.extensions';
import { buildDateFilterClause } from '../models/date-filter.model';
import { ClientRepository } from '../repositories/client.repository';
import { AccountRepository } from '../repositories/account.repository';
import { DistributionRepository } from '../repositories/distribution.repository';
import { ClientSyncService } from './sync/client-sync.service';
import { AccountSyncService } from './sync/account-sync.service';
import { OnlineFirstWriteCoordinator } from './online-first-write.coordinator';
import { ReliquatService } from './reliquat.service';
import { ClientValidationRulesService } from './client-validation-rules.service';
import { SyncEngineService } from '../sync-v2/sync-engine.service';

export interface ClientInitializationProgress {
  isLoading: boolean;
  currentPage: number;
  totalPages: number;
  loadedClients: number;
  totalClients: number;
  message: string;
}

@Injectable({
  providedIn: 'root'
})
export class ClientService {
  private readonly CACHE_DURATION = 5 * 60 * 1000; // 5 minutes
  private readonly MAX_CLIENTS = 5000;
  private readonly PAGE_SIZE = 200;

  private clientsCache: { data: Client[]; timestamp: number; commercialUsername: string } | null = null;
  private initializationProgress$ = new BehaviorSubject<ClientInitializationProgress>({
    isLoading: false,
    currentPage: 0,
    totalPages: 0,
    loadedClients: 0,
    totalClients: 0,
    message: 'Prêt'
  });
  private commercialUsername: string | undefined; // Add this property

  constructor(
    private http: HttpClient,
    private dbService: DatabaseService,
    private healthCheckService: HealthCheckService,
    private log: LoggerService,
    private photoSyncService: PhotoSyncService,
    private store: Store, // Inject Store
    private clientRepository: ClientRepository,
    private clientRepositoryExtensions: ClientRepositoryExtensions,
    private accountRepository: AccountRepository,
    private distributionRepository: DistributionRepository,
    private clientSyncService: ClientSyncService,
    private accountSyncService: AccountSyncService,
    private onlineFirstWriteCoordinator: OnlineFirstWriteCoordinator,
    private reliquatService: ReliquatService,
    @Optional() private validationRulesService?: ClientValidationRulesService,
    @Optional() private syncEngine?: SyncEngineService
  ) {
    this.store.select(selectAuthUser).subscribe(user => {
      this.commercialUsername = user?.username;
    });
  }

  // Observable pour suivre le progrès d'initialisation
  getInitializationProgress(): Observable<ClientInitializationProgress> {
    return this.initializationProgress$.asObservable();
  }

  initializeClients(commercialUsername: string, forceRefresh: boolean = false): Observable<Client[]> {
    // Vérifier le cache si pas de rafraîchissement forcé
    if (!forceRefresh && this.isCacheValid(commercialUsername)) {
      this.log.log('[ClientService] Returning cached clients');
      this.updateProgress({
        isLoading: false,
        currentPage: 0,
        totalPages: 1,
        loadedClients: this.clientsCache!.data.length,
        totalClients: this.clientsCache!.data.length,
        message: 'Clients chargés depuis le cache'
      });
      return of(this.clientsCache!.data);
    }

    this.updateProgress({
      isLoading: true,
      currentPage: 0,
      totalPages: 0,
      loadedClients: 0,
      totalClients: 0,
      message: 'Vérification de la connexion...'
    });

    return this.healthCheckService.pingBackend().pipe(
      switchMap(isOnline => {
        if (isOnline) {
          this.updateProgress({
            isLoading: true,
            currentPage: 0,
            totalPages: 0,
            loadedClients: 0,
            totalClients: 0,
            message: 'Récupération des clients depuis l\'API...'
          });

          return this.fetchClientsFromApi(commercialUsername).pipe(
            concatMap(async (clients) => {
              // Note: clients here will be empty or partial because fetchClientsFromApi now handles saving internally
              // and we don't want to return all clients to avoid memory issues.

              this.updateProgress({
                isLoading: true,
                currentPage: 0,
                totalPages: 0,
                loadedClients: 0, // We don't know total loaded here easily without tracking
                totalClients: 0,
                message: 'Synchronisation des photos en cours...'
              });

              // Synchroniser les photos après l'initialisation des clients
              // WARNING: This might still be heavy if it tries to sync all photos at once.
              // Ideally PhotoSyncService should also be paginated or incremental.
              try {
                // Utiliser la nouvelle méthode de synchronisation par batch
                // We pass an empty array or handle it differently because we don't have all clients in memory anymore.
                // If photoSyncService needs the list of clients, we might need to change how it works.
                // For now, assuming it can work or we skip it here and let it run in background.
                // await this.photoSyncService.syncPhotosForClients(clients);
                // this.log.log('[ClientService] Photo synchronization completed');

                // Alternative: Trigger photo sync for local clients that need it, or just rely on background sync.
                 await this.log.log('[ClientService] Photo synchronization skipped in initializeClients to save memory. Should be handled by background sync.');

              } catch (error) {
                await this.log.log(`[ClientService] Photo synchronization failed: ${error}`);
              }

              this.updateProgress({
                isLoading: false,
                currentPage: 0,
                totalPages: 0,
                loadedClients: 0,
                totalClients: 0,
                message: `Synchronisation terminée`
              });

              return []; // Return empty array to indicate success but no data payload
            }),
            catchError(error => {
              const detail = error instanceof Error ? error.message : this.log.formatError(error);
              this.log.error(`[ClientService] API fetch/save failed — blocking initialization`, error);
              this.updateProgress({
                isLoading: false,
                currentPage: 0,
                totalPages: 0,
                loadedClients: 0,
                totalClients: 0,
                message: `Erreur clients: ${detail}`
              });
              // Ne pas avaler l'erreur (ex. FK 787) : l'init doit s'arrêter.
              return throwError(() => error instanceof Error ? error : new Error(detail));
            })
          );
        } else {
          this.updateProgress({
            isLoading: false,
            currentPage: 0,
            totalPages: 0,
            loadedClients: 0,
            totalClients: 0,
            message: 'Mode hors ligne'
          });

          return of([]);
        }
      }),
      catchError(error => {
        this.updateProgress({
          isLoading: false,
          currentPage: 0,
          totalPages: 0,
          loadedClients: 0,
          totalClients: 0,
          message: 'Erreur lors du chargement des clients'
        });
        this.log.error(`[ClientService] initializeClients error`, error);
        return throwError(() => error instanceof Error ? error : new Error(this.log.formatError(error)));
      })
    );
  }

  private async syncAdhesions(commercialUsername: string): Promise<void> {
    try {
      const url = `${environment.apiUrl}/api/v1/adhesions/by-commercial/${encodeURIComponent(commercialUsername)}`;
      const response = await firstValueFrom(
        this.http.get<ApiResponse<Array<{ clientId: number; adhesions: unknown[] }>>>(url)
      );
      const groups = response?.data ?? [];
      for (const group of groups) {
        await this.clientRepository.saveAdhesions(String(group.clientId), group.adhesions ?? []);
      }
      await this.log.log(`[ClientService] Adhesions synchronisées pour ${groups.length} client(s).`);
    } catch (error) {
      await this.log.log(`[ClientService] Sync adhésions ignorée: ${this.log.formatError(error)}`);
    }
  }

  private fetchClientsFromApi(commercialUsername: string): Observable<Client[]> {
    // We start the pagination process. We don't accumulate clients anymore.
    return this.fetchPageAndSave(commercialUsername, 0, this.PAGE_SIZE);
  }

  private fetchPageAndSave(commercialUsername: string, page: number, size: number): Observable<Client[]> {
      const url = `${environment.apiUrl}/api/v1/clients/by-commercial/${commercialUsername}?page=${page}&size=${size}&sort=id,desc&activeOnly=false`;

      return this.http.get<ApiResponse<{ content: Client[]; page: { totalPages: number; number: number; totalElements: number } }>>(url).pipe(
          switchMap(async (response) => {
              const clients = response.data.content;
              const pageInfo = response.data.page;

              if (page === 0) {
                  try {
                      await this.clientRepository.deleteSyncedForReinit(commercialUsername);
                      await this.log.log(`[ClientService] Purged synced clients before re-initialization for ${commercialUsername}`);
                  } catch (purgeError) {
                      this.log.error(`[ClientService] Failed to purge synced clients (page 0)`, purgeError);
                      throw purgeError;
                  }
              }

              if (clients.length > 0) {
                  try {
                      const merged = await this.clientRepository.reconcileIncomingServerClients(clients, commercialUsername);
                      if (merged > 0) {
                          await this.log.log(`[ClientService] Reconciled ${merged} local client duplicate(s) before page ${page + 1} import.`);
                      }
                      await this.clientRepository.saveAll(clients);
                  } catch (saveError) {
                      this.log.error(`[ClientService] Failed to save clients page ${page}`, saveError);
                      throw saveError;
                  }
              }

              this.updateProgress({
                  isLoading: true,
                  currentPage: page + 1,
                  totalPages: pageInfo.totalPages,
                  loadedClients: (page * size) + clients.length,
                  totalClients: pageInfo.totalElements,
                  message: `Chargement page ${page + 1}/${pageInfo.totalPages}...`
              });

              await this.log.log(`[ClientService] Processed page ${page + 1}/${pageInfo.totalPages}, saved ${clients.length} clients.`);

              // If there are more pages, fetch the next one
              if (page < pageInfo.totalPages - 1) {
                  // Recursive call, but we wrap it in from() because it returns an Observable
                  // We wait for the next page to complete
                  return await this.fetchPageAndSave(commercialUsername, page + 1, size).toPromise() || [];
              }
              await this.syncAdhesions(commercialUsername);
              if (this.validationRulesService) {
                  await this.validationRulesService.refreshFromServer();
              }
              // La purge page 0 a effacé les reliquats synchronisés : les recharger tout de suite.
              await firstValueFrom(this.reliquatService.refreshReliquatsFromServer(commercialUsername));
              return [];
          }),
          catchError(error => {
              const detail = error instanceof Error ? error.message : this.log.formatError(error);
              this.log.error(`[ClientService] Error fetching/saving page ${page}`, error);
              return throwError(() => error instanceof Error ? error : new Error(detail));
          })
      );
  }

  // Méthodes utilitaires pour la gestion du cache
  private isCacheValid(commercialUsername: string): boolean {
    if (!this.clientsCache) return false;

    const now = Date.now();
    const isExpired = (now - this.clientsCache.timestamp) > this.CACHE_DURATION;
    const isSameUser = this.clientsCache.commercialUsername === commercialUsername;

    return !isExpired && isSameUser;
  }

  private updateCache(clients: Client[], commercialUsername: string): void {
    this.clientsCache = {
      data: clients,
      timestamp: Date.now(),
      commercialUsername
    };
  }

  private updateProgress(progress: ClientInitializationProgress): void {
    this.initializationProgress$.next(progress);
  }

  // Méthode pour vider le cache manuellement
  clearCache(): void {
    this.clientsCache = null;
    this.log.log('[ClientService] Cache cleared');
  }

  async createClientLocally(
    clientData: any,
    commercialUsername: string,
    forceOffline = false
  ): Promise<{ client: Client; account: Account }> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }

    const { client: newClient, account: newAccount } = await this.buildNewClientAndAccount(clientData, commercialUsername);
    if (this.syncEngine) {
      const persisted = await this.persistNewClient(newClient, newAccount, false);
      const outcome = await this.syncEngine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername,
          aggregateType: 'CLIENT',
          aggregateUid: persisted.client.id,
          operation: 'CREATE',
          payload: {
            firstname: persisted.client.firstname,
            lastname: persisted.client.lastname,
            address: persisted.client.address,
            phone: persisted.client.phone,
            cardID: persisted.client.cardID,
            cardType: persisted.client.cardType,
            dateOfBirth: persisted.client.dateOfBirth,
            contactPersonName: persisted.client.contactPersonName,
            contactPersonPhone: persisted.client.contactPersonPhone,
            contactPersonAddress: persisted.client.contactPersonAddress,
            quarter: persisted.client.quarter,
            occupation: persisted.client.occupation,
            clientType: persisted.client.clientType ?? 'CLIENT',
            latitude: persisted.client.latitude,
            longitude: persisted.client.longitude,
            mll: persisted.client.mll,
            phoneVerifiedWithClient: persisted.client.phoneVerifiedWithClient ?? false,
            capturedAt: persisted.client.capturedAt
          }
        },
        localResult: persisted,
        forceOffline
      });

      // Compte lié au même clientUid permanent (zéro id_mappings)
      await this.syncEngine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername,
          aggregateType: 'ACCOUNT',
          aggregateUid: persisted.account.id,
          operation: 'CREATE',
          dependsOnUid: persisted.client.id,
          payload: {
            clientUid: persisted.client.id,
            accountNumber: persisted.account.accountNumber,
            accountBalance: persisted.account.accountBalance ?? 0,
            status: persisted.account.status ?? 'ACTIF'
          }
        },
        localResult: persisted.account,
        forceOffline: outcome.mode === 'offline' || forceOffline
      });

      // Photos découplées dans media_outbox
      if (persisted.client.profilPhoto) {
        await this.syncEngine.enqueueClientMedia({
          entityUid: persisted.client.id,
          fieldName: 'profilPhoto',
          localFilePath: persisted.client.profilPhoto,
          commercialUsername,
          cardType: persisted.client.cardType,
          cardNumber: persisted.client.cardID
        });
      }
      if (persisted.client.cardPhoto) {
        await this.syncEngine.enqueueClientMedia({
          entityUid: persisted.client.id,
          fieldName: 'cardPhoto',
          localFilePath: persisted.client.cardPhoto,
          commercialUsername,
          cardType: persisted.client.cardType,
          cardNumber: persisted.client.cardID
        });
      }

      return outcome.data;
    }

    const writeResult = await this.onlineFirstWriteCoordinator.executeWrite({
      entityLabel: 'client',
      forceOffline,
      saveOffline: () => this.persistNewClient(newClient, newAccount, false),
      saveOnline: () => this.persistNewClient(newClient, newAccount, true)
    });
    return writeResult.data;
  }

  private async buildNewClientAndAccount(
    clientData: any,
    commercialUsername: string
  ): Promise<{ client: Client; account: Account }> {
    let totalClients = 0;
    try {
      totalClients = await this.clientRepositoryExtensions.countByCommercial(this.commercialUsername!);
    } catch (error: any) {
      const errorMessage = `[ClientService] createClientLocally: Error counting clients. Message: ${error.message}`;
      await this.log.log(errorMessage);
      console.error('Error counting clients:', error);
      throw error;
    }

    let clientCode = '';
    let accountNumber = '';
    let newClientIndex = totalClients + 1;
    let codeExists = true;
    let accountExists = true;

    while (codeExists || accountExists) {
      clientCode = `${commercialUsername.slice(-2)}${newClientIndex.toString().padStart(3, '0')}`;
      accountNumber = `0021${commercialUsername.slice(-2)}${newClientIndex.toString().padStart(4, '0')}`;

      const codeResult = await this.dbService.query('SELECT COUNT(*) as count FROM clients WHERE code = ?', [clientCode]);
      codeExists = (codeResult.values?.[0]?.count ?? 0) > 0;

      const accountResult = await this.dbService.query('SELECT COUNT(*) as count FROM accounts WHERE accountNumber = ?', [accountNumber]);
      accountExists = (accountResult.values?.[0]?.count ?? 0) > 0;

      if (codeExists || accountExists) {
        newClientIndex++;
      }
    }

    const now = new Date();
    const timezoneOffset = now.getTimezoneOffset() * 60000;
    const localTime = new Date(now.getTime() - timezoneOffset);

    const capturedIso = localTime.toISOString().slice(0, -5);
    const activeCycleYear = this.validationRulesService?.currentRules?.activeCycleYear ?? new Date().getFullYear();

    const newClient: Client = {
      ...clientData,
      id: this.generateUuid(),
      isLocal: true,
      isSync: false,
      commercial: commercialUsername,
      code: clientCode,
      createdAt: capturedIso,
      capturedAt: clientData.capturedAt || capturedIso,
      syncDate: '',
      tontineCollector: commercialUsername,
      activationStatus: 'ACTIVE',
      phoneVerifiedWithClient: Boolean(clientData.phoneVerifiedWithClient),
      pendingRenewal: false,
      activeCycleYear
    };

    const newAccount: Account = {
      id: this.generateUuid(),
      accountNumber,
      accountBalance: clientData.balance || 0,
      status: 'ACTIF',
      clientId: newClient.id,
      isSync: false,
      syncDate: '',
      isLocal: true,
      createdAt: new Date().toISOString()
    };

    return { client: newClient, account: newAccount };
  }

  private async persistNewClient(
    newClient: Client,
    newAccount: Account,
    online: boolean
  ): Promise<{ client: Client; account: Account }> {
    if (online) {
      const response = await this.clientSyncService.postCreateClient(newClient);
      const serverClientId = response.id.toString();
      const syncedClient: Client = {
        ...newClient,
        id: serverClientId,
        isLocal: false,
        isSync: true,
        syncDate: new Date().toISOString(),
        profilPhotoUrl: response.profilPhotoUrl ?? newClient.profilPhotoUrl,
        cardPhotoUrl: response.cardPhotoUrl ?? newClient.cardPhotoUrl
      };
      const syncedAccount: Account = {
        ...newAccount,
        id: response.accountId?.toString() || newAccount.id,
        clientId: serverClientId,
        isLocal: false,
        isSync: true,
        syncDate: new Date().toISOString()
      };
      await this.saveClientAndAccountTransaction(syncedClient, syncedAccount);
      return { client: syncedClient, account: syncedAccount };
    }

    await this.saveClientAndAccountTransaction(
      { ...newClient, isLocal: true, isSync: false },
      { ...newAccount, isLocal: true, isSync: false }
    );
    return { client: newClient, account: newAccount };
  }

  private async saveClientAndAccountTransaction(client: Client, account: Account): Promise<void> {
    const nowIso = new Date().toISOString();

    const clientSql = `INSERT OR REPLACE INTO clients (
      id, firstname, lastname, fullName, phone, address, dateOfBirth, occupation,
      clientType, cardType, cardID, quarter, commercial, isLocal, isSync, syncDate,
      syncHash, latitude, longitude, mll, contactPersonName, contactPersonPhone,
      contactPersonAddress, code, profilPhoto, creditInProgress, cardPhoto,
      profilPhotoUrl, cardPhotoUrl, profilPhotoThumbUrl, cardPhotoThumbUrl,
      updatedPhotoUrl, tontineCollector, createdAt,
      activationStatus, capturedAt, lastRenewedAt, phoneVerifiedWithClient, pendingRenewal, activeCycleYear
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`;

    const clientParams = [
      client.id,
      client.firstname ?? null,
      client.lastname ?? null,
      client.fullName ?? null,
      client.phone ?? null,
      client.address ?? null,
      client.dateOfBirth ?? null,
      client.occupation ?? null,
      client.clientType ?? null,
      client.cardType ?? null,
      client.cardID ?? null,
      client.quarter ?? null,
      client.commercial ?? null,
      client.isLocal ? 1 : 0,
      client.isSync ? 1 : 0,
      client.syncDate || nowIso,
      null,
      client.latitude ?? 0,
      client.longitude ?? 0,
      client.mll ?? null,
      client.contactPersonName ?? null,
      client.contactPersonPhone ?? null,
      client.contactPersonAddress ?? null,
      client.code ?? null,
      client.profilPhoto ?? null,
      0,
      client.cardPhoto ?? null,
      client.profilPhotoUrl ?? null,
      client.cardPhotoUrl ?? null,
      client.profilPhotoThumbUrl ?? null,
      client.cardPhotoThumbUrl ?? null,
      0,
      client.tontineCollector ?? null,
      client.createdAt ?? nowIso,
      client.activationStatus ?? 'ACTIVE',
      client.capturedAt ?? client.createdAt ?? nowIso,
      client.lastRenewedAt ?? null,
      client.phoneVerifiedWithClient ? 1 : 0,
      client.pendingRenewal ? 1 : 0,
      client.activeCycleYear ?? null
    ];

    const accountSql = `INSERT INTO accounts (
      id, accountNumber, accountBalance, status, clientId, isLocal, isSync, syncDate, syncHash, old_balance, updated, createdAt
    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`;

    const accountParams = [
      account.id,
      account.accountNumber,
      account.accountBalance ?? 0,
      account.status ?? 'ACTIF',
      account.clientId,
      account.isLocal ? 1 : 0,
      account.isSync ? 1 : 0,
      account.syncDate || nowIso,
      null,
      null,
      0,
      account.createdAt ?? nowIso
    ];

    await this.dbService.executeSet([
      { statement: clientSql, values: clientParams },
      { statement: accountSql, values: accountParams }
    ]);
    await this.log.log(`[ClientService] Client and account saved atomically (online=${client.isSync}).`);
  }


  private generateUuid(): string {
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
      var r = Math.random() * 16 | 0, v = c == 'x' ? r : (r & 0x3 | 0x8);
      return v.toString(16);
    });
  }

  // Public method to get clients as Observable for UI components
  getClients(): Observable<Client[]> {
    // WARNING: This loads all clients. UI should use pagination instead.
    // We return empty array to force usage of pagination, or we could implement a default pagination.
    // For now, let's log a warning and return empty to avoid memory crash.
    this.log.log('[ClientService] getClients called. This method is deprecated and returns empty. Use getClientsPaginated.');
    return of([]);
  }

  // Méthode pour obtenir des statistiques sur les clients
  async getClientStats(): Promise<{
    total: number;
    local: number;
    synced: number;
    withCredit: number;
    activeAccounts: number;
  }> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }
    try {
      // OPTIMIZATION: Use SQL counts instead of loading all objects
      const total = await this.clientRepositoryExtensions.countByCommercial(this.commercialUsername);
      const local = await this.clientRepositoryExtensions.countByCommercial(this.commercialUsername, { isLocal: true });
      const synced = await this.clientRepositoryExtensions.countByCommercial(this.commercialUsername, { isSync: true });
      const withCredit = await this.clientRepositoryExtensions.countWithActiveCreditByCommercial(this.commercialUsername);

      // For active accounts, we use a direct query via dbService or add a method to AccountRepository/ClientRepositoryExtensions
      // Since we don't have a direct method yet, let's use a raw query via dbService for now, but optimized.
      // Or better, let's add a method to ClientRepositoryExtensions if possible, or just use a raw count here.
      // We can use accountRepository if we add a count method there.
      // For now, let's use a raw query to avoid loading objects.
      const activeAccountsSql = `
        SELECT COUNT(*) as count
        FROM accounts a
        JOIN clients c ON a.clientId = c.id
        WHERE c.commercial = ? AND a.status = 'ACTIF'
      `;
      const activeAccountsResult = await this.dbService.query(activeAccountsSql, [this.commercialUsername]);
      const activeAccounts = activeAccountsResult.values?.[0]?.count || 0;

      return {
        total,
        local,
        synced,
        withCredit,
        activeAccounts
      };
    } catch (error: any) {
      await this.log.log(`[ClientService] getClientStats error: ${error.message}`);
      return {
        total: 0,
        local: 0,
        synced: 0,
        withCredit: 0,
        activeAccounts: 0
      };
    }
  }

  // Méthode pour rechercher des clients avec pagination locale
  searchClients(query: string, limit: number = 50): Observable<Client[]> {
    if (!this.commercialUsername) return of([]);

    // OPTIMIZATION: Use paginated search directly
    return from(this.clientRepositoryExtensions.findByCommercialPaginated(
      this.commercialUsername,
      0,
      limit,
      { searchQuery: query }
    )).pipe(
      map(page => page.content),
      catchError(error => {
        this.log.log(`[ClientService] searchClients error: ${error.message}`);
        return of([]);
      })
    );
  }

  async updateClientCreditStatus(clientId: string, creditInProgress: boolean): Promise<void> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }

    // OPTIMIZATION: Update specific client instead of loading all
    const client = await this.clientRepository.findById(clientId);
    if (client) {
        client.creditInProgress = creditInProgress;
        await this.clientRepository.saveAll([client]);
    }
  }

  async updateClientBalance(clientId: string, balance: number, forceOffline = false): Promise<Account> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }

    const client = await this.clientRepository.findById(clientId);
    if (!client) {
      throw new Error('Client not found');
    }

    const writeResult = await this.onlineFirstWriteCoordinator.executeWrite({
      entityLabel: 'account-balance',
      forceOffline,
      saveOffline: () => this.persistClientBalance(client, balance, false),
      saveOnline: () => this.persistClientBalance(client, balance, true)
    });
    return writeResult.data;
  }

  private async persistClientBalance(client: Client, balance: number, online: boolean): Promise<Account> {
    const account = await this.accountRepository.findByClientId(client.id);

    if (account) {
      const isNumericId = /^[0-9]+$/.test(account.id);
      if (online && isNumericId && !account.isLocal) {
        const nextAccount: Account = {
          ...account,
          accountBalance: balance,
          old_balance: account.accountBalance > 0 ? account.accountBalance : account.old_balance,
          updated: false,
          isSync: true,
          syncDate: new Date().toISOString()
        };
        await this.accountSyncService.postUpdateAccount(nextAccount);
        await this.accountRepository.saveAll([nextAccount]);
        return nextAccount;
      }

      if (account.accountBalance > 0 && isNumericId) {
        account.old_balance = account.accountBalance;
        account.updated = true;
        account.syncDate = new Date().toISOString();
      }
      account.accountBalance = balance;
      await this.accountRepository.saveAll([account]);
      return account;
    }

    const timestamp = Date.now().toString().slice(-6);
    const newAccountNumber = `0021${client.commercial.slice(-2)}${timestamp}`;
    const newAccount: Account = {
      id: this.generateUuid(),
      accountNumber: newAccountNumber,
      accountBalance: balance,
      status: 'ACTIF',
      clientId: client.id,
      isLocal: true,
      isSync: false,
      createdAt: new Date().toISOString(),
      syncDate: ''
    };
    await this.accountRepository.saveAll([newAccount]);
    return newAccount;
  }

  async deleteClient(id: string): Promise<void> {
    await this.clientRepository.deleteClientAndRelatedData(id);
  }

  async updateClient(client: Client, forceOffline = false): Promise<Client> {
    if (this.syncEngine) {
      const previous = await this.clientRepository.findById(client.id);
      const mergeableKeys: Array<keyof Client> = [
        'firstname', 'lastname', 'address', 'phone', 'cardID', 'cardType',
        'dateOfBirth', 'contactPersonName', 'contactPersonPhone', 'contactPersonAddress',
        'quarter', 'occupation', 'latitude', 'longitude', 'mll'
      ];
      const dirtyFields: string[] = [];
      const payload: Record<string, unknown> = {
        phoneVerifiedWithClient: client.phoneVerifiedWithClient ?? false,
        capturedAt: client.capturedAt ?? null
      };
      for (const k of mergeableKeys) {
        payload[k as string] = (client as any)[k] ?? null;
        if (!previous || (previous as any)[k] !== (client as any)[k]) {
          dirtyFields.push(k as string);
        }
      }

      const persisted = await this.clientRepository.updateClient(client);
      if (dirtyFields.length > 0) {
        await this.dbService.execute(
          `UPDATE clients SET dirtyFields = ?, syncState = 'DIRTY_UPDATE' WHERE id = ?`,
          [JSON.stringify(dirtyFields), persisted.id]
        );
        const outcome = await this.syncEngine.enqueueAfterLocalWrite({
          mutation: {
            commercialUsername: this.commercialUsername || client.commercial || '',
            aggregateType: 'CLIENT',
            aggregateUid: persisted.id,
            operation: 'UPDATE_INFO',
            dirtyFields,
            baseServerSeq: (previous as any)?.serverSeq ?? 0,
            payload
          },
          localResult: persisted,
          forceOffline
        });
        return outcome.data;
      }
      return persisted;
    }

    const writeResult = await this.onlineFirstWriteCoordinator.executeWrite({
      entityLabel: 'client-info',
      forceOffline,
      saveOffline: () => this.clientRepository.updateClient(client),
      saveOnline: async () => {
        await this.clientSyncService.postUpdateClientInfo(client);
        const persisted = await this.clientRepository.updateClient(client);
        await this.clientRepository.markAsInfoSynced(persisted.id);
        return persisted;
      }
    });
    return writeResult.data;
  }

  /**
   * Renouvelle un client existant (DORMANT) en ligne ou hors ligne (Modules 4 & 5, RG-21, CH-05 A).
   * Hors ligne : bascule immédiatement le client en ACTIVE local (pendingRenewal=true) pour
   * apparaître dans « Clients 2027 » avec badge Local et permettre une opération dans la foulée.
   */
  async renewClient(client: Client, forceOffline = false): Promise<Client> {
    const now = new Date();
    const localIso = new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, -5);
    const activeCycleYear = this.validationRulesService?.currentRules?.activeCycleYear ?? now.getFullYear();

    const prepared: Client = {
      ...client,
      activationStatus: 'ACTIVE',
      phoneVerifiedWithClient: true,
      capturedAt: client.capturedAt || localIso,
      lastRenewedAt: localIso,
      activeCycleYear
    };

    if (this.syncEngine) {
      const offlineClient: Client = { ...prepared, pendingRenewal: true, updatedInfo: true };
      const persisted = await this.clientRepository.updateClient(offlineClient);
      const outcome = await this.syncEngine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: this.commercialUsername || prepared.commercial || '',
          aggregateType: 'CLIENT',
          aggregateUid: persisted.id,
          operation: 'RENEW',
          payload: {
            firstname: prepared.firstname,
            lastname: prepared.lastname,
            address: prepared.address,
            phone: prepared.phone,
            cardID: prepared.cardID,
            cardType: prepared.cardType,
            dateOfBirth: prepared.dateOfBirth,
            quarter: prepared.quarter,
            occupation: prepared.occupation,
            contactPersonName: prepared.contactPersonName,
            contactPersonPhone: prepared.contactPersonPhone,
            contactPersonAddress: prepared.contactPersonAddress,
            latitude: prepared.latitude,
            longitude: prepared.longitude,
            mll: prepared.mll,
            tontineCollector: prepared.tontineCollector,
            phoneVerifiedWithClient: true,
            capturedAt: prepared.capturedAt
          }
        },
        localResult: persisted,
        forceOffline
      });
      if (outcome.mode === 'online') {
        await this.clientRepository.markRenewalSynced(persisted.id, activeCycleYear);
        return (await this.clientRepository.findById(persisted.id)) || outcome.data;
      }
      return outcome.data;
    }

    const writeResult = await this.onlineFirstWriteCoordinator.executeWrite({
      entityLabel: 'client-renewal',
      forceOffline,
      saveOffline: async () => {
        const offlineClient: Client = {
          ...prepared,
          pendingRenewal: true,
          updatedInfo: true
        };
        return this.clientRepository.updateClient(offlineClient);
      },
      saveOnline: async () => {
        await this.clientSyncService.postRenewClient(prepared);
        const onlineClient: Client = {
          ...prepared,
          pendingRenewal: false,
          updatedInfo: false
        };
        const persisted = await this.clientRepository.updateClient(onlineClient);
        await this.clientRepository.markRenewalSynced(persisted.id, activeCycleYear);
        return (await this.clientRepository.findById(persisted.id)) || persisted;
      }
    });
    return writeResult.data;
  }

  /**
   * Ajoute un client retrouvé par recherche exacte agence (CH-06 A) dans la vue « Clients existants » locale.
   */
  async claimClientFromAgency(client: Client, commercialUsername: string): Promise<Client> {
    const claimed: Client = {
      ...client,
      id: String(client.id),
      commercial: commercialUsername,
      tontineCollector: client.tontineCollector || commercialUsername,
      activationStatus: 'DORMANT',
      pendingRenewal: false,
      isLocal: false,
      isSync: true,
    };
    await this.clientRepository.saveAll([claimed]);
    return (await this.clientRepository.findById(claimed.id)) || claimed;
  }

  /**
   * Le nom est modifiable sauf si un crédit est en cours,
   * sauf lors d'un renouvellement (RG-23) ou lorsqu'une distribution locale non synchronisée existe.
   */
  async canEditClientName(clientId: string, renewMode = false): Promise<boolean> {
    if (renewMode) {
      return true;
    }
    const client = await this.clientRepository.findById(clientId);
    if (!client) {
      return false;
    }
    if (!client.creditInProgress) {
      return true;
    }
    return this.distributionRepository.hasUnsyncedForClient(clientId);
  }

  async updateClientLocation(
    id: string,
    latitude: number,
    longitude: number,
    forceOffline = false
  ): Promise<Client> {
    if (this.syncEngine) {
      const persisted = await this.clientRepository.updateLocation(id, latitude, longitude);
      const outcome = await this.syncEngine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: this.commercialUsername || persisted.commercial || '',
          aggregateType: 'CLIENT',
          aggregateUid: persisted.id,
          operation: 'UPDATE_LOCATION',
          dirtyFields: ['latitude', 'longitude'],
          payload: { latitude, longitude }
        },
        localResult: persisted,
        forceOffline
      });
      return outcome.data;
    }

    const writeResult = await this.onlineFirstWriteCoordinator.executeWrite({
      entityLabel: 'client-location',
      forceOffline,
      saveOffline: () => this.clientRepository.updateLocation(id, latitude, longitude),
      saveOnline: async () => {
        const existing = await this.clientRepository.findById(id);
        if (!existing) {
          throw new Error('Client not found');
        }
        const toSync: Client = { ...existing, latitude, longitude };
        await this.clientSyncService.postUpdateClientLocation(toSync);
        const client = await this.clientRepository.updateLocation(id, latitude, longitude);
        await this.clientRepository.markAsLocationSynced(client.id);
        return client;
      }
    });
    return writeResult.data;
  }

  async updateClientPhotosAndInfo(data: {
    clientId: string;
    cardType: string;
    cardID: string;
    profilPhoto: string | null;
    cardPhoto: string | null;
    profilPhotoUrl?: string | null;
    cardPhotoUrl?: string | null;
  }, forceOffline = false): Promise<Client> {
    if (this.syncEngine) {
      const previous = await this.clientRepository.findById(data.clientId);
      const persisted = await this.clientRepository.updatePhotosAndInfo(data);
      const commercialUsername = this.commercialUsername || persisted.commercial || '';
      const outcome = await this.syncEngine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername,
          aggregateType: 'CLIENT',
          aggregateUid: persisted.id,
          operation: 'UPDATE_INFO',
          dirtyFields: ['cardType', 'cardID'],
          baseServerSeq: (previous as any)?.serverSeq ?? 0,
          payload: {
            cardType: data.cardType,
            cardID: data.cardID
          }
        },
        localResult: persisted,
        forceOffline
      });
      if (data.profilPhoto) {
        await this.syncEngine.enqueueClientMedia({
          entityUid: persisted.id,
          fieldName: 'profilPhoto',
          localFilePath: data.profilPhoto,
          commercialUsername,
          cardType: data.cardType,
          cardNumber: data.cardID
        });
      }
      if (data.cardPhoto) {
        await this.syncEngine.enqueueClientMedia({
          entityUid: persisted.id,
          fieldName: 'cardPhoto',
          localFilePath: data.cardPhoto,
          commercialUsername,
          cardType: data.cardType,
          cardNumber: data.cardID
        });
      }
      return outcome.data;
    }

    const writeResult = await this.onlineFirstWriteCoordinator.executeWrite({
      entityLabel: 'client-photos',
      forceOffline,
      saveOffline: () => this.clientRepository.updatePhotosAndInfo(data),
      saveOnline: async () => {
        const existing = await this.clientRepository.findById(data.clientId);
        if (!existing) {
          throw new Error('Client not found');
        }
        const toSync: Client = {
          ...existing,
          cardType: data.cardType,
          cardID: data.cardID,
          profilPhoto: data.profilPhoto ?? existing.profilPhoto,
          cardPhoto: data.cardPhoto ?? existing.cardPhoto
        };
        // Card info online; photos stay best-effort (non-blocking)
        await this.clientSyncService.postUpdateClientInfo(toSync);
        const client = await this.clientRepository.updatePhotosAndInfo(data);
        await this.clientRepository.markAsInfoSynced(client.id);
        void this.tryUploadClientPhotos(client);
        return client;
      }
    });
    return writeResult.data;
  }

  private async tryUploadClientPhotos(client: Client): Promise<void> {
    try {
      if (!client.profilPhoto && !client.cardPhoto) {
        return;
      }
      await this.clientSyncService.postUpdateClientPhotos(client);
      await this.clientRepository.markAsPhotoSynced(client.id);
    } catch (error) {
      void this.log.log(
        `[ClientService] Best-effort photo upload failed for ${client.id}: ${String(error)}`
      );
    }
  }

  async getClientById(id: string): Promise<Client> {
    const client = await this.clientRepository.findById(id);
    if (!client) {
      throw new Error('Client not found');
    }
    return client;
  }

  // ==================== UNIQUENESS CHECK METHODS ====================

  /**
   * Check if a phone number already exists in the local database.
   * Uses a direct SQL query to avoid relying on the paginated NgRx store.
   *
   * @param phone Phone number to check
   * @param excludeId Optional client ID to exclude from the check (for updates)
   * @returns true if the phone already exists
   */
  async checkPhoneExists(phone: string, excludeId?: string): Promise<boolean> {
    if (!phone) return false;
    const sql = excludeId
      ? `SELECT COUNT(*) as count FROM clients WHERE phone = ? AND id != ?`
      : `SELECT COUNT(*) as count FROM clients WHERE phone = ?`;
    const params = excludeId ? [phone, excludeId] : [phone];
    const result = await this.dbService.query(sql, params);
    return (result.values?.[0]?.count ?? 0) > 0;
  }

  /**
   * Check if a card ID already exists in the local database.
   * Uses a direct SQL query to avoid relying on the paginated NgRx store.
   *
   * @param cardID Card ID to check
   * @param excludeId Optional client ID to exclude from the check (for updates)
   * @returns true if the card ID already exists
   */
  async checkCardIDExists(cardID: string, excludeId?: string): Promise<boolean> {
    if (!cardID) return false;
    const sql = excludeId
      ? `SELECT COUNT(*) as count FROM clients WHERE cardID = ? AND id != ?`
      : `SELECT COUNT(*) as count FROM clients WHERE cardID = ?`;
    const params = excludeId ? [cardID, excludeId] : [cardID];
    const result = await this.dbService.query(sql, params);
    return (result.values?.[0]?.count ?? 0) > 0;
  }

  // ==================== PAGINATION METHODS ====================

  /**
   * Get paginated clients from local database
   *
   * **SECURITY**: This method requires commercialUsername for data isolation
   *
   * @param commercialUsername Username of the commercial (REQUIRED)
   * @param page Page number (zero-indexed)
   * @param size Number of items per page
   * @param filters Optional filters
   * @returns Page of clients
   */
  async reconcileCreditInProgress(commercialUsername: string): Promise<void> {
    if (!commercialUsername) {
      throw new Error('commercialUsername is required for security');
    }
    await this.clientRepositoryExtensions.reconcileCreditInProgress(commercialUsername);
  }

  async getClientsPaginated(
    commercialUsername: string,
    page: number,
    size: number,
    filters?: ClientRepositoryFilters
  ): Promise<{ content: Client[]; totalElements: number; totalPages: number; page: number; size: number }> {
    if (!commercialUsername) {
      throw new Error('commercialUsername is required for security');
    }

    if (page === 0) {
      await this.reconcileCreditInProgress(commercialUsername);
    }

    return this.clientRepositoryExtensions.findByCommercialPaginated(commercialUsername, page, size, filters);
  }

}
