import { Component, EventEmitter, Input, Output } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { ConversationSummary } from '../../models/ai-chat.models';
import { ConversationGroup, groupConversations } from '../../utils/group-conversations';

@Component({
  selector: 'app-conversation-sidebar',
  templateUrl: './conversation-sidebar.component.html',
  styleUrls: ['./conversation-sidebar.component.scss'],
  standalone: true,
  imports: [MatIconModule, MatProgressSpinnerModule],
})
export class ConversationSidebarComponent {
  @Input() conversations: ConversationSummary[] = [];
  @Input() activeId: string | null = null;
  @Input() loading = false;

  @Output() selectConversation = new EventEmitter<string>();
  @Output() newConversation = new EventEmitter<void>();
  @Output() deleteConversation = new EventEmitter<string>();

  search = '';

  get groups(): ConversationGroup[] {
    return groupConversations(this.conversations, this.search);
  }

  onSelect(id: string): void {
    this.selectConversation.emit(id);
  }

  onNew(): void {
    this.newConversation.emit();
  }

  onDelete(id: string): void {
    this.deleteConversation.emit(id);
  }

  formatDate(value: string): string {
    return value
      ? new Date(value).toLocaleDateString('fr-FR', {
          day: '2-digit',
          month: 'short',
          hour: '2-digit',
          minute: '2-digit',
        })
      : '';
  }
}
