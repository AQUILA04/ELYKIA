import { ErrorHandler, Injectable, Injector } from '@angular/core';
import { MobileActivityJournalService } from './mobile-activity-journal.service';

@Injectable()
export class MobileErrorHandler implements ErrorHandler {
  constructor(private readonly injector: Injector) {}

  handleError(error: unknown): void {
    try {
      const journal = this.injector.get(MobileActivityJournalService, null);
      const message = error instanceof Error ? error.message : String(error ?? 'Unknown error');
      journal?.track('APP_ERROR', 'ERROR', {
        message: message.slice(0, 500),
      });
    } catch {
      // never fail inside global error handler
    }
    console.error(error);
  }
}
