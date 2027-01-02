import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import { StaffContract, StaffMember } from '../../models/staff-payroll.models';
import { StaffPayrollApiService } from '../../services/staff-payroll-api.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

@Component({
  selector: 'app-my-profile',
  standalone: true,
  imports: [StatusFrPipe, CommonModule, RouterLink],
  template: `
    <section class="self-page">
      <header class="page-header">
        <div>
          <h1>Mon dossier</h1>
          <p>Identité et contrat en cours. La rémunération reste sur Ma rémunération.</p>
        </div>
        <a class="btn-ely-ghost" routerLink="/my-remuneration">Ma rémunération</a>
      </header>

      @if (member()) {
        <div class="card">
          <h2>Identité</h2>
          <dl>
            <div><dt>Nom</dt><dd>{{ member()?.fullName }}</dd></div>
            <div><dt>Matricule</dt><dd>{{ member()?.matricule }}</dd></div>
            <div><dt>Poste</dt><dd>{{ member()?.jobRoleCode }}</dd></div>
            <div><dt>Statut</dt><dd>{{ member()?.status | statusFr }}</dd></div>
            <div><dt>Téléphone</dt><dd>{{ member()?.phoneNumber || '—' }}</dd></div>
            <div><dt>E-mail</dt><dd>{{ member()?.email || '—' }}</dd></div>
          </dl>
        </div>
        <div class="card">
          <h2>Contrat</h2>
          @if (contract()) {
            <dl>
              <div><dt>Numéro</dt><dd>{{ contract()?.contractNumber }}</dd></div>
              <div><dt>Type</dt><dd>{{ contract()?.contractTypeCode }}</dd></div>
              <div><dt>Début</dt><dd>{{ contract()?.startDate }}</dd></div>
              <div><dt>Fin</dt><dd>{{ contract()?.endDate || '—' }}</dd></div>
              <div><dt>Statut</dt><dd>{{ contract()?.status | statusFr }}</dd></div>
            </dl>
          } @else {
            <p class="muted">Aucun contrat en cours n'est rattaché à votre dossier.</p>
          }
        </div>
      } @else {
        <p class="muted">Aucune fiche personnel liée à votre compte.</p>
      }
    </section>
  `,
  styles: [`
    .self-page { display: flex; flex-direction: column; gap: 1rem; padding: 1.25rem; color: var(--ely-text-primary); }
    .page-header { display: flex; justify-content: space-between; align-items: flex-start; gap: 1rem; flex-wrap: wrap; }
    .page-header h1 { margin: 0 0 0.25rem; font-size: 1.5rem; }
    .page-header p, .muted { margin: 0; color: var(--ely-text-muted); }
    .card { background: var(--ely-surface-card); border: 1px solid var(--ely-border-subtle); border-radius: var(--ely-radius-md, 0.75rem); padding: 1rem 1.25rem; }
    dl { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 0.75rem; margin: 0.75rem 0 0; }
    dt { font-size: 0.8rem; color: var(--ely-text-muted); }
    dd { margin: 0.15rem 0 0; font-weight: 600; }
    .btn-ely-ghost { border: 1px solid var(--ely-border-subtle); color: var(--ely-primary); text-decoration: none; border-radius: 0.5rem; padding: 0.4rem 0.75rem; }
  `],
})
export class MyProfileComponent implements OnInit {
  private readonly api = inject(StaffPayrollApiService);
  private readonly alert = inject(AlertService);

  readonly member = signal<StaffMember | null>(null);
  readonly contract = signal<StaffContract | null>(null);

  ngOnInit(): void {
    this.api.getMyProfile().subscribe({
      next: (res) => {
        this.member.set(res.member);
        this.contract.set(res.activeContract);
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Impossible de charger votre dossier.'),
    });
  }
}
