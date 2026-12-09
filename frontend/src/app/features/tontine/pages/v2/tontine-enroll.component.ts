import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ElyPageHeaderComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { TontineSessionRow, TontineV2Service, apiMessage } from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-enroll',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, RouterLink, ElyPageHeaderComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Sessions & membres"
        title="Nouvelle adhésion"
        subtitle="Un client n'a qu'un seul membre par session ; il peut adhérer à plusieurs sessions distinctes."
        icon="person_add"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn" routerLink="/tontine/members">Annuler</a>
          <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="saving()" (click)="submit()">
            Inscrire le membre
          </button>
        </div>
      </ely-page-header>

      <section class="tontine-split">
        <div class="tontine-card">
          <h2>Client et mise</h2>
          <div class="tontine-grid2">
            <label class="tontine-field">
              <span>Identifiant client</span>
              <input class="tontine-input tontine-mono" type="number" [(ngModel)]="clientId" placeholder="Ex. 1042" />
            </label>
            <label class="tontine-field">
              <span>Session</span>
              <select class="tontine-input" [(ngModel)]="sessionId">
                @for (s of sessions(); track s.id) {
                  <option [ngValue]="s.id">{{ s.name }} ({{ s.status }})</option>
                }
              </select>
            </label>
            <label class="tontine-field">
              <span>Fréquence</span>
              <select class="tontine-input" [(ngModel)]="frequency">
                <option value="DAILY">Quotidienne</option>
                <option value="WEEKLY">Hebdomadaire</option>
                <option value="MONTHLY">Mensuelle</option>
              </select>
            </label>
            <label class="tontine-field">
              <span>Mise (F CFA)</span>
              <input class="tontine-input tontine-mono" type="number" min="100" step="100" [(ngModel)]="amount" />
            </label>
          </div>
          <label class="tontine-field">
            <span>Observations (optionnel)</span>
            <input class="tontine-input" [(ngModel)]="notes" placeholder="Note conservée sur la première période de mise" />
          </label>
        </div>

        <aside class="tontine-card">
          <h2>Règles d'adhésion</h2>
          <div class="tontine-note"><span>Le client doit être rattaché à un commercial tontine actif dans l'agence.</span></div>
          <div class="tontine-note"><span>Part société V3 : une mise par mois entamé, puis une par bloc de 31 jours.</span></div>
          <div class="tontine-note"><span>La session doit être ouverte et dans ses dates effectives.</span></div>
        </aside>
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineEnrollComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly router = inject(Router);
  private readonly alerts = inject(AlertService);

  readonly sessions = signal<TontineSessionRow[]>([]);
  readonly saving = signal(false);

  clientId: number | null = null;
  sessionId: number | null = null;
  frequency = 'DAILY';
  amount = 1000;
  notes = '';

  ngOnInit(): void {
    this.api.sessions({ status: 'ACTIVE', page: 0, size: 50 }).subscribe({
      next: (page) => {
        this.sessions.set(page.content);
        if (page.content.length > 0) {
          this.sessionId = page.content[0].id;
        }
      },
    });
  }

  submit(): void {
    if (!this.clientId || this.clientId <= 0 || !this.amount || this.amount <= 0) {
      this.alerts.showWarning('Renseignez un client valide et une mise strictement positive.');
      return;
    }
    this.saving.set(true);
    this.api
      .enrollMember({
        clientId: this.clientId,
        sessionId: this.sessionId,
        frequency: this.frequency,
        amount: this.amount,
        notes: this.notes.trim() || undefined,
      })
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.alerts.showSuccess('Membre inscrit dans la session.');
          this.router.navigate(['/tontine/members']);
        },
        error: (err) => {
          this.saving.set(false);
          this.alerts.showError(apiMessage(err, "Impossible d'inscrire ce membre."));
        },
      });
  }
}
