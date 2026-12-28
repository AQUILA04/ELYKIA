import { Component, EventEmitter, Input, Output, OnInit, Optional } from '@angular/core';
import { ModalController } from '@ionic/angular';
import { CreateStockReturnPayload, StockReturnItemPayload } from '../../models/stock-return.model';
import { Article } from '../../../../models/article.model';
import { CommercialStockRepository } from '../../../../core/repositories/commercial-stock.repository';
import { AuthService } from '../../../../core/services/auth.service';

/**
 * Story 2.3 — StockReturnFormComponent (Presenter)
 * CRITICAL: This is a PRESENTER — it MUST NOT inject StockApiService or HttpClient.
 * It only emits formSubmit/formCancel; the Container (StockDashboardComponent) performs the API call.
 *
 * Differences vs StockRequestFormComponent (2.2):
 * - Endpoint: POST /api/stock-returns/create
 * - Adds optional `comment` field (requires backend StockReturn.java to have `private String comment`)
 *
 * Architecture: standalone: false — declared in StockModule.
 */
@Component({
  selector: 'app-stock-return-form',
  templateUrl: './stock-return-form.component.html',
  styleUrls: ['./stock-return-form.component.scss'],
  standalone: false
})
export class StockReturnFormComponent implements OnInit {

  /** Controlled by the Container to disable form while the request is in-flight. */
  @Input() isSubmitting = false;

  /** Emitted with the built payload when the user taps Submit. */
  @Output() formSubmit = new EventEmitter<CreateStockReturnPayload>();

  /** Emitted when the user taps Cancel / Close. */
  @Output() formCancel = new EventEmitter<void>();

  /** Dynamic list of return items the user is configuring. */
  items: StockReturnItemPayload[] = [];

  /** Optional free-text comment field (Story 2.3 — AC1). */
  comment = '';

  /** Articles loaded from the backend, used to populate the article selector. */
  availableArticles: Article[] = [];

  /* Pagination state for the infinite-scroll article loader */
  private currentPage = 0;
  private readonly pageSize = 20;
  hasMoreArticles = true;

  constructor(
    private commercialStockRepository: CommercialStockRepository,
    private authService: AuthService,
    @Optional() private modalCtrl?: ModalController
  ) {}

  ngOnInit(): void {
    this.addItem(); // Always start with one empty item row
    this.loadArticles();
  }

  /** Loads the next page of articles (supports infinite scroll). */
  loadArticles(event?: any): void {
    if (!this.hasMoreArticles) {
      if (event) event.target.complete();
      return;
    }

    void this.commercialStockRepository.findAvailableArticlesPaginated(this.authService.currentUser?.username || '', this.currentPage, this.pageSize).then((page) => {
      this.availableArticles = [...this.availableArticles, ...page.content];
      this.hasMoreArticles = page.content.length === this.pageSize;
      this.currentPage++;
      if (event) event.target.complete();
    }).catch((err) => {
      console.error('[StockReturnForm] Failed to load articles:', err);
      if (event) event.target.complete();
    });
  }

  /** Handles the searchbar input to filter articles. Resets pagination. */
  onSearch(event: any): void {
    const query = (event.detail.value as string) || '';
    this.currentPage = 0;
    this.availableArticles = [];
    this.hasMoreArticles = true;

    void this.commercialStockRepository.findAvailableArticlesPaginated(
      this.authService.currentUser?.username || '', 0, this.pageSize, { searchQuery: query }
    ).then((page) => {
      this.availableArticles = page.content;
      this.hasMoreArticles = page.content.length === this.pageSize;
      this.currentPage = 1;
    }).catch((err) => console.error('[StockReturnForm] Search failed:', err));
  }

  /** True only when all items have a selected article and quantity > 0. Comment is optional. */
  get isValid(): boolean {
    if (this.items.length === 0) return false;
    return this.items.every(item => item.article.id > 0 && item.quantity > 0);
  }

  addItem(): void {
    this.items.push({ article: { id: 0 }, quantity: 0 });
  }

  removeItem(index: number): void {
    if (this.items.length > 1) {
      this.items.splice(index, 1);
    }
  }

  onArticleChange(index: number, event: any): void {
    const value = parseInt(event.detail.value, 10);
    this.items[index].article.id = isNaN(value) ? 0 : value;
  }

  /**
   * Submit guard: double-tap prevention (Story 2.4 — AC1).
   * If isSubmitting is already true, the second call is a no-op.
   */
  onSubmit(): void {
    if (!this.isValid || this.isSubmitting) return;

    const payload: CreateStockReturnPayload = {
      items: this.items.map(item => ({ ...item })), // shallow copy to avoid mutation
      comment: this.comment.trim() || undefined    // omit if empty (optional field)
    };

    this.formSubmit.emit(payload);

    // If used directly as a modal component (without @Output wiring), dismiss with payload
    if (this.modalCtrl) {
      this.modalCtrl.dismiss(payload, 'submit');
    }
  }

  /** Resets the submitting flag — called by Container via template ref on API error (Story 2.4). */
  resetSubmitting(): void {
    this.isSubmitting = false;
  }

  onCancel(): void {
    this.formCancel.emit();
    if (this.modalCtrl) {
      this.modalCtrl.dismiss(null, 'cancel');
    }
  }
}
