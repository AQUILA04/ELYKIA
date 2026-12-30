import { Component, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { from, Observable } from 'rxjs';
import { switchMap } from 'rxjs/operators';
import { SyncError } from '../../../../models/sync.model';
import { SyncErrorService } from '../../../../core/services/sync-error.service';
import { syncEntityLabel } from '../../../../core/services/rm/rm-sync-failure';

@Component({
  selector: 'app-sync-error-detail',
  templateUrl: './sync-error-detail.page.html',
  styleUrls: ['./sync-error-detail.page.scss'],
  standalone: false
})
export class SyncErrorDetailPage implements OnInit {

  syncState$!: Observable<{ error: SyncError | null }>;
  retrying = false;
  retryMessage = '';

  constructor(
    private route: ActivatedRoute,
    private syncErrorService: SyncErrorService
  ) { }

  ngOnInit() {
    this.syncState$ = this.route.paramMap.pipe(
      switchMap(params => {
        const id = params.get('id');
        if (!id) {
          return from(Promise.resolve({ error: null as SyncError | null }));
        }
        return from(this.syncErrorService.getSyncErrorById(id).then(error => ({ error })));
      })
    );
  }

  entityLabel(entityType: string): string {
    return syncEntityLabel(entityType);
  }

  canRetry(error: SyncError): boolean {
    return error.canRetry || error.entityType === 'tontine-delivery';
  }

  async retry(error: SyncError): Promise<void> {
    this.retrying = true;
    this.retryMessage = '';
    try {
      const sent = await this.syncErrorService.retrySyncError(error.id);
      if (!sent) {
        this.retryMessage = 'L\'envoi n\'a pas abouti. L\'opération reste en attente.';
      } else if (error.entityType === 'tontine-delivery') {
        this.retryMessage = 'L\'envoi a réussi. Les collectes de ce membre sont parties avant la commande.';
      } else {
        this.retryMessage = 'L\'envoi a réussi.';
      }
    } finally {
      this.retrying = false;
    }
  }
}
