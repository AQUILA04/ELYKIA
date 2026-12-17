import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-chat-input',
  templateUrl: './chat-input.component.html',
  styleUrls: ['./chat-input.component.scss'],
  standalone: true,
  imports: [CommonModule, FormsModule, MatIconModule],
})
export class ChatInputComponent {
  @Input() disabled = false;
  @Input() streaming = false;
  @Input() domains: string[] = [];

  @Output() send = new EventEmitter<string>();
  @Output() stop = new EventEmitter<void>();

  message = '';

  onSubmit(): void {
    const text = this.message.trim();
    if (!text || this.disabled) {
      return;
    }
    this.send.emit(text);
    this.message = '';
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.onSubmit();
    }
  }

  useDomain(domain: string): void {
    this.message = `Question sur ${domain} : `;
  }
}
