import { Component, OnDestroy, OnInit , inject} from '@angular/core';
import { CommonModule } from '@angular/common';
import { IonicModule } from '@ionic/angular';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { Subscription } from 'rxjs';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CartService } from '../../shared/services/cart.service';
import { CustomerArticle, CustomerArticleType } from '../../shared/models/customer.model';
import { CustomerTabBarComponent } from '../../shared/layout/customer-tab-bar/customer-tab-bar.component';
import { articleDisplayName } from '../../shared/utils/article-display';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';

/** Page Catalogue — Type C. */
import { LayoutService } from '../../shared/layout/layout.service';
import { CatalogDesktopComponent } from './desktop/catalog-desktop.component';
import { IfUnitPriceDirective } from '../../shared/directives/if-unit-price.directive';
import { refusalMessage } from '../../shared/utils/refusal-message';
@Component({
  selector: 'app-catalog',
  standalone: true,
  imports: [
    CatalogDesktopComponent, CommonModule, IonicModule, RouterModule, CustomerTabBarComponent, MobileHeaderComponent, IfUnitPriceDirective],
  templateUrl: './catalog.page.html',
  styleUrls: ['./catalog.page.scss'],
})
export class CatalogPage implements OnInit, OnDestroy {
  readonly layout = inject(LayoutService);
  private readonly route = inject(ActivatedRoute);
  articles: CustomerArticle[] = [];
  topTypes: CustomerArticleType[] = [];
  selectedCategory = '';
  searchTerm = '';
  isLoading = true;
  errorMessage = '';
  cartCount = 0;
  get cartLines() { return this.cart.lines; }
  get cartTotal() { return this.cart.totalAmount; }
  private sub?: Subscription;
  private searchTimer?: ReturnType<typeof setTimeout>;

  constructor(private api: CustomerApiService, private cart: CartService) {}

  ngOnInit(): void {
    const query = this.route.snapshot.queryParamMap.get('q')?.trim();
    if (query) {
      this.searchTerm = query;
    }
    this.loadArticles();
    this.api.getTopArticleTypes().subscribe({
      next: (types) => { this.topTypes = types; },
    });
    this.sub = this.cart.cart$.subscribe(() => { this.cartCount = this.cart.totalItems; });
    this.cartCount = this.cart.totalItems;
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
    if (this.searchTimer) {
      clearTimeout(this.searchTimer);
    }
  }

  onSearchInput(e: Event): void {
    const value = (e.target as HTMLInputElement)?.value ?? '';
    this.searchTerm = value;
    if (this.searchTimer) {
      clearTimeout(this.searchTimer);
    }
    this.searchTimer = setTimeout(() => this.loadArticles(), 400);
  }

  selectCategory(category: string): void {
    this.selectedCategory = category;
    this.loadArticles();
  }

  add(article: CustomerArticle): void { this.cart.add(article); }

  qty(id: string): number { return this.cart.quantityFor(id); }

  label(article: CustomerArticle): string {
    return articleDisplayName(article);
  }

  private loadArticles(): void {
    this.isLoading = true;
    this.api.getArticles(this.searchTerm || undefined, this.selectedCategory || undefined).subscribe({
      next: (a) => {
        this.articles = a;
        this.errorMessage = '';
        this.isLoading = false;
      },
      error: (error: unknown) => {
        this.errorMessage = refusalMessage(error) || 'Impossible de charger le catalogue. Vérifiez votre connexion.';
        this.articles = [];
        this.isLoading = false;
      },
    });
  }
}
