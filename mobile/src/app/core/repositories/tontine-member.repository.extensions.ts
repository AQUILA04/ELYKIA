import { Injectable } from '@angular/core';
import { TontineMemberRepository } from './tontine-member.repository';
import type { TontineMemberView } from '../../models/tontine.model';
import type { Page, RepositoryViewFilters } from './repository.interface';
import { buildCommercialFilterCondition } from '../constants/commercial-filter.config';
import { buildDateFilterClause, type DateFilter } from '../models/date-filter.model';

/** Quartier vide : membres sans localité renseignée. */
export const TONTINE_QUARTER_OTHER = '__OTHER__';

export interface TontineMemberRepositoryFilters extends RepositoryViewFilters {
    deliveryStatus?: string;
    status?: string;
    /** Écarte les membres déjà livrés (vues « Tous », « Actifs », « À faire »). */
    excludeDelivered?: boolean;
    /**
     * Présence d'une commande non annulée.
     * OPEN = déjà commandé, NONE = pas encore de commande.
     * À combiner avec excludeDelivered pour écarter les membres déjà livrés.
     */
    orderPresence?: 'OPEN' | 'NONE';
    /**
     * Date de livraison prévue des commandes en attente de remise (PENDING ou VALIDATED).
     * `from` / `to` au format AAAA-MM-JJ, bornes incluses ; `missing` = commande sans date prévue.
     */
    plannedDelivery?: PlannedDeliveryRange;
}

export interface PlannedDeliveryRange {
    from?: string;
    to?: string;
    missing?: boolean;
}

/** Membre livré : statut du membre, ou une livraison locale/serveur DELIVERED (livraison hors ligne non synchronisée). */
const MEMBER_DELIVERED_SQL = `(
    UPPER(TRIM(COALESCE(tm.deliveryStatus, ''))) = 'DELIVERED'
    OR EXISTS (
        SELECT 1 FROM tontine_deliveries dd
        WHERE dd.tontineMemberId = tm.id AND UPPER(TRIM(COALESCE(dd.status, ''))) = 'DELIVERED'
    )
)`;

/** Commande enregistrée et non annulée (même critère que la colonne hasOrder). */
const OPEN_ORDER_SQL = `EXISTS (
    SELECT 1 FROM tontine_deliveries td
    WHERE td.tontineMemberId = tm.id
      AND td.id IS NOT NULL
      AND TRIM(td.id) NOT IN ('', 'null', 'undefined')
      AND UPPER(COALESCE(td.status, '')) NOT IN ('CANCELLED', 'CANCELED')
)`;

/** Commande pas encore remise : la seule dont la date prévue a encore un sens. */
const PENDING_ORDER_SQL = `pd.tontineMemberId = tm.id
      AND pd.id IS NOT NULL
      AND TRIM(pd.id) NOT IN ('', 'null', 'undefined')
      AND UPPER(TRIM(COALESCE(pd.status, ''))) IN ('PENDING', 'VALIDATED')`;

/** Jour prévu (AAAA-MM-JJ) d'une commande, NULL s'il n'est pas renseigné. */
const PLANNED_DAY_SQL = `NULLIF(substr(TRIM(COALESCE(pd.plannedDeliveryDate, '')), 1, 10), '')`;

/** Prochaine date prévue du membre (la plus ancienne de ses commandes en attente). */
const NEXT_PLANNED_DATE_SQL = `(
    SELECT MIN(${PLANNED_DAY_SQL})
    FROM tontine_deliveries pd
    WHERE ${PENDING_ORDER_SQL}
)`;

/** Date de la dernière livraison effectuée du membre (la plus récente d'abord dans la vue « Livrés »). */
const LAST_DELIVERY_DATE_SQL = `(
    SELECT MAX(COALESCE(NULLIF(dl.deliveryDate, ''), NULLIF(dl.requestDate, '')))
    FROM tontine_deliveries dl
    WHERE dl.tontineMemberId = tm.id AND UPPER(TRIM(COALESCE(dl.status, ''))) = 'DELIVERED'
)`;

/**
 * Extended pagination methods for TontineMemberRepository
 */
@Injectable({
    providedIn: 'root'
})
export class TontineMemberRepositoryExtensions {

    constructor(private tontineMemberRepository: TontineMemberRepository) { }

