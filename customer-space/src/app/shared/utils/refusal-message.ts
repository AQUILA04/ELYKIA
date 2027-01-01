import { HttpErrorResponse } from '@angular/common/http';

/** Message du serveur quand il refuse (compte en attente…) ; vide pour une panne réseau ou serveur. */
export function refusalMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse && error.status >= 400 && error.status < 500) {
    return (error.error as { message?: string } | null)?.message ?? '';
  }
  return '';
}
