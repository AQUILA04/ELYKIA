import { LoggerService } from '../services/logger.service';

/**
 * Traces du parcours commande / livraison tontine, écrites dans le journal de l'application
 * (Documents/elykia/app_logs.txt) : `grep TONTINE` donne le déroulé de ce que l'utilisateur a fait.
 * Aucune donnée personnelle (nom, téléphone) : identifiants techniques, statuts, montants, durées.
 * Une trace ne doit jamais faire échouer l'opération qu'elle décrit.
 */
export const TONTINE_LOG_TAG = '[TONTINE]';
const MAX_DETAILS_LENGTH = 700;

type FlowLogger = Pick<LoggerService, 'trace' | 'error'> | null | undefined;

function stringify(details?: Record<string, unknown>): string {
  if (!details) {
    return '';
  }
  try {
    const text = JSON.stringify(details);
    return ' ' + (text.length > MAX_DETAILS_LENGTH ? text.slice(0, MAX_DETAILS_LENGTH) + '…' : text);
  } catch {
    return ' (détails illisibles)';
  }
}

export function tontineLog(logger: FlowLogger, step: string, details?: Record<string, unknown>): void {
  try {
    if (logger && typeof logger.trace === 'function') {
      logger.trace(`${TONTINE_LOG_TAG} ${step}${stringify(details)}`);
    }
  } catch {
    // jamais bloquant
  }
}

export function tontineLogError(
  logger: FlowLogger,
  step: string,
  error: unknown,
  details?: Record<string, unknown>
): void {
  try {
    if (logger && typeof logger.error === 'function') {
      void logger.error(`${TONTINE_LOG_TAG} ${step}${stringify(details)}`, error);
    }
  } catch {
    // jamais bloquant
  }
}