    /**
     * Get paginated tontine members for a specific session and commercial
     *
     * **SECURITY**: This method ALWAYS filters by commercial to ensure data isolation
     *
     * @param sessionId ID of the tontine session
     * @param commercialUsername Username of the commercial (REQUIRED)
     * @param page Page number (zero-indexed)
     * @param size Number of items per page
     * @param filters Optional filters (delivery status, etc.)
     * @returns Page of tontine members with client details
     */
    async findBySessionAndCommercialPaginated(
        sessionId: string,
        commercialUsername: string,
        page: number,
        size: number,
        filters?: TontineMemberRepositoryFilters
    ): Promise<Page<TontineMemberView>> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security - cannot query tontine members without commercial filter');
        }

        // Build WHERE clause with MANDATORY commercial filter
        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        let whereConditions = ['tm.tontineSessionId = ?', commercialCondition];
        const params: any[] = [sessionId, commercialUsername];

        // Add optional filters
        this.applyFilters(whereConditions, params, filters);

        const whereClause = whereConditions.join(' AND ');

        return this.queryMemberViewsPage({
            sessionJoin: '',
            whereClause, params, page, size,
            deliveredFirst: this.isDeliveredView(filters),
            orderedView: filters?.orderPresence === 'OPEN'
        });
    }

    /**
     * Get paginated tontine member views for a specific commercial and year
     *
     * **SECURITY**: This method ALWAYS filters by commercial to ensure data isolation
     *
     * @param commercialUsername Username of the commercial (REQUIRED)
     * @param year Year of the tontine session
     * @param page Page number (zero-indexed)
     * @param size Number of items per page
     * @param filters Optional filters
     * @returns Page of tontine member views
     */
    async findViewsByCommercialAndYearPaginated(
        commercialUsername: string,
        year: number,
        page: number,
        size: number,
        filters?: TontineMemberRepositoryFilters
    ): Promise<Page<TontineMemberView>> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security - cannot query tontine member views without commercial filter');
        }

        // Build WHERE clause with MANDATORY commercial filter
        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        let whereConditions = [commercialCondition, 'ts.year = ?'];
        const params: any[] = [commercialUsername, year];

        // Add optional filters
        this.applyFilters(whereConditions, params, filters);

        const whereClause = whereConditions.join(' AND ');

        return this.queryMemberViewsPage({
            sessionJoin: 'JOIN tontine_sessions ts ON tm.tontineSessionId = ts.id',
            whereClause, params, page, size,
            deliveredFirst: this.isDeliveredView(filters),
            orderedView: filters?.orderPresence === 'OPEN'
        });
    }

    /**
     * Count tontine members for a specific session and commercial
     *
     * **SECURITY**: This method ALWAYS filters by commercial to ensure data isolation
     *
     * @param sessionId ID of the tontine session
     * @param commercialUsername Username of the commercial (REQUIRED)
     * @param filters Optional filters
     * @returns Total count of tontine members
     */
    async countBySessionAndCommercial(
        sessionId: string,
        commercialUsername: string,
        filters?: TontineMemberRepositoryFilters
    ): Promise<number> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security - cannot count tontine members without commercial filter');
        }

        // Build WHERE clause with MANDATORY commercial filter
        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        let whereConditions = ['tm.tontineSessionId = ?', commercialCondition];
        const params: any[] = [sessionId, commercialUsername];

        this.applyFilters(whereConditions, params, filters);

        const whereClause = whereConditions.join(' AND ');

        // Use JOIN if filtering by client fields (search/quarter)
        let sql = '';
        if (filters?.searchQuery || filters?.quarter) {
            sql = `
                SELECT COUNT(*) as total
                FROM tontine_members tm
                JOIN clients c ON tm.clientId = c.id
                WHERE ${whereClause}
            `;
        } else {
            sql = `SELECT COUNT(*) as total FROM tontine_members tm WHERE ${whereClause}`;
        }

        const result = await this.tontineMemberRepository['getDatabaseService']().query(sql, params);

        return result.values?.[0]?.total || 0;
    }

    /**
     * Count tontine members for a specific commercial (across all sessions)
     *
     * **SECURITY**: This method ALWAYS filters by commercial to ensure data isolation
     *
     * @param commercialUsername Username of the commercial (REQUIRED)
     * @param filters Optional filters
     * @returns Total count of tontine members
     */
    async countByCommercial(
        commercialUsername: string,
        filters?: {
            dateFilter?: DateFilter;
            searchQuery?: string;
        }
    ): Promise<number> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security - cannot count tontine members without commercial filter');
        }

        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        let whereConditions = [commercialCondition];
        const params: any[] = [commercialUsername];

        // Apply filters directly since applyFilters expects specific filters interface
        if (filters?.dateFilter) {
            const dateFilterResult = buildDateFilterClause(filters.dateFilter, 'tm.registrationDate');
            if (dateFilterResult.whereClause) {
                whereConditions.push(dateFilterResult.whereClause);
                params.push(...dateFilterResult.params);
            }
        }

        if (filters?.searchQuery) {
            // Requires join with clients
            whereConditions.push('(c.fullName LIKE ? OR c.phone LIKE ?)');
            const searchPattern = `%${filters.searchQuery}%`;
            params.push(searchPattern, searchPattern);
        }

        const whereClause = whereConditions.join(' AND ');

        let sql = '';
        if (filters?.searchQuery) {
            sql = `
                SELECT COUNT(*) as total
                FROM tontine_members tm
                JOIN clients c ON tm.clientId = c.id
                WHERE ${whereClause}
            `;
        } else {
            sql = `SELECT COUNT(*) as total FROM tontine_members tm WHERE ${whereClause}`;
        }

        const result = await this.tontineMemberRepository['getDatabaseService']().query(sql, params);
        return result.values?.[0]?.total || 0;
    }

    /**
     * Get total collected amount for a tontine session (filtered by commercial)
     *
     * **SECURITY**: This method ALWAYS filters by commercial to ensure data isolation
     *
     * @param sessionId ID of the tontine session
     * @param commercialUsername Username of the commercial (REQUIRED)
     * @returns Total collected amount
     */
    async getTotalCollectedBySessionAndCommercial(
        sessionId: string,
        commercialUsername: string
    ): Promise<number> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security - cannot calculate tontine total without commercial filter');
        }

        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        const sql = `
            SELECT COALESCE(SUM(tc.amount), 0) as total
            FROM tontine_collections tc
            INNER JOIN tontine_members tm ON tc.tontineMemberId = tm.id
            WHERE tm.tontineSessionId = ? AND ${commercialCondition}
        `;
        const result = await this.tontineMemberRepository['getDatabaseService']().query(sql, [sessionId, commercialUsername]);

        return result.values?.[0]?.total || 0;
    }

    /**
     * Count pending deliveries for a tontine session (filtered by commercial)
     *
     * **SECURITY**: This method ALWAYS filters by commercial to ensure data isolation
     *
     * @param sessionId ID of the tontine session
     * @param commercialUsername Username of the commercial (REQUIRED)
     * @returns Count of pending deliveries
     */
    async countPendingDeliveriesBySessionAndCommercial(
        sessionId: string,
        commercialUsername: string
    ): Promise<number> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security - cannot count pending deliveries without commercial filter');
        }

        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        const sql = `
            SELECT COUNT(*) as total
            FROM tontine_members tm
            WHERE tm.tontineSessionId = ? AND ${commercialCondition} AND tm.deliveryStatus = 'PENDING'
        `;
        const result = await this.tontineMemberRepository['getDatabaseService']().query(sql, [sessionId, commercialUsername]);

        return result.values?.[0]?.total || 0;
    }

    async findByCommercialPaginated(
        commercialUsername: string,
        page: number,
        size: number,
        filters?: TontineMemberRepositoryFilters
    ): Promise<Page<TontineMemberView>> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security');
        }

        const offset = page * size;
        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        let whereConditions = [commercialCondition];
        const params: any[] = [commercialUsername];

        this.applyFilters(whereConditions, params, filters);

        const whereClause = whereConditions.join(' AND ');

        // Count
        const countSql = `
            SELECT COUNT(*) as total
            FROM tontine_members tm
            JOIN clients c ON tm.clientId = c.id
            WHERE ${whereClause}
        `;
        const countResult = await this.tontineMemberRepository['getDatabaseService']().query(countSql, params);
        const totalElements = countResult.values?.[0]?.total || 0;
        const totalPages = Math.ceil(totalElements / size);

        // Data
        const dataSql = `
            SELECT tm.*, c.fullName as clientName
            FROM tontine_members tm
            JOIN clients c ON tm.clientId = c.id
            WHERE ${whereClause}
            ORDER BY tm.registrationDate DESC
            LIMIT ${size} OFFSET ${offset}
        `;

        const dataResult = await this.tontineMemberRepository['getDatabaseService']().query(dataSql, params);
        const rows = (dataResult.values || []) as any[];

        const content = rows.map((row: any) => ({
            ...row,
            isLocal: !!row.isLocal,
            isSync: !!row.isSync,
            locked: !!row.locked,
        })) as TontineMemberView[];

        return {
            content,
            totalElements,
            totalPages,
            page,
            size
        };
    }

    /**
     * Page de vues membre (nom/téléphone/quartier du client, cotisation du jour, présence d'une commande).
     * `sessionJoin` ajoute la jointure sur la session quand le filtre porte sur l'année.
     */
    private async queryMemberViewsPage(opts: {
        sessionJoin: string;
        whereClause: string;
        params: any[];
        page: number;
        size: number;
        deliveredFirst?: boolean;
        /** « Commandés » : affiche la date prévue et trie de la plus proche à la plus lointaine. */
        orderedView?: boolean;
    }): Promise<Page<TontineMemberView>> {
        const { sessionJoin, whereClause, params, page, size } = opts;
        // « Livrés » : dernier livré en tête. « Commandés » : date prévue la plus proche en tête,
        // commandes sans date à la fin. Les autres vues restent triées par nom.
        let orderBy = 'c.fullName ASC';
        if (opts.deliveredFirst) {
            orderBy = `${LAST_DELIVERY_DATE_SQL} DESC, c.fullName ASC`;
        } else if (opts.orderedView) {
            orderBy = 'nextPlannedDeliveryDate IS NULL, nextPlannedDeliveryDate ASC, c.fullName ASC';
        }
        const plannedColumn = opts.orderedView
            ? `,
                ${NEXT_PLANNED_DATE_SQL} as nextPlannedDeliveryDate`
            : '';
        const offset = page * size;
        const today = new Date().toISOString().split('T')[0];
        const db = this.tontineMemberRepository['getDatabaseService']();

        const countSql = `
            SELECT COUNT(*) as total
            FROM tontine_members tm
            ${sessionJoin}
            JOIN clients c ON tm.clientId = c.id
            WHERE ${whereClause}
        `;
        const countResult = await db.query(countSql, params);
        const totalElements = countResult.values?.[0]?.total || 0;
        const totalPages = Math.ceil(totalElements / size);

        const dataSql = `
            SELECT
                tm.*,
                c.fullName as clientName,
                c.phone as clientPhone,
                c.quarter as clientQuarter,
                c.profilPhoto as clientProfilPhoto,
                c.profilPhotoThumbUrl as clientProfilPhotoThumbUrl,
                c.profilPhotoUrl as clientProfilPhotoUrl,
                CASE
                    WHEN tc.id IS NOT NULL THEN 1
                    ELSE 0
                END as hasPaidToday,
                ${OPEN_ORDER_SQL} as hasOrder${plannedColumn}
            FROM tontine_members tm
            ${sessionJoin}
            LEFT JOIN clients c ON tm.clientId = c.id
            LEFT JOIN tontine_collections tc ON tm.id = tc.tontineMemberId AND substr(tc.collectionDate, 1, 10) = ?
            WHERE ${whereClause}
            ORDER BY ${orderBy}
            LIMIT ${size} OFFSET ${offset}
        `;
        const dataResult = await db.query(dataSql, [today, ...params]);
        const rows = (dataResult.values || []) as any[];

        const content: TontineMemberView[] = rows.map((row: any) => ({
            ...row,
            hasPaidToday: !!row.hasPaidToday,
            hasOrder: !!row.hasOrder,
            isLocal: !!row.isLocal,
            isSync: !!row.isSync,
            locked: !!row.locked,
        }));

        return { content, totalElements, totalPages, page, size };
    }

    /**
     * Quartiers distincts des membres de la session pour ce commercial.
     * `hasUnset` est vrai s'il existe au moins un membre sans localité.
     */
    async findDistinctQuarters(
        sessionId: string,
        commercialUsername: string
    ): Promise<{ quarters: string[]; hasUnset: boolean }> {
        if (!commercialUsername) {
            throw new Error('commercialUsername is required for security - cannot list quarters without commercial filter');
        }

        const commercialCondition = buildCommercialFilterCondition('tontineMember', 'tm');
        const sql = `
            SELECT DISTINCT TRIM(COALESCE(c.quarter, '')) AS quarter
            FROM tontine_members tm
            JOIN clients c ON tm.clientId = c.id
            WHERE tm.tontineSessionId = ? AND ${commercialCondition}
            ORDER BY quarter ASC
        `;
        const result = await this.tontineMemberRepository['getDatabaseService']().query(sql, [sessionId, commercialUsername]);
        const values = (result.values || []) as Array<{ quarter?: string | null }>;
        const quarters: string[] = [];
        let hasUnset = false;
        for (const row of values) {
            const quarter = String(row.quarter ?? '').trim();
            if (!quarter) {
                hasUnset = true;
            } else {
                quarters.push(quarter);
            }
        }
        return { quarters, hasUnset };
    }

    private isDeliveredView(filters?: TontineMemberRepositoryFilters): boolean {
        return String(filters?.deliveryStatus || '').toUpperCase() === 'DELIVERED';
    }

    private applyFilters(whereConditions: string[], params: any[], filters?: any) {
        if (String(filters?.deliveryStatus || '').toUpperCase() === 'DELIVERED') {
            whereConditions.push(MEMBER_DELIVERED_SQL);
        } else if (filters?.deliveryStatus) {
            whereConditions.push('tm.deliveryStatus = ?');
            params.push(filters.deliveryStatus);
        }

        if (filters?.excludeDelivered) {
            whereConditions.push(`NOT ${MEMBER_DELIVERED_SQL}`);
        }

        if (filters?.orderPresence === 'OPEN') {
            whereConditions.push(OPEN_ORDER_SQL);
        } else if (filters?.orderPresence === 'NONE') {
            whereConditions.push(`NOT ${OPEN_ORDER_SQL}`);
        }

        const planned: PlannedDeliveryRange | undefined = filters?.plannedDelivery;
        if (planned?.missing) {
            // Même règle que le serveur (commande ouverte, en attente ou validée, sans date).
            // Une commande seulement sur le téléphone (pas encore envoyée) reste dans ce compte.
            whereConditions.push(`EXISTS (
                SELECT 1 FROM tontine_deliveries pd
                WHERE ${PENDING_ORDER_SQL} AND ${PLANNED_DAY_SQL} IS NULL
            )`);
        } else if (planned?.from || planned?.to) {
            const bounds: string[] = [];
            if (planned.from) {
                bounds.push(`${PLANNED_DAY_SQL} >= ?`);
                params.push(planned.from);
            }
            if (planned.to) {
                bounds.push(`${PLANNED_DAY_SQL} <= ?`);
                params.push(planned.to);
            }
            whereConditions.push(`EXISTS (
                SELECT 1 FROM tontine_deliveries pd
                WHERE ${PENDING_ORDER_SQL} AND ${bounds.join(' AND ')}
            )`);
        }

        // Status Filter Logic
        if (filters?.status) {
            if (filters.status === 'todo') {
                // Filter members who have NOT collected today
                // We use the same 'today' date as in the main query
                const today = new Date().toISOString().split('T')[0];
                whereConditions.push(`NOT EXISTS (
                    SELECT 1 FROM tontine_collections tc
                    WHERE tc.tontineMemberId = tm.id
                    AND substr(tc.collectionDate, 1, 10) = ?
                )`);
                params.push(today);
            } else if (filters.status === 'ACTIVE') {
                // Active usually implies they are in the session (which is already filtered)
                // and maybe not delivered? Or just all active members.
                // For now, if 'ACTIVE' is passed, we might filter by specific status if needed.
                // If TontineMember had a status column: whereConditions.push('tm.status = ?'); params.push('ACTIVE');
                // Since it relies on deliveryStatus for lifecycle:
                // whereConditions.push('tm.deliveryStatus != ?'); params.push('DELIVERED'); // Example
            }
        }

        if (filters?.searchQuery) {
            whereConditions.push('(c.fullName LIKE ? OR c.phone LIKE ?)');
            const searchPattern = `%${filters.searchQuery}%`;
            params.push(searchPattern, searchPattern);
        }

        if (filters?.quarter === TONTINE_QUARTER_OTHER) {
            whereConditions.push(`(c.quarter IS NULL OR TRIM(c.quarter) = '')`);
        } else if (filters?.quarter) {
            whereConditions.push('TRIM(c.quarter) = ?');
            params.push(String(filters.quarter).trim());
        }

        if (filters?.dateFilter) {
            const dateFilterResult = buildDateFilterClause(filters.dateFilter, 'tm.registrationDate');
            if (dateFilterResult.whereClause) {
                whereConditions.push(dateFilterResult.whereClause);
                params.push(...dateFilterResult.params);
            }
        }

        if (filters?.isLocal !== undefined) {
            whereConditions.push('tm.isLocal = ?');
            params.push(filters.isLocal ? 1 : 0);
        }

        if (filters?.isSync !== undefined) {
            whereConditions.push('tm.isSync = ?');
            params.push(filters.isSync ? 1 : 0);
        }
    }
}
