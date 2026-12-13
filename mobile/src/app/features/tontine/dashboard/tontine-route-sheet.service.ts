import { Injectable } from '@angular/core';
import { TontineDeliveryRepository } from 'src/app/core/repositories/tontine-delivery.repository';
import {
    TONTINE_QUARTER_OTHER,
    TontineMemberRepositoryExtensions
} from 'src/app/core/repositories/tontine-member.repository.extensions';
import { PrintingService } from 'src/app/core/services/printing.service';
import { formatPlannedDate } from 'src/app/core/utils/tontine-planned-date.util';
import { buildRouteSheetStops } from 'src/app/core/utils/tontine-route-sheet.util';
import {
    buildDashboardMemberFilters,
    PLANNED_DELIVERY_OPTIONS,
    PlannedDeliverySelection
} from './tontine-dashboard-filters';

/** La feuille reprend tous les membres filtrés, sans la pagination de l'écran. */
const ALL_MEMBERS = 10000;

export interface RouteSheetSelection {
    search: string;
    quarter: string;
    planned: PlannedDeliverySelection;
}

@Injectable({ providedIn: 'root' })
export class TontineRouteSheetService {

    constructor(
        private memberRepository: TontineMemberRepositoryExtensions,
        private deliveryRepository: TontineDeliveryRepository,
        private printingService: PrintingService
    ) { }

    /** Imprime la feuille de la pastille « Commandés ». `false` : aucune commande à imprimer. */
    async print(sessionId: string, commercialUsername: string, selection: RouteSheetSelection): Promise<boolean> {
        const filters = buildDashboardMemberFilters(
            selection.search, 'ordered', selection.quarter, 'CLOSED', selection.planned);
        const members = (await this.memberRepository.findBySessionAndCommercialPaginated(
            sessionId, commercialUsername, 0, ALL_MEMBERS, filters)).content;
        const orders = await this.deliveryRepository.findPendingWithItemsByMembers(
            members.map(member => String(member.id)), commercialUsername);
        const stops = buildRouteSheetStops(members, orders, filters.plannedDelivery);
        if (stops.length === 0) {
            return false;
        }
        await this.printingService.printTontineRouteSheet({
            commercialName: commercialUsername,
            criteria: this.criteria(selection),
            printedAt: new Date(),
            stops
        });
        return true;
    }

    private criteria({ search, quarter, planned }: RouteSheetSelection): string[] {
        const lines: string[] = [];
        const option = PLANNED_DELIVERY_OPTIONS.find(o => o.value === planned.mode);
        const date = planned.mode === 'date' ? formatPlannedDate(planned.date) : '';
        lines.push(`Livraison: ${date || (planned.mode === 'date' ? 'toutes les dates' : option?.label ?? '')}`);
        if (quarter) {
            lines.push(`Localite: ${quarter === TONTINE_QUARTER_OTHER ? 'Autre' : quarter}`);
        }
        if (search) {
            lines.push(`Recherche: ${search}`);
        }
        return lines;
    }
}
