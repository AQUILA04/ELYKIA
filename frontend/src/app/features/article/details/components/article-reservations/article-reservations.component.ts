import { CommonModule } from '@angular/common';
import { Component, Input, OnChanges, OnDestroy, inject } from '@angular/core';
import { RouterModule } from '@angular/router';
import { Subscription } from 'rxjs';
import { ArticleReservationLine, ItemService } from '../../../service/item.service';

/** Qui détient la quantité réservée d'un article au magasin. */
@Component({
  selector: 'app-article-reservations',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './article-reservations.component.html',
  styleUrls: ['./article-reservations.component.scss']
})
export class ArticleReservationsComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) articleId!: number;

  private readonly itemService = inject(ItemService);
  private subscription?: Subscription;

  reservations: ArticleReservationLine[] = [];
  reservedTotal = 0;
  loading = true;
  failed = false;

  ngOnChanges(): void {
    this.subscription?.unsubscribe();
    this.loading = true;
    this.failed = false;
    this.subscription = this.itemService.getReservations(this.articleId).subscribe({
      next: (response) => {
        this.reservedTotal = response?.data?.reservedTotal ?? 0;
        this.reservations = response?.data?.lines ?? [];
        this.loading = false;
      },
      error: () => {
        this.reservedTotal = 0;
        this.reservations = [];
        this.loading = false;
        this.failed = true;
      }
    });
  }

  ngOnDestroy(): void {
    this.subscription?.unsubscribe();
  }

  /** Seules les ventes ont une fiche à ouvrir depuis cette liste. */
  saleLink(line: ArticleReservationLine): (string | number)[] | null {
    return line.sourceType === 'CASH_SALE' && line.sourceId ? ['/sales', line.sourceId] : null;
  }
}
