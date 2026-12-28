import { Injectable } from '@angular/core';
import { TontineStockRepository } from './tontine-stock.repository';
import { Page, RepositoryViewFilters } from './repository.interface';
import { TontineStock } from '../../models/tontine.model';

export interface TontineStockRepositoryFilters extends RepositoryViewFilters {
    searchQuery?: string;
}

@Injectable({
    providedIn: 'root'
})
export class TontineStockRepositoryExtensions {

    constructor(private tontineStockRepository: TontineStockRepository) { }

    async findAvailableStocksByCommercialPaginated(
        commercialId: string,
        sessionId: string,
        page: number,
        size: number,
        filters?: TontineStockRepositoryFilters
    ): Promise<Page<TontineStock>> {
        if (!commercialId || !sessionId) {
            throw new Error('commercialId and sessionId are required');
        }

        const rows = await this.tontineStockRepository.getAvailableStocks(commercialId, sessionId);
        const filtered = filters?.searchQuery
            ? rows.filter(row => (row.articleName || '').toLowerCase().includes(filters.searchQuery!.toLowerCase()))
            : rows;
        const offset = page * size;
        return {
            content: filtered.slice(offset, offset + size),
            totalElements: filtered.length,
            totalPages: Math.ceil(filtered.length / size) || 0,
            page,
            size
        };
    }
}
