import { Component, ElementRef, EventEmitter, Input, Output, ViewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-chat-input',
  templateUrl: './chat-input.component.html',
  styleUrls: ['./chat-input.component.scss'],
  standalone: true,
  imports: [FormsModule, MatIconModule],
})
export class ChatInputComponent {
  @Input() disabled = false;
  @Input() streaming = false;

  @Output() send = new EventEmitter<string>();
  @Output() stop = new EventEmitter<void>();

  @ViewChild('box') box?: ElementRef<HTMLTextAreaElement>;

  message = '';

  onSubmit(): void {
    const text = this.message.trim();
    if (!text || this.disabled) {
      return;
    }
    this.send.emit(text);
    this.message = '';
    if (this.box) {
      this.box.nativeElement.style.height = '';
    }
  }

  onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      this.onSubmit();
    }
  }

  /** La saisie grandit avec le texte, jusqu'à la hauteur maximale fixée en CSS. */
  resize(): void {
    const el = this.box?.nativeElement;
    if (el) {
      el.style.height = 'auto';
      el.style.height = `${el.scrollHeight}px`;
    }
  }
}
