import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IonButton, IonItem, IonSelect, IonSelectOption } from '@ionic/angular';
import { PackSlot } from '../member-packs';

/** Articles retenus d'un pack et bouton « Personnaliser » ; rien sans poste à plusieurs articles. */
@Component({
  selector: 'app-pack-choices',
  standalone: true,
  imports: [CommonModule, FormsModule, IonButton, IonItem, IonSelect, IonSelectOption],
  template: `
    <div *ngIf="slots.length" data-testid="e2e-pack-choices">
      <ng-container *ngIf="!open">
        <p *ngFor="let slot of slots">{{ slot.slotLabel }} : <strong>{{ articleName(slot) }}</strong></p>
        <ion-button *ngIf="editable" type="button" size="small" fill="outline" (click)="start()"
          data-testid="e2e-pack-customize">Personnaliser</ion-button>
      </ng-container>
      <ng-container *ngIf="open">
        <ion-item *ngFor="let slot of slots" lines="none">
          <ion-select [label]="slot.slotLabel" interface="action-sheet" [(ngModel)]="draft[slot.packItemUid]"
            [attr.data-testid]="'e2e-pack-slot-' + slot.packItemServerId">
            <ion-select-option *ngFor="let variant of slot.variants" [value]="variant.articleUid">
              {{ variant.articleName }}
            </ion-select-option>
          </ion-select>
        </ion-item>
        <ion-button type="button" size="small" fill="clear" (click)="open = false">Annuler</ion-button>
        <ion-button type="button" size="small" (click)="confirm()" data-testid="e2e-pack-customize-save">Enregistrer</ion-button>
      </ng-container>
    </div>
  `
})
export class PackChoicesComponent {
  @Input() slots: PackSlot[] = [];
  @Input() editable = true;
  /** Article choisi par poste (uid du poste → uid de l'article). */
  @Output() chosen = new EventEmitter<Record<string, string>>();

  open = false;
  draft: Record<string, string> = {};

  start(): void {
    this.draft = {};
    this.slots.forEach(slot => this.draft[slot.packItemUid] = slot.articleUid);
    this.open = true;
  }

  confirm(): void {
    this.open = false;
    this.chosen.emit({ ...this.draft });
  }

  articleName(slot: PackSlot): string {
    return slot.variants.find(v => v.articleUid === slot.articleUid)?.articleName ?? '';
  }
}
