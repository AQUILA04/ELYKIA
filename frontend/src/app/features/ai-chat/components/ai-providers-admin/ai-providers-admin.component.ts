import { CommonModule } from '@angular/common';
import { Component, EventEmitter, OnInit, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { finalize } from 'rxjs';
import { AlertService } from '@shared/service/alert.service';
import { AiProviderConfig, AiProviderConfigUpdateRequest } from '../../models/ai-admin.models';
import { AiChatService } from '../../services/ai-chat.service';

interface ProviderDraft extends AiProviderConfig {
  newApiKey: string;
  clearApiKey: boolean;
  saving: boolean;
  activating: boolean;
}

@Component({
  selector: 'app-ai-providers-admin',
  templateUrl: './ai-providers-admin.component.html',
  styleUrls: ['./ai-providers-admin.component.scss'],
  standalone: true,
  imports: [CommonModule, FormsModule, MatIconModule, MatProgressSpinnerModule],
})
export class AiProvidersAdminComponent implements OnInit {
  @Output() providerActivated = new EventEmitter<void>();

  providers: ProviderDraft[] = [];
  loading = false;

  constructor(
    private readonly aiChatService: AiChatService,
    private readonly alertService: AlertService
  ) {}

  ngOnInit(): void {
    this.loadProviders();
  }

  loadProviders(): void {
    this.loading = true;
    this.aiChatService
      .listProviders()
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: (items) => {
          this.providers = items.map((item) => ({
            ...item,
            newApiKey: '',
            clearApiKey: false,
            saving: false,
            activating: false,
          }));
        },
        error: () => {
          this.alertService.showError('Impossible de charger les fournisseurs LLM.', 'Administration IA');
        },
      });
  }

  save(draft: ProviderDraft): void {
    if (!draft.model?.trim()) {
      this.alertService.showError('Le nom du modèle est obligatoire.', 'Validation');
      return;
    }
    draft.saving = true;
    const payload: AiProviderConfigUpdateRequest = {
      model: draft.model.trim(),
      enabled: draft.enabled,
      baseUrl: draft.baseUrl || null,
      apiKey: draft.newApiKey?.trim() || null,
      clearApiKey: draft.clearApiKey,
      projectId: draft.projectId || null,
      location: draft.location || null,
    };
    this.aiChatService
      .updateProvider(draft.provider, payload)
      .pipe(finalize(() => (draft.saving = false)))
      .subscribe({
        next: (updated) => {
          Object.assign(draft, updated, { newApiKey: '', clearApiKey: false });
          this.alertService.showSuccess(`Configuration ${updated.displayName} enregistrée.`, 'Fournisseurs LLM');
          if (updated.active) {
            this.providerActivated.emit();
          }
        },
        error: (err) => {
          const msg = err?.error?.message || 'Échec de l’enregistrement.';
          this.alertService.showError(msg, 'Fournisseurs LLM');
        },
      });
  }

  activate(draft: ProviderDraft): void {
    draft.activating = true;
    this.aiChatService
      .activateProvider(draft.provider)
      .pipe(finalize(() => (draft.activating = false)))
      .subscribe({
        next: (activated) => {
          for (const p of this.providers) {
            p.active = p.provider === activated.provider;
            if (p.active) {
              Object.assign(p, activated);
            }
          }
          this.alertService.showSuccess(
            `${activated.displayName} (${activated.model}) est maintenant actif.`,
            'Fournisseurs LLM'
          );
          this.providerActivated.emit();
        },
        error: (err) => {
          const msg = err?.error?.message || 'Impossible d’activer ce fournisseur.';
          this.alertService.showError(msg, 'Fournisseurs LLM');
        },
      });
  }

  needsApiKey(provider: string): boolean {
    return ['gemini', 'openai', 'anthropic', 'deepseek'].includes(provider);
  }

  needsBaseUrl(provider: string): boolean {
    return ['ollama', 'openai', 'anthropic'].includes(provider);
  }

  needsVertex(provider: string): boolean {
    return provider === 'gemini';
  }
}
