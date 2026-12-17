import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom, Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '@env/environment';
import { TokenStorageService } from '@shared/service/token-storage.service';
import {
  AiChatResponse,
  AiHealthStatus,
  AiStreamEvent,
  ApiResponse,
  ConversationDetail,
  ConversationSummary,
  GuideSource,
} from '../models/ai-chat.models';
import {
  AiAdminStats,
  AiProviderConfig,
  AiProviderConfigUpdateRequest,
} from '../models/ai-admin.models';

@Injectable({
  providedIn: 'root',
})
export class AiChatService {
  private readonly apiUrl = `${environment.apiUrl}/api/v1/ai`;

  constructor(
    private readonly http: HttpClient,
    private readonly tokenStorage: TokenStorageService
  ) {}

  listConversations(): Observable<ConversationSummary[]> {
    return this.http
      .get<ApiResponse<ConversationSummary[]>>(`${this.apiUrl}/conversations`)
      .pipe(map((response) => response.data ?? []));
  }

  getConversation(id: string): Observable<ConversationDetail> {
    return this.http
      .get<ApiResponse<ConversationDetail>>(`${this.apiUrl}/conversations/${id}`)
      .pipe(map((response) => response.data));
  }

  createConversation(): Observable<ConversationSummary> {
    return this.http
      .post<ApiResponse<ConversationSummary>>(`${this.apiUrl}/conversations`, {})
      .pipe(map((response) => response.data));
  }

  deleteConversation(id: string): Observable<void> {
    return this.http
      .delete<ApiResponse<null>>(`${this.apiUrl}/conversations/${id}`)
      .pipe(map(() => undefined));
  }

  sendMessage(conversationId: string, message: string): Observable<AiChatResponse> {
    return this.http
      .post<ApiResponse<AiChatResponse>>(`${this.apiUrl}/chat`, { conversationId, message })
      .pipe(map((response) => response.data));
  }

  sendMessageStream(conversationId: string, message: string, signal?: AbortSignal): Observable<AiStreamEvent> {
    return new Observable<AiStreamEvent>((observer) => {
      const post = () => {
        const token = this.tokenStorage.getToken();
        const headers: Record<string, string> = {
          'Content-Type': 'application/json',
          Accept: 'text/event-stream',
        };
        if (token) {
          headers['Authorization'] = `Bearer ${token}`;
        }
        return fetch(`${this.apiUrl}/chat/stream`, {
          method: 'POST',
          headers,
          body: JSON.stringify({ conversationId, message }),
          signal,
        });
      };

      post()
        .then(async (first) => {
          let response = first;
          if (response.status === 401) {
            // fetch contourne l'intercepteur : un appel HttpClient rafraîchit la session, puis on rejoue.
            await firstValueFrom(this.getHealth());
            response = await post();
          }
          if (!response.ok || !response.body) {
            let errMsg = `Erreur serveur (${response.status})`;
            try {
              const body = await response.json();
              if (body?.message) {
                errMsg = body.message;
              }
            } catch {
              // ignore non-JSON error body
            }
            observer.error(new Error(errMsg));
            return;
          }

          const reader = response.body.getReader();
          const decoder = new TextDecoder('utf-8');
          let buffer = '';
          let currentEvent = 'message';
          let currentData: string[] = [];

          const flushEvent = () => {
            if (currentData.length === 0) {
              return;
            }
            const raw = currentData.join('\n').trim();
            currentData = [];
            if (!raw) {
              return;
            }
            try {
              const parsed = JSON.parse(raw);
              switch (currentEvent) {
                case 'status':
                  observer.next({ type: 'status', step: String(parsed.step ?? '') });
                  break;
                case 'data':
                  observer.next({
                    type: 'data',
                    rowCount: Number(parsed.rowCount ?? 0),
                    columns: Array.isArray(parsed.columns) ? parsed.columns : [],
                    preview: Array.isArray(parsed.preview) ? parsed.preview : [],
                    sql: parsed.sql,
                  });
                  break;
                case 'sources':
                  observer.next({ type: 'sources', sources: (parsed as GuideSource[]) ?? [] });
                  break;
                case 'token':
                  observer.next({ type: 'token', text: String(parsed.text ?? '') });
                  break;
                case 'done':
                  observer.next({ type: 'done', response: parsed as AiChatResponse });
                  break;
                case 'error':
                  observer.next({ type: 'error', message: String(parsed.message ?? 'Erreur IA') });
                  break;
              }
            } catch {
              // ignore malformed chunk
            }
            currentEvent = 'message';
          };

          while (true) {
            const { value, done } = await reader.read();
            if (done) {
              flushEvent();
              observer.complete();
              break;
            }
            buffer += decoder.decode(value, { stream: true });
            const lines = buffer.split(/\r?\n/);
            buffer = lines.pop() ?? '';
            for (const line of lines) {
              if (line === '') {
                flushEvent();
              } else if (line.startsWith('event:')) {
                currentEvent = line.slice(6).trim();
              } else if (line.startsWith('data:')) {
                currentData.push(line.slice(5).trimStart());
              }
            }
          }
        })
        .catch((err) => {
          if (err?.name === 'AbortError') {
            observer.complete();
          } else {
            observer.error(err);
          }
        });
    });
  }

  getHealth(): Observable<AiHealthStatus> {
    return this.http
      .get<ApiResponse<AiHealthStatus>>(`${this.apiUrl}/health`)
      .pipe(map((response) => response.data));
  }

  getDomains(): Observable<string[]> {
    return this.http
      .get<ApiResponse<string[]>>(`${this.apiUrl}/schema/domains`)
      .pipe(map((response) => response.data ?? []));
  }

  getAdminStats(days = 30): Observable<AiAdminStats> {
    return this.http
      .get<ApiResponse<AiAdminStats>>(`${this.apiUrl}/admin/stats`, { params: { days: String(days) } })
      .pipe(map((response) => response.data));
  }

  listProviders(): Observable<AiProviderConfig[]> {
    return this.http
      .get<ApiResponse<AiProviderConfig[]>>(`${this.apiUrl}/admin/providers`)
      .pipe(map((response) => response.data ?? []));
  }

  updateProvider(provider: string, payload: AiProviderConfigUpdateRequest): Observable<AiProviderConfig> {
    return this.http
      .put<ApiResponse<AiProviderConfig>>(`${this.apiUrl}/admin/providers/${encodeURIComponent(provider)}`, payload)
      .pipe(map((response) => response.data));
  }

  activateProvider(provider: string): Observable<AiProviderConfig> {
    return this.http
      .post<ApiResponse<AiProviderConfig>>(`${this.apiUrl}/admin/providers/${encodeURIComponent(provider)}/activate`, {})
      .pipe(map((response) => response.data));
  }
}
