import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { BehaviorSubject, firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../models/api-response.model';
import { Client } from '../../models/client.model';
import { AuthService } from './auth.service';
import { DatabaseService } from './database.service';
import { LoggerService } from './logger.service';
import {
  ClientValidationRules,
  DEFAULT_CLIENT_VALIDATION_RULES,
  normalizeTogoPhone,
} from '../utils/client-validation.util';

export interface AgencyLookupResult {
  outcome: 'CLAIMABLE' | 'ASSIGNED_OTHER_COMMERCIAL' | 'NOT_FOUND';
  message: string;
  assignedCommercialUsername?: string | null;
  client?: Client | null;
}

@Injectable({
  providedIn: 'root',
})
export class ClientValidationRulesService {
  private readonly rulesSubject = new BehaviorSubject<ClientValidationRules>(DEFAULT_CLIENT_VALIDATION_RULES);
  readonly rules$ = this.rulesSubject.asObservable();
  private loadedFromDb = false;

  constructor(
    private readonly http: HttpClient,
    private readonly dbService: DatabaseService,
    private readonly authService: AuthService,
    private readonly log: LoggerService
  ) {}

  get currentRules(): ClientValidationRules {
    return this.rulesSubject.value;
  }

  /**
   * Charge les règles depuis SQLite (cache hors ligne) avec repli immédiat sur les valeurs par défaut.
   */
  async loadFromLocalCache(): Promise<ClientValidationRules> {
    if (this.loadedFromDb) {
      return this.rulesSubject.value;
    }
    try {
      const res = await this.dbService.query(
        'SELECT rulesJson FROM client_validation_rules_cache WHERE id = 1 LIMIT 1'
      );
      const raw = res.values?.[0]?.rulesJson;
      if (raw) {
        const parsed = JSON.parse(raw) as Partial<ClientValidationRules>;
        const merged = this.mergeWithDefaults(parsed);
        this.rulesSubject.next(merged);
        this.loadedFromDb = true;
        return merged;
      }
    } catch (error) {
      await this.log.log(
        `[ClientValidationRulesService] Cache local indisponible, valeurs par défaut utilisées: ${
          error instanceof Error ? error.message : String(error)
        }`
      );
    }
    this.loadedFromDb = true;
    return this.rulesSubject.value;
  }

  /**
   * Rafraîchit les règles depuis GET /api/v1/clients/validation-rules et les met en cache SQLite.
   * Ne bloque jamais en mode hors ligne.
   */
  async refreshFromServer(): Promise<ClientValidationRules> {
    await this.loadFromLocalCache();
    try {
      const headers = this.buildAuthHeaders();
      const response = await firstValueFrom(
        this.http.get<ApiResponse<ClientValidationRules>>(
          `${environment.apiUrl}/api/v1/clients/validation-rules`,
          { headers }
        )
      );
      if (response?.data) {
        const merged = this.mergeWithDefaults(response.data);
        this.rulesSubject.next(merged);
        await this.persistToLocalCache(merged);
        return merged;
      }
    } catch (error) {
      await this.log.log(
        `[ClientValidationRulesService] Rafraîchissement serveur ignoré (hors ligne ou erreur): ${
          error instanceof Error ? error.message : String(error)
        }`
      );
    }
    return this.rulesSubject.value;
  }

  /**
   * Recherche exacte dans l'agence par numéro de téléphone ou pièce d'identité (CH-06 A).
   * En ligne uniquement — évite toute consultation du portefeuille d'un autre commercial.
   */
  async lookupInAgency(params: { phone?: string; cardId?: string }): Promise<AgencyLookupResult> {
    let httpParams = new HttpParams();
    if (params.phone?.trim()) {
      httpParams = httpParams.set('phone', normalizeTogoPhone(params.phone));
    }
    if (params.cardId?.trim()) {
      httpParams = httpParams.set('cardId', params.cardId.trim());
    }
    const headers = this.buildAuthHeaders();
    const response = await firstValueFrom(
      this.http.get<ApiResponse<AgencyLookupResult>>(
        `${environment.apiUrl}/api/v1/clients/agency-lookup`,
        { headers, params: httpParams }
      )
    );
    if (!response?.data) {
      return {
        outcome: 'NOT_FOUND',
        message: "Aucun client trouvé avec ce numéro exact dans l'agence.",
      };
    }
    return response.data;
  }

  private async persistToLocalCache(rules: ClientValidationRules): Promise<void> {
    try {
      await this.dbService.execute(
        `INSERT INTO client_validation_rules_cache (id, rulesJson, syncedAt)
         VALUES (1, ?, ?)
         ON CONFLICT(id) DO UPDATE SET rulesJson = excluded.rulesJson, syncedAt = excluded.syncedAt`,
        [JSON.stringify(rules), new Date().toISOString()]
      );
    } catch (error) {
      await this.log.log(
        `[ClientValidationRulesService] Sauvegarde cache SQLite ignorée: ${
          error instanceof Error ? error.message : String(error)
        }`
      );
    }
  }

  private mergeWithDefaults(partial: Partial<ClientValidationRules>): ClientValidationRules {
    return {
      ...DEFAULT_CLIENT_VALIDATION_RULES,
      ...partial,
      allowedPhonePrefixes:
        partial.allowedPhonePrefixes?.length
          ? partial.allowedPhonePrefixes
          : DEFAULT_CLIENT_VALIDATION_RULES.allowedPhonePrefixes,
      forbiddenGenericPhones:
        partial.forbiddenGenericPhones ?? DEFAULT_CLIENT_VALIDATION_RULES.forbiddenGenericPhones,
      forbiddenGenericCardIds:
        partial.forbiddenGenericCardIds ?? DEFAULT_CLIENT_VALIDATION_RULES.forbiddenGenericCardIds,
      idCardTypes:
        partial.idCardTypes?.length
          ? partial.idCardTypes
          : DEFAULT_CLIENT_VALIDATION_RULES.idCardTypes,
    };
  }

  private buildAuthHeaders(): HttpHeaders {
    const token = this.authService.currentUser?.accessToken;
    return token ? new HttpHeaders({ Authorization: `Bearer ${token}` }) : new HttpHeaders();
  }
}
