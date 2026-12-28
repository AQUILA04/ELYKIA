import { Injectable } from '@angular/core';
import { DatabaseService } from './database.service';
import { ParameterService } from './parameter.service';

export type FieldActivity = 'CREDIT' | 'TONTINE';

/**
 * Garde-fous terrain L3 : distribution directe fermée par paramètre,
 * dossier INACTIVE consultable sans nouvelle opération hors ligne.
 */
@Injectable({
  providedIn: 'root'
})
export class FieldOperationGuardService {
  static readonly DISTRIBUTION_ORDER_ONLY = 'SALE_DISTRIBUTION_ORDER_ONLY';

  constructor(
    private readonly parameters: ParameterService,
    private readonly database: DatabaseService
  ) {}

  async isDistributionOrderOnly(): Promise<boolean> {
    return this.parameters.isEnabled(FieldOperationGuardService.DISTRIBUTION_ORDER_ONLY);
  }

  async assertDirectDistributionAllowed(): Promise<void> {
    if (await this.isDistributionOrderOnly()) {
      throw new Error('La distribution directe est désactivée : créez une commande pour ce client puis livrez-la.');
    }
  }

  async assertClientWritable(clientId: string, activity: FieldActivity): Promise<void> {
    if (!clientId) {
      throw new Error('Client obligatoire pour cette opération.');
    }
    await this.database.ensureReady();
    const result = await this.database.query(
      `SELECT creditAssignmentStatus, tontineAssignmentStatus FROM clients WHERE id = ? LIMIT 1`,
      [clientId]
    );
    const row = result?.values?.[0] as
      | { creditAssignmentStatus?: string; tontineAssignmentStatus?: string }
      | undefined;
    if (!row) {
      throw new Error('Client introuvable sur le téléphone. Synchronisez avant d’enregistrer une opération.');
    }
    const status = activity === 'TONTINE'
      ? row?.tontineAssignmentStatus
      : row?.creditAssignmentStatus;
    if (status && status.toUpperCase() === 'INACTIVE') {
      throw new Error(
        'Ce dossier est en consultation seule. Aucune nouvelle opération n’est possible tant que le gestionnaire n’a pas réactivé l’affectation.'
      );
    }
  }
}
