import { Component, HostListener, Input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { columnLabel, formatCell, isNumericColumn, toCsv } from '../../utils/result-format';

@Component({
  selector: 'app-data-result',
  templateUrl: './data-result.component.html',
  styleUrls: ['./data-result.component.scss'],
  standalone: true,
  imports: [MatIconModule],
})
export class DataResultComponent {
  @Input() columns: string[] = [];
  @Input() rows: Record<string, unknown>[] = [];
  @Input() rowCount?: number;

  expanded = false;
  copied = false;

  readonly label = columnLabel;
  readonly format = formatCell;

  isNumeric(column: string): boolean {
    return isNumericColumn(column, this.rows);
  }

  get summary(): string {
    const total = this.rowCount ?? this.rows.length;
    return total > this.rows.length
      ? `Aperçu de ${this.rows.length} ligne(s) sur ${total}`
      : `${total} ligne(s)`;
  }

  copy(): void {
    const lines = [
      this.columns.map((c) => columnLabel(c)).join('\t'),
      ...this.rows.map((row) => this.columns.map((c) => formatCell(c, row[c])).join('\t')),
    ];
    navigator.clipboard
      ?.writeText(lines.join('\n'))
      .then(() => {
        this.copied = true;
        setTimeout(() => (this.copied = false), 2000);
      })
      // Copie refusée par le navigateur : le bouton reste inchangé.
      .catch(() => (this.copied = false));
  }

  exportCsv(): void {
    // BOM : les tableurs lisent alors les accents correctement.
    const blob = new Blob(['﻿', toCsv(this.columns, this.rows)], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'resultat-elykia-ia.csv';
    link.click();
    URL.revokeObjectURL(url);
  }

  @HostListener('document:keydown.escape')
  collapse(): void {
    this.expanded = false;
  }
}
