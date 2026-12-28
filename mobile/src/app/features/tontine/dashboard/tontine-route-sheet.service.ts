import { Injectable } from '@angular/core';
import { Printer } from '@bcyesil/capacitor-plugin-printer';
import { TontineDeliveryRepository } from 'src/app/core/repositories/tontine-delivery.repository';
import {
  PlannedDeliveryRange,
  TontineMemberRepositoryExtensions,
  TontineMemberRepositoryFilters
} from 'src/app/core/repositories/tontine-member.repository.extensions';
import { renderTontineReceiptHtml } from 'src/app/core/utils/recu-tontine.util';
import { buildRouteSheetPages, buildRouteSheetStops, TontineRouteSheet } from 'src/app/core/utils/tontine-route-sheet.util';
import { TontineDelivery } from 'src/app/models/tontine.model';

@Injectable({ providedIn: 'root' })
export class TontineRouteSheetService {
  constructor(
    private readonly members: TontineMemberRepositoryExtensions,
    private readonly deliveries: TontineDeliveryRepository
  ) {}

  async print(
    sessionId: string,
    commercialUsername: string,
    filters: TontineMemberRepositoryFilters,
    criteria: string[]
  ): Promise<number> {
    const page = await this.members.findBySessionAndCommercialPaginated(
      sessionId, commercialUsername, 0, 500, filters
    );
    const orders: TontineDelivery[] = [];
    for (const member of page.content) {
      const rows = await this.deliveries.getByMemberAndCommercial(String(member.id), commercialUsername);
      for (const order of rows) {
        if (order.status === 'DELIVERED' || order.status === 'CANCELLED') {
          continue;
        }
        orders.push(order);
      }
    }
    const range = filters.plannedDelivery as PlannedDeliveryRange | undefined;
    const sheet: TontineRouteSheet = {
      commercialName: commercialUsername,
      criteria,
      printedAt: new Date(),
      stops: buildRouteSheetStops(page.content, orders, range)
    };
    const pages = buildRouteSheetPages(sheet);
    const html = pages
      .map(lines => renderTontineReceiptHtml(lines.map(text => ({ text })), 'Feuille de tournee'))
      .join('<div style="page-break-after: always"></div>');
    await Printer.print({ content: html, name: 'feuille_tournee_tontine' });
    return sheet.stops.length;
  }
}
