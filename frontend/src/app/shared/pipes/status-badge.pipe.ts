import { Pipe, PipeTransform } from '@angular/core';
import { statusFr } from './status-fr.pipe';

@Pipe({
  name: 'statusBadge',
  standalone: false
})
export class StatusBadgePipe implements PipeTransform {
  transform(status: string): { label: string; badgeClass: string } {
    const badgeClasses: {[key: string]: string} = {
      'ACTIF': 'badge-success',
      'CREATED': 'badge-primary',
      'VALIDATED': 'badge-success',
      'INPROGRESS': 'badge-warning',
      'DELIVERED': 'badge-success',
      'ENDED': 'badge-dark',
      'SETTLED': 'badge-secondary',
      'STARTED': 'badge-success'
    };

    const label = statusFr(status);
    const badgeClass = badgeClasses[status] || 'badge-secondary';

    return { label, badgeClass };
  }
}
