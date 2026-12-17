import {
  AfterViewChecked,
  Component,
  ElementRef,
  EventEmitter,
  Input,
  OnChanges,
  Output,
  SimpleChanges,
  ViewChild,
} from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ChatMessage } from '../../models/ai-chat.models';
import { MarkdownPipe } from '../../utils/markdown.pipe';
import { DataResultComponent } from '../data-result/data-result.component';

/** Marge sous laquelle on considère que l'utilisateur suit la fin de la discussion. */
const BOTTOM_THRESHOLD_PX = 80;

@Component({
  selector: 'app-chat-message-list',
  templateUrl: './chat-message-list.component.html',
  styleUrls: ['./chat-message-list.component.scss'],
  standalone: true,
  imports: [MatIconModule, MatProgressSpinnerModule, MarkdownPipe, DataResultComponent],
})
export class ChatMessageListComponent implements OnChanges, AfterViewChecked {
  @Input() messages: ChatMessage[] = [];
  @Input() sending = false;
  @Input() statusLabel = '';
  @Input() showSql = false;

  @Output() suggestionSelected = new EventEmitter<string>();

  @ViewChild('messageList', { static: true }) messageList?: ElementRef<HTMLElement>;

  readonly examples = [
    { module: 'Recouvrement', question: 'Quels clients ont plus de 15 jours de retard ?' },
    { module: 'Ventes à crédit', question: "Quel est le chiffre d'affaires crédit de la semaine ?" },
    { module: 'Tontine', question: 'Combien de membres compte la session de tontine en cours ?' },
    { module: 'Aide', question: 'Comment enregistrer une mise sur un crédit ?' },
  ];

  atBottom = true;
  copiedIndex: number | null = null;
  private shouldScrollToBottom = false;

  ngOnChanges(changes: SimpleChanges): void {
    const messages = changes['messages'];
    if (messages) {
      const previous = (messages.previousValue as ChatMessage[] | undefined) ?? [];
      // Nouvelle question ou autre discussion : on rejoint la fin. Sinon on respecte la lecture.
      if (!previous.length || previous[0] !== this.messages[0] || this.messages.length > previous.length) {
        this.atBottom = true;
      }
    }
    if (messages || changes['sending'] || changes['statusLabel']) {
      this.shouldScrollToBottom = this.atBottom;
    }
  }

  ngAfterViewChecked(): void {
    if (this.shouldScrollToBottom) {
      this.shouldScrollToBottom = false;
      this.scrollToBottom();
    }
  }

  onScroll(): void {
    const el = this.messageList?.nativeElement;
    if (el) {
      this.atBottom = el.scrollHeight - el.scrollTop - el.clientHeight < BOTTOM_THRESHOLD_PX;
    }
  }

  jumpToBottom(): void {
    this.atBottom = true;
    this.scrollToBottom();
  }

  isUser(role: string): boolean {
    return role === 'user' || role === 'USER';
  }

  getPreviewColumns(message: ChatMessage): string[] {
    if (message.metadata?.columns?.length) {
      return message.metadata.columns;
    }
    const first = message.metadata?.preview?.[0];
    return first ? Object.keys(first) : [];
  }

  /** Question qui a produit (ou devait produire) la réponse à cet emplacement. */
  questionFor(index: number): string | null {
    for (let i = index; i >= 0; i--) {
      if (this.isUser(this.messages[i].role)) {
        return this.messages[i].content;
      }
    }
    return null;
  }

  retry(index: number): void {
    const question = this.questionFor(index);
    if (question && !this.sending) {
      this.suggestionSelected.emit(question);
    }
  }

  copy(message: ChatMessage, index: number): void {
    navigator.clipboard
      ?.writeText(message.content)
      .then(() => {
        this.copiedIndex = index;
        setTimeout(() => (this.copiedIndex = null), 2000);
      })
      // Copie refusée par le navigateur : le bouton reste inchangé.
      .catch(() => (this.copiedIndex = null));
  }

  onSuggestion(text: string): void {
    this.suggestionSelected.emit(text);
  }

  private scrollToBottom(): void {
    const el = this.messageList?.nativeElement;
    if (el) {
      el.scrollTop = el.scrollHeight;
    }
  }
}
