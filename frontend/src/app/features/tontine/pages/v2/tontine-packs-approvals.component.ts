import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontinePackChange, TontinePackSubstitution, TontinePackV2Service } from '../../services/tontine-pack-v2.service';

/** File des changements de pack et des substitutions à décider. */
@Component({
  selector: 'app-tontine-packs-approvals',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, RouterLink, ElyPageHeaderComponent],
  template: `
    <div class="tontine-page" data-testid="e2e-tontine-packs-approvals">
      <ely-page-header surtitle="TONTINE · PACKS" title="Validations packs"
        subtitle="Changements de pack et substitutions d'articles en attente." icon="rule" />

      <section class="tontine-card">
        <h3>Changements de pack</h3>
        @for (c of changes(); track c.id) {
          <p>
            <a [routerLink]="['/tontine/members', c.tontineMemberId]">{{ c.memberName || 'Membre #' + c.tontineMemberId }}</a>
            · {{ c.oldPackName || 'Libre' }} → {{ c.newPackName || 'Libre' }}
            · demandé par {{ c.requestedBy }} · {{ c.reason }}
            <button type="button" class="tontine-btn tontine-btn--primary" (click)="decideChange(c.id, true)">Accepter</button>
            <button type="button" class="tontine-btn tontine-btn--danger" (click)="decideChange(c.id, false)">Refuser</button>
          </p>
        } @empty { <p>Aucun changement à valider.</p> }
      </section>

      <section class="tontine-card">
        <h3>Substitutions</h3>
        @for (s of substitutions(); track s.id) {
          <p>
            {{ s.memberName || 'Livraison #' + s.deliveryId }} · {{ s.originalArticleName || 'Article #' + s.originalArticleId }} → {{ s.replacementArticleName || 'Article #' + s.replacementArticleId }}
            × {{ s.quantity }} · {{ s.reason }} · {{ s.requestedBy }}
            <button type="button" class="tontine-btn tontine-btn--primary" (click)="decideSubstitution(s.id, true)">Accepter</button>
            <button type="button" class="tontine-btn tontine-btn--danger" (click)="decideSubstitution(s.id, false)">Refuser</button>
          </p>
        } @empty { <p>Aucune substitution à valider.</p> }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontinePacksApprovalsComponent implements OnInit {
  private readonly service = inject(TontinePackV2Service);
  private readonly alerts = inject(AlertService);

  readonly changes = signal<TontinePackChange[]>([]);
  readonly substitutions = signal<TontinePackSubstitution[]>([]);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.service.pendingChanges().subscribe({
      next: (list) => this.changes.set(list),
      error: () => this.alerts.showError('Impossible de charger les changements de pack.'),
    });
    this.service.pendingSubstitutions().subscribe({
      next: (list) => this.substitutions.set(list),
      error: () => this.alerts.showError('Impossible de charger les substitutions.'),
    });
  }

  decideChange(id: number, approve: boolean): void {
    this.service.decideChange(id, approve).subscribe({
      next: () => this.load(),
      error: (err) => this.alerts.showError(err?.error?.message || 'Décision refusée par le serveur.'),
    });
  }

  decideSubstitution(id: number, approve: boolean): void {
    this.service.decideSubstitution(id, approve).subscribe({
      next: () => this.load(),
      error: (err) => this.alerts.showError(err?.error?.message || 'Décision refusée par le serveur.'),
    });
  }
}
