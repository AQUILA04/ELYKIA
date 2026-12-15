import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

export interface TontinePlannedDateDialogData {
  date: string | null;
  reference?: string | null;
}

@Component({
  selector: 'app-tontine-planned-date-dialog',
  templateUrl: './tontine-planned-date-dialog.component.html',
  styleUrls: ['./tontine-planned-date-dialog.component.scss'],
  standalone: false
})
export class TontinePlannedDateDialogComponent {
  date = '';
  readonly today = todayIso();

  constructor(
    private dialogRef: MatDialogRef<TontinePlannedDateDialogComponent, string | null>,
    @Inject(MAT_DIALOG_DATA) public data: TontinePlannedDateDialogData
  ) {
    const current = (data?.date || '').substring(0, 10);
    this.date = current && current >= this.today ? current : this.today;
  }

  confirm(): void {
    if (!this.date || this.date < this.today) {
      return;
    }
    this.dialogRef.close(this.date);
  }

  cancel(): void {
    this.dialogRef.close(null);
  }
}

function todayIso(): string {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}
