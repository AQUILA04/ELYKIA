import { SyncEngineService } from './sync-engine.service';

/** Le runtime v2 est le seul chemin d'écriture. Absence du moteur = refus, jamais de repli v1. */
export function requireSyncEngine(engine?: SyncEngineService | null): SyncEngineService {
  if (!engine) {
    throw new Error('Le moteur de synchronisation v2 est obligatoire. Mettez à jour l’application.');
  }
  return engine;
}
