import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { RouterModule } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { NgxPermissionsModule } from 'ngx-permissions';
import { finalize, Subject, takeUntil } from 'rxjs';
import { AlertService } from '@shared/service/alert.service';
import { AiPermissions } from '@shared/constants/ai-permission.constant';
import { AiAdminStatsComponent } from '../../components/ai-admin-stats/ai-admin-stats.component';
import { AiProvidersAdminComponent } from '../../components/ai-providers-admin/ai-providers-admin.component';
import { ChatInputComponent } from '../../components/chat-input/chat-input.component';
import { ChatMessageListComponent } from '../../components/chat-message-list/chat-message-list.component';
import { ConversationSidebarComponent } from '../../components/conversation-sidebar/conversation-sidebar.component';
import { AiChatService } from '../../services/ai-chat.service';
import {
  AiChatResponse,
  AiStreamEvent,
  ChatMessage,
  ConversationSummary,
} from '../../models/ai-chat.models';

const STATUS_LABELS: Record<string, string> = {
  CLASSIFYING: 'Analyse de votre question…',
  THINKING: 'Réflexion en cours…',
  QUERYING_DATA: 'Interrogation des données…',
  SEARCHING_GUIDE: 'Recherche dans le guide utilisateur…',
  FORMATTING: 'Rédaction de la réponse…',
};

@Component({
  selector: 'app-ai-chat-page',
  templateUrl: './ai-chat-page.component.html',
  styleUrls: ['./ai-chat-page.component.scss'],
  standalone: true,
  imports: [
    CommonModule,
    RouterModule,
    MatIconModule,
    MatProgressSpinnerModule,
    NgxPermissionsModule,
    ConversationSidebarComponent,
    ChatMessageListComponent,
    ChatInputComponent,
    AiAdminStatsComponent,
    AiProvidersAdminComponent,
  ],
})
export class AiChatPageComponent implements OnInit, OnDestroy {
  conversations: ConversationSummary[] = [];
  messages: ChatMessage[] = [];
  domains: string[] = [];
  activeConversationId: string | null = null;
  loadingSessions = false;
  loadingMessages = false;
  sending = false;
  streamingEnabled = true;
  statusBanner = '';
  showSql = false;
  providerLabel = '';
  activeTab: 'chat' | 'stats' | 'providers' = 'chat';
  readonly aiPermissions = AiPermissions;
  readonly adminProviderPermissions = ['ROLE_ADMIN', 'ROLE_SUPER_ADMIN'];

  private readonly destroy$ = new Subject<void>();
  private activeAbortController: AbortController | null = null;

  constructor(
    private readonly aiChatService: AiChatService,
    private readonly alertService: AlertService
  ) {}

  ngOnInit(): void {
    this.loadSessions();
    this.loadDomains();
    this.loadHealth();
  }

  ngOnDestroy(): void {
    this.activeAbortController?.abort();
    this.destroy$.next();
    this.destroy$.complete();
  }

  loadSessions(selectLatest = false): void {
    this.loadingSessions = true;
    this.aiChatService
      .listConversations()
      .pipe(
        takeUntil(this.destroy$),
        finalize(() => (this.loadingSessions = false))
      )
      .subscribe({
        next: (sessions) => {
          this.conversations = sessions;
          if (selectLatest && sessions.length > 0) {
            this.selectConversation(sessions[0].id);
          }
        },
        error: (err) => this.handleError('Impossible de charger les discussions', err),
      });
  }

