
import { Component, input, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { CartLine } from '../../../shared/services/cart.service';
import { AdhesionType, CustomerAdhesion, CustomerArticle, CustomerArticleSubstitute } from '../../../shared/models/customer.model';
import { ElykDesktopPageComponent } from '../../../shared/ui';
import { IfUnitPriceDirective } from '../../../shared/directives/if-unit-price.directive';

@Component({
  selector: 'app-cart-desktop',
  standalone: true,
  imports: [CommonModule, IonicModule, RouterModule, ElykDesktopPageComponent, IfUnitPriceDirective],
  templateUrl: './cart-desktop.component.html',
  styleUrls: ['./cart-desktop.component.scss'],
})
export class CartDesktopComponent {
  readonly lines = input<CartLine[]>([]);
  readonly totalAmount = input(0);
  readonly isSubmitting = input(false);
  readonly renewalRequired = input(false);
  readonly error = input('');
  readonly back = output<void>();
  readonly clear = output<void>();
  readonly increment = output<CartLine>();
  readonly decrement = output<CartLine>();
  readonly remove = output<CartLine>();
  readonly submit = output<void>();
  readonly purposes = input<CustomerAdhesion[]>([]);
  readonly creditPurpose = input('PERSONAL');
  readonly purposeChange = output<AdhesionType>();
  readonly substitutesByArticle = input<Record<string, CustomerArticleSubstitute[]>>({});
  readonly applySubstitute = output<{ line: CartLine; substitute: CustomerArticleSubstitute }>();
  purposeLabel(type: string): string {
    if (type === 'BUSINESS') return 'Professionnel';
    if (type === 'EVENT') return 'Événement';
    return 'Personnel';
  }

  readonly label = input<(a: CustomerArticle) => string>((a) => a.name || '');
  readonly lineTotal = input<(l: CartLine) => number>((l) => l.article.creditSalePrice * l.quantity);
}
