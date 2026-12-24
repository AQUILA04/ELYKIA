import { Component, OnDestroy, OnInit , inject} from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { IonicModule } from '@ionic/angular';
import { Router, RouterModule } from '@angular/router';
import { Subscription, firstValueFrom } from 'rxjs';
import { UserJournalService } from '../../core/telemetry/user-journal.service';
import { CartService, CartLine } from '../../shared/services/cart.service';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { articleDisplayName } from '../../shared/utils/article-display';
import { AdhesionType, CustomerAdhesion, CustomerArticle, CustomerArticleSubstitute } from '../../shared/models/customer.model';
import { MobileHeaderComponent } from '../../shared/layout/mobile-header/mobile-header.component';
import { FeatureFlagService, FeatureFlags } from '../../shared/services/feature-flag.service';

/** Page Panier — Type C. */
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import { LayoutService } from '../../shared/layout/layout.service';
import { CartDesktopComponent } from './desktop/cart-desktop.component';
import { IfUnitPriceDirective } from '../../shared/directives/if-unit-price.directive';
@Component({
  selector: 'app-cart',
  standalone: true,
  imports: [
    CartDesktopComponent, CommonModule, FormsModule, IonicModule, RouterModule, MobileHeaderComponent, IfUnitPriceDirective],
  templateUrl: './cart.page.html',
  styleUrls: ['./cart.page.scss'],
})
export class CartPage implements OnInit, OnDestroy {
  readonly layout = inject(LayoutService);
  private readonly journal = inject(UserJournalService);
  private readonly featureFlags = inject(FeatureFlagService);
  private readonly session = inject(CustomerSessionService);
  lines: CartLine[] = [];
  isSubmitting = false;
  error = '';
  adhesions: CustomerAdhesion[] = [];
  creditPurpose: AdhesionType = 'PERSONAL';
  substitutesByArticle: Record<string, CustomerArticleSubstitute[]> = {};
  private sub?: Subscription;

  constructor(
    private cart: CartService,
    private api: CustomerApiService,
    private router: Router,
  ) {}

  get totalAmount(): number { return this.cart.totalAmount; }

  get isRenewalRequired(): boolean { return this.session.requiresRenewal; }

  ngOnInit(): void {
    this.sub = this.cart.cart$.subscribe((lines) => {
      this.lines = lines;
      void this.loadSubstitutes();
    });
    this.lines = this.cart.lines;
    void this.loadSubstitutes();
    this.api.getDashboard().subscribe({
      next: (dashboard) => this.session.updateActivationStatus(dashboard.activationStatus),
      error: () => undefined,
    });
    this.api.getAdhesions().subscribe({
      next: (overview) => { this.adhesions = (overview.adhesions ?? []).filter(item => item.status === 'ACTIVE'); },
      error: () => { this.adhesions = []; },
    });
  }

  get purposeChoices(): CustomerAdhesion[] {
    if (!this.featureFlags.isFeatureEnabled(FeatureFlags.DualCreditAuthorization)) {
      return [];
    }
    return this.adhesions;
  }

  purposeLabel(type: string): string {
    if (type === 'BUSINESS') return 'Professionnel';
    if (type === 'EVENT') return 'Événement';
    return 'Personnel';
  }

  ngOnDestroy(): void { this.sub?.unsubscribe(); }

  increment(line: CartLine): void {
    this.cart.setQuantity(line.article.id, line.quantity + 1, line.article);
  }

  decrement(line: CartLine): void {
    this.cart.setQuantity(line.article.id, line.quantity - 1, line.article);
  }

  removeLine(line: CartLine): void {
    this.cart.setQuantity(line.article.id, 0, line.article);
  }

  clearCart(): void {
    this.cart.clear();
  }

  lineTotal(line: CartLine): number {
    return line.article.creditSalePrice * line.quantity;
  }

  label(article: CustomerArticle): string {
    return articleDisplayName(article);
  }

  private async loadSubstitutes(): Promise<void> {
    const next: Record<string, CustomerArticleSubstitute[]> = {};
    for (const line of this.lines) {
      if (line.article.available) {
        continue;
      }
      try {
        next[line.article.id] = await firstValueFrom(this.api.getSubstitutes(line.article.id, line.quantity));
      } catch {
        next[line.article.id] = [];
      }
    }
    this.substitutesByArticle = next;
  }

  applySubstitute(line: CartLine, substitute: CustomerArticleSubstitute): void {
    this.cart.replaceWithSubstitute(line.article.id, {
      id: String(substitute.articleId),
      name: substitute.commercialName || substitute.name,
      commercialName: substitute.commercialName,
      category: line.article.category,
      creditSalePrice: substitute.creditSalePrice,
      available: substitute.availableQuantity > 0,
    }, Number(line.article.id));
  }

  goBack(): void {
    void this.router.navigate(['/catalog']);
  }

  async submitOrder(): Promise<void> {
    if (this.lines.length === 0) return;
    if (this.isRenewalRequired) {
      this.error = 'Votre dossier doit être mis à jour pour 2027 avant de passer une nouvelle commande.';
      return;
    }
    this.isSubmitting = true;
    this.error = '';
    try {
      const res = await firstValueFrom(this.api.submitOrder({
        items: this.cart.toOrderItems(),
        creditPurpose: this.purposeChoices.length > 1 ? this.creditPurpose : 'PERSONAL',
      }));
      this.journal.track('ORDER_SUBMITTED', 'BUSINESS', {
        reference: res.reference,
        amount: res.totalAmount,
        itemCount: this.lines.length,
      });
      this.cart.clear();
      await this.router.navigate(['/order-confirmation'], {
        queryParams: { reference: res.reference, amount: res.totalAmount },
      });
    } catch (e: unknown) {
      const err = e as { error?: { message?: string } };
      this.error = err?.error?.message ?? 'Impossible de soumettre la commande.';
      this.journal.track('ORDER_FAILED', 'BUSINESS', { reason: this.error });
    } finally {
      this.isSubmitting = false;
    }
  }
}