  loadDomains(): void {
    this.aiChatService
      .getDomains()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (domains) => (this.domains = domains),
        error: () => (this.domains = []),
      });
  }

  loadHealth(): void {
    this.aiChatService
      .getHealth()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (health) => {
          this.providerLabel = `${health.provider} · ${health.model}`;
          this.showSql = Boolean(health.exposeSql);
          this.streamingEnabled = health.streamingEnabled !== false;
        },
        error: () => (this.providerLabel = ''),
      });
  }

  onNewConversation(): void {
    this.aiChatService
      .createConversation()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (session) => {
          this.conversations = [session, ...this.conversations];
          this.activeConversationId = session.id;
          this.messages = [];
        },
        error: (err) => this.handleError('Impossible de créer une discussion', err),
      });
  }

  selectConversation(id: string): void {
    if (this.activeConversationId === id && this.messages.length > 0) {
      return;
    }
    this.activeConversationId = id;
    this.loadingMessages = true;
    this.aiChatService
      .getConversation(id)
      .pipe(
        takeUntil(this.destroy$),
        finalize(() => (this.loadingMessages = false))
      )
      .subscribe({
        next: (detail) => {
          this.messages = detail.messages ?? [];
        },
        error: (err) => this.handleError('Impossible de charger la discussion', err),
      });
  }

  onDeleteConversation(id: string): void {
    this.alertService
      .showConfirmation('Supprimer la discussion', 'Cette action est irréversible.', 'Supprimer', 'Annuler')
      .then((confirmed) => {
        if (!confirmed) {
          return;
        }
        this.aiChatService
          .deleteConversation(id)
          .pipe(takeUntil(this.destroy$))
          .subscribe({
            next: () => {
              this.conversations = this.conversations.filter((c) => c.id !== id);
              if (this.activeConversationId === id) {
                this.activeConversationId = null;
                this.messages = [];
              }
            },
            error: (err) => this.handleError('Suppression impossible', err),
          });
      });
  }

  onSendMessage(text: string): void {
    if (!this.activeConversationId) {
      this.aiChatService
        .createConversation()
        .pipe(takeUntil(this.destroy$))
        .subscribe({
          next: (session) => {
            this.conversations = [session, ...this.conversations];
            this.activeConversationId = session.id;
            this.messages = [];
            this.sendToConversation(session.id, text);
          },
          error: (err) => this.handleError('Impossible de démarrer la discussion', err),
        });
      return;
    }
    this.sendToConversation(this.activeConversationId, text);
  }

  onStopGeneration(): void {
    this.activeAbortController?.abort();
    this.activeAbortController = null;
    this.sending = false;
    this.statusBanner = '';
  }

  onSuggestionSelected(text: string): void {
    this.onSendMessage(text);
  }

  private sendToConversation(conversationId: string, text: string): void {
    const userMessage: ChatMessage = { role: 'user', content: text };
    this.messages = [...this.messages, userMessage];
    this.sending = true;
    this.statusBanner = STATUS_LABELS['CLASSIFYING'];

    if (!this.streamingEnabled) {
      this.aiChatService
        .sendMessage(conversationId, text)
        .pipe(
          takeUntil(this.destroy$),
          finalize(() => {
            this.sending = false;
            this.statusBanner = '';
          })
        )
        .subscribe({
          next: (response) => {
            this.appendAssistantMessage(response);
            this.refreshSessionList(conversationId);
          },
          error: (err) => {
            userMessage.error = true;
            this.messages = [...this.messages];
            this.handleError("Erreur lors de l'envoi", err);
          },
        });
      return;
    }

    const draft: ChatMessage = {
      role: 'assistant',
      content: '',
      streaming: true,
      metadata: {},
    };
    this.messages = [...this.messages, draft];
    this.activeAbortController = new AbortController();

    this.aiChatService
      .sendMessageStream(conversationId, text, this.activeAbortController.signal)
      .pipe(
        takeUntil(this.destroy$),
        finalize(() => {
          draft.streaming = false;
          this.sending = false;
          this.statusBanner = '';
          this.activeAbortController = null;
          this.messages = [...this.messages];
        })
      )
      .subscribe({
        next: (event: AiStreamEvent) => {
          switch (event.type) {
            case 'status':
              this.statusBanner = STATUS_LABELS[event.step] ?? 'Traitement en cours…';
              break;
            case 'data':
              draft.intent = 'DATA';
              draft.metadata = {
                ...draft.metadata,
                rowCount: event.rowCount,
                columns: event.columns,
                preview: event.preview,
                sql: event.sql,
              };
              break;
            case 'sources':
              draft.intent = draft.intent || 'HOW_TO';
              draft.metadata = { ...draft.metadata, sources: event.sources };
              break;
            case 'token':
              draft.content += event.text;
              break;
            case 'done':
              draft.intent = event.response.intent;
              if (!draft.content && event.response.reply) {
                draft.content = event.response.reply;
              }
              draft.metadata = {
                rowCount: event.response.rowCount,
                columns: event.response.columns,
                preview: event.response.preview,
                sources: event.response.sources,
                suggestions: event.response.suggestions,
                sql: event.response.sql,
              };
              this.refreshSessionList(conversationId);
              break;
            case 'error':
              draft.error = true;
              draft.content = draft.content || event.message;
              this.alertService.showError(event.message, 'Elykia IA');
              break;
          }
          this.messages = [...this.messages];
        },
        error: (err) => {
          if (!draft.content) {
            this.messages = this.messages.filter((m) => m !== draft);
          } else {
            draft.error = true;
          }
          userMessage.error = true;
          this.messages = [...this.messages];
          this.handleError("Erreur lors de l'envoi", err);
        },
      });
  }

  private appendAssistantMessage(response: AiChatResponse): void {
    const assistantMessage: ChatMessage = {
      role: 'assistant',
      content: response.reply,
      intent: response.intent,
      metadata: {
        rowCount: response.rowCount,
        columns: response.columns,
        preview: response.preview,
        sources: response.sources,
        suggestions: response.suggestions,
        sql: response.sql,
      },
    };
    this.messages = [...this.messages, assistantMessage];
  }

  private refreshSessionList(conversationId: string): void {
    this.aiChatService
      .listConversations()
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (sessions) => {
          this.conversations = sessions;
          this.activeConversationId = conversationId;
        },
      });
  }

  private handleError(title: string, err: unknown): void {
    const message =
      (err as { error?: { message?: string }; message?: string })?.error?.message ||
      (err as { message?: string })?.message ||
      'Une erreur est survenue. Réessayez plus tard.';
    this.alertService.showError(message, title);
  }
}
