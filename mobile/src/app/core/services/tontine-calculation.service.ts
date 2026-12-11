import { Injectable } from '@angular/core';
import { ParameterService } from './parameter.service';
import { TontineCollection, TontineMember, TontineSession } from 'src/app/models/tontine.model';
import { TontineMemberAmountHistory, TontineMemberAmountHistoryRepository } from '../repositories/tontine-member-amount-history.repository';
import { SocietyShareVersion, toContributionMonth, toDateOnlyString } from './tontine-allocation.mapper';

export class TontineAllocationValidationError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'TontineAllocationValidationError';
  }
}

export interface TontineMemberAllocationStatus {
  version: SocietyShareVersion;
  totalCollected: number;
  /** Total cotisé hors collectes de livraison (base de la part société), complété par l'instantané serveur si besoin. */
  regularContribution?: number;
  societyShare: number;
  /** Part calculée par l'application avant un éventuel réajustement saisi. */
  computedSocietyShare?: number;
  availableBudget: number;
  validatedMonths: number;
  currentMonthDays: number;
  monthsStarted: number;
  targetSocietyShare: number;
  isOfflineEstimate: boolean;
  isExact: boolean;
  collections: TontineCollection[];
}

interface MutableMemberState {
  totalContribution: number;
  societyShare: number;
  availableContribution: number;
  validatedMonths: number;
  currentMonthDays: number;
  amount: number;
}

interface V2MonthBucket {
  month: string;
  dailyAmount: number;
  societyShareTarget: number;
  societySharePaid: number;
  capital: number;
}

/**
 * Part société saisie (réajustement), même règle que le serveur (`TontineSocietyShareOverride`) :
 * elle remplace le calcul quelles que soient les collectes, plafonnée au total des collectes régulières ;
 * sans collecte, pas de réajustement. A appeler avant d'ajouter les collectes de livraison.
 */
export function applySocietyShareOverride(
  status: TontineMemberAllocationStatus,
  override: number | null | undefined
): void {
  status.computedSocietyShare = status.societyShare;
  if (override === null || override === undefined) {
    return;
  }
  const regular = status.totalCollected || 0;
  if (regular <= 0) {
    status.societyShare = 0;
    status.availableBudget = 0;
    return;
  }
  const effective = Math.max(0, Math.min(override, regular));
  status.societyShare = effective;
  status.availableBudget = Math.max(0, regular - effective);
}

/**
 * L'historique local des collectes peut être partiel (hors ligne, synchro incomplète) : le calcul local
 * sous-estime alors le total cotisé, et donc la base sur laquelle la part société saisie est retranchée.
 * Le membre garde le dernier instantané serveur : disponible NET (`availableContribution`, collectes de livraison
 * comprises) et part société (`societyShare`). Net + part - collectes de livraison = total cotisé régulier ;
 * s'il dépasse le total local, c'est lui la base. Le total cotisé et le disponible restent deux valeurs distinctes :
 * le disponible est toujours le total régulier moins la part société (calculée ou saisie).
 */
export function reconcileWithMemberSnapshot(
  status: TontineMemberAllocationStatus,
  member: TontineMember,
  topUpAmount = 0
): void {
  const net = member.availableContribution;
  const share = member.societyShare;
  if (typeof net === 'number' && typeof share === 'number' && isFinite(net) && isFinite(share)) {
    const snapshotRegular = net + share - Math.max(0, topUpAmount);
    if (snapshotRegular > (status.totalCollected || 0) + 0.5) {
      status.totalCollected = snapshotRegular;
      status.societyShare = share;
      status.availableBudget = Math.max(0, snapshotRegular - share);
      status.computedSocietyShare = member.societyShareComputed ?? share;
    }
  }
  status.regularContribution = status.totalCollected;
}

/** Booléen lu tel quel depuis SQLite (1 / 0) ou déjà converti (true / false). */
function isFlagSet(value: unknown): boolean {
  return value === true || value === 1 || value === '1';
}

/**
 * Part société validée ou corrigée par le chef de recouvrement (`societyShareLocked`) : c'est la valeur du serveur
 * qui fait foi. Le téléphone ne sait pas refaire ce calcul fidèlement (historique des mises, version, mois de
 * cotisation) et afficherait une part différente, donc un autre disponible que la fiche. Tant qu'aucune part
 * n'est saisie en cours, la part du serveur est reprise (minimum si une cotisation hors ligne attend d'être
 * envoyée) et le disponible reste le net : total cotisé hors livraison moins cette part. Le verrou est lu tel
 * que SQLite le rend (1), pas seulement `true`.
 */
export function applyValidatedServerShare(
  status: TontineMemberAllocationStatus,
  member: TontineMember
): void {
  const share = member.societyShare;
  if (
    !isFlagSet(member.societyShareLocked)
    || member.societyShareOverride != null
    || typeof share !== 'number'
    || !isFinite(share)
  ) {
    return;
  }
  // Cotisation hors ligne en attente : la part validée reste un minimum (le serveur peut l'augmenter
  // sur un nouveau mois, jamais la ramener à la part que recalcule le téléphone).
  const floor = status.isOfflineEstimate ? Math.max(share, status.societyShare || 0) : share;
  const effective = Math.max(0, Math.min(floor, status.totalCollected || 0));
  status.computedSocietyShare = member.societyShareComputed ?? effective;
  status.societyShare = effective;
  status.availableBudget = Math.max(0, (status.totalCollected || 0) - effective);
}

/** Hausse de la part société saisie par rapport au calcul (0 sans réajustement ou en cas de baisse). */
export function societyShareIncreaseOf(status: TontineMemberAllocationStatus): number {
  const computed = status.computedSocietyShare ?? status.societyShare;
  return Math.max(0, status.societyShare - computed);
}

const SERVER_TOTAL_TOLERANCE = 0.5;

/**
 * Vrai si les collectes du téléphone dépassent le total cotisé connu du serveur : le cache garde des
 * collectes que le serveur a annulées (écart de carnet accepté, collecte annulée). Le recalcul local
 * gonflerait alors le solde ; le solde du serveur fait foi.
 */
export function hasStaleCollectionHistory(
  member: TontineMember,
  collections: TontineCollection[]
): boolean {
  if (!member || isFlagSet(member.isLocal)) {
    return false;
  }
  if (member.totalContribution === null || member.totalContribution === undefined) {
    return false;
  }
  const localSum = collections.reduce((sum, collection) => sum + (collection.amount || 0), 0);
  return localSum > member.totalContribution + SERVER_TOTAL_TOLERANCE;
}

/**
 * Historique local périmé ({@link hasStaleCollectionHistory}) : remplace les montants recalculés par
 * ceux du serveur (total, part société, solde disponible), en gardant une part société saisie
 * (réajustement) appliquée sur le total du serveur. Sans effet sinon. Renvoie true si appliqué.
 */
export function reconcileWithServerBalance(
  status: TontineMemberAllocationStatus,
  member: TontineMember,
  collections: TontineCollection[]
): boolean {
  if (!hasStaleCollectionHistory(member, collections)) {
    return false;
  }
  const serverShare = Math.max(0, member.societyShare ?? 0);
  const serverAvailable = Math.max(0, member.availableContribution ?? 0);
  const override = member.societyShareOverride;
  let societyShare = serverShare;
  let available = serverAvailable;
  if (override !== null && override !== undefined && Math.abs(override - serverShare) > SERVER_TOTAL_TOLERANCE) {
    // Part saisie pas encore reportée sur le solde stocké : même règle que le serveur, sur son total.
    const beforeShare = serverAvailable + serverShare;
    societyShare = Math.max(0, Math.min(override, beforeShare));
    available = Math.max(0, beforeShare - societyShare);
  }
  status.computedSocietyShare = member.societyShareComputed ?? serverShare;
  const topUps = collections
    .filter(collection => collection.isDeliveryCollection)
    .reduce((sum, collection) => sum + (collection.amount || 0), 0);
  const unsyncedTopUps = collections
    .filter(collection => collection.isDeliveryCollection && isFlagSet(collection.isLocal) && !isFlagSet(collection.isSync))
    .reduce((sum, collection) => sum + (collection.amount || 0), 0);
  status.totalCollected = (member.totalContribution || 0) + unsyncedTopUps;
  status.regularContribution = Math.max(0, (member.totalContribution || 0) - Math.max(0, topUps - unsyncedTopUps));
  status.societyShare = societyShare;
  status.availableBudget = available + unsyncedTopUps;
  status.validatedMonths = member.validatedMonths ?? status.validatedMonths;
  status.currentMonthDays = member.currentMonthDays ?? status.currentMonthDays;
  return true;
}

const DAYS_PER_MONTH = 31;
const MAX_MONTHS = 10;

@Injectable({
  providedIn: 'root'
})
export class TontineCalculationService {

  constructor(
    private parameterService: ParameterService,
    private historyRepo: TontineMemberAmountHistoryRepository
  ) { }

  async calculateMemberStatus(
    member: TontineMember,
    session: TontineSession,
    collections: TontineCollection[] = []
  ): Promise<TontineMemberAllocationStatus> {
    const version = await this.parameterService.getSocietyShareVersion();
    const useRegistrationDate = await this.parameterService.isEnabled('USE_MEMBER_REGISTRATION_DATE_FOR_SHARE');
    const history = await this.historyRepo.getByMemberId(member.id);
    const ordered = this.sortCollections(collections);
    // Collectes faites à la livraison : exemptées de la part société, session active ou clôturée (comme le serveur).
    const topUps = ordered.filter(collection => collection.isDeliveryCollection);
    const regular = ordered.filter(collection => !collection.isDeliveryCollection);
    const isOfflineEstimate = regular.some(collection => collection.isLocal && !collection.isSync);
    const isExact = version === 'V1'
      || ordered.every(collection => !!collection.contributionMonth);

    const status = version === 'V3'
      ? this.calculateV3(member, regular, history, isOfflineEstimate, isExact)
      : version === 'V2'
      ? this.calculateV2(member, regular, history, isOfflineEstimate, isExact)
      : this.calculateV1(member, session, regular, history, useRegistrationDate, isOfflineEstimate, isExact);
    const topUpAmount = topUps.reduce((sum, collection) => sum + (collection.amount || 0), 0);
    reconcileWithMemberSnapshot(status, member, topUpAmount);
    applyValidatedServerShare(status, member);
    applySocietyShareOverride(status, member.societyShareOverride);
    if (topUpAmount > 0) {
      status.totalCollected += topUpAmount;
      status.availableBudget += topUpAmount;
      status.collections = [...status.collections, ...topUps];
    }
    return status;
  }

  /**
   * Solde prévisionnel. {@code societyShareIncrease} : hausse de la part société saisie par rapport au calcul
   * (comme le serveur, elle est retirée de l'estimation ; une baisse ne relève pas le plafond).
   */
  async projectBalance(member: TontineMember, session: TontineSession, societyShareIncrease = 0): Promise<number> {
    const useRegistrationDate = await this.parameterService.isEnabled('USE_MEMBER_REGISTRATION_DATE_FOR_SHARE');
    const history = await this.historyRepo.getByMemberId(member.id);
    return this.computeProjectedBalance(member, session, history, useRegistrationDate) - Math.max(0, societyShareIncrease);
  }

  private computeProjectedBalance(
    member: TontineMember,
    session: TontineSession,
    history: TontineMemberAmountHistory[],
    useRegistrationDate: boolean
  ): number {
    if (!session?.startDate || !session?.endDate) {
      return 0;
    }
    const start = this.getEffectiveMemberStartDate(member, session, useRegistrationDate);
    const end = this.toLocalDate(session.endDate);
    if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime()) || start.getTime() > end.getTime()) {
      return 0;
    }
    const historyOnly = session.status === 'CLOSED' || session.status === 'ENDED'
      || this.toLocalDate(new Date().toISOString()).getTime() > end.getTime();
    let cursor = `${start.getFullYear()}-${String(start.getMonth() + 1).padStart(2, '0')}`;
    const last = `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, '0')}`;
    let total = 0;
    let counted = 0;
    while (cursor <= last && counted < 10) {
      const stake = this.stakeForMonth(member, history, cursor, historyOnly);
      total += 30 * stake;
      cursor = this.plusMonths(cursor, 1);
      counted++;
    }
    return total;
  }

  private stakeForMonth(
    member: TontineMember,
    history: TontineMemberAmountHistory[],
    yearMonth: string,
    historyOnly: boolean
  ): number {
    const [year, month] = yearMonth.split('-').map(Number);
    const lastDay = new Date(year, month, 0);
    if (historyOnly && history.length > 0 && !this.historyCovers(history, lastDay)) {
      return 0;
    }
    const amount = this.getApplicableAmountForDate(history, lastDay, lastDay, member.amount || 0);
    return amount > 0 ? amount : 0;
  }

  private historyCovers(history: TontineMemberAmountHistory[], day: Date): boolean {
    if (!history || history.length === 0) {
      return false;
    }
    return history.some(entry => {
      const start = this.toLocalDate(entry.startDate).getTime();
      const end = entry.endDate ? this.toLocalDate(entry.endDate).getTime() : Number.POSITIVE_INFINITY;
      const lookup = day.getTime();
      return start <= lookup && end >= lookup;
    });
  }

  private sortCollections(collections: TontineCollection[]): TontineCollection[] {
    return [...collections].sort((left, right) => {
      const leftDate = toDateOnlyString(left.collectionDate) || '';
      const rightDate = toDateOnlyString(right.collectionDate) || '';
      if (leftDate !== rightDate) {
        return leftDate.localeCompare(rightDate);
      }
      return String(left.id).localeCompare(String(right.id), undefined, { numeric: true });
    });
  }

  private calculateV1(
    member: TontineMember,
    session: TontineSession,
    collections: TontineCollection[],
    history: TontineMemberAmountHistory[],
    useRegistrationDate: boolean,
    isOfflineEstimate: boolean,
    isExact: boolean
  ): TontineMemberAllocationStatus {
    const state: MutableMemberState = {
      totalContribution: 0,
      societyShare: 0,
      availableContribution: 0,
      validatedMonths: 0,
      currentMonthDays: 0,
      amount: member.amount || 0
    };

    const allocated = collections.map(collection => {
      const allocationDate = this.toLocalDate(collection.collectionDate);
      const amountCollected = collection.amount || 0;
      const societyShareAmount = this.processV1Collection(
        member, session, state, history, useRegistrationDate, amountCollected, allocationDate
      );
      return {
        ...collection,
        societyShareAmount,
        contributionMonth: collection.contributionMonth || toContributionMonth(null, collection.collectionDate),
        advanceToNextMonth: collection.advanceToNextMonth === true
      };
    });

    const lastDate = collections.length
      ? this.toLocalDate(collections[collections.length - 1].collectionDate)
      : this.toLocalDate(session.startDate);
    const targetSocietyShare = this.calculateV1TargetSocietyShare(
      member, session, history, useRegistrationDate, lastDate
    );
    const monthsStarted = this.countStartedMonths(member, session, useRegistrationDate, lastDate);

    return {
      version: 'V1',
      totalCollected: state.totalContribution,
      societyShare: state.societyShare,
      availableBudget: state.availableContribution,
      validatedMonths: state.validatedMonths,
      currentMonthDays: state.currentMonthDays,
      monthsStarted,
      targetSocietyShare,
      isOfflineEstimate,
      isExact,
      collections: allocated
    };
  }

  private processV1Collection(
    member: TontineMember,
    session: TontineSession,
    state: MutableMemberState,
    history: TontineMemberAmountHistory[],
    useRegistrationDate: boolean,
    amountCollected: number,
    allocationDate: Date
  ): number {
    const targetSocietyShare = this.calculateV1TargetSocietyShare(
      member, session, history, useRegistrationDate, allocationDate
    );
    const societyShareDeficit = Math.max(0, targetSocietyShare - state.societyShare);
    const amountForSociety = societyShareDeficit > 0 ? Math.min(amountCollected, societyShareDeficit) : 0;

    state.societyShare += amountForSociety;
    state.totalContribution += amountCollected;
    this.refreshV1MemberStatus(state);
    return amountForSociety;
  }

  private calculateV1TargetSocietyShare(
    member: TontineMember,
    session: TontineSession,
    history: TontineMemberAmountHistory[],
    useRegistrationDate: boolean,
    upToDateInclusive: Date
  ): number {
    let iterDate = this.getEffectiveMemberStartDate(member, session, useRegistrationDate);
    let targetSocietyShare = 0;
    let monthsCounted = 0;

    while (iterDate.getTime() <= upToDateInclusive.getTime() && monthsCounted < MAX_MONTHS) {
      targetSocietyShare += this.getApplicableAmountForDate(history, iterDate, upToDateInclusive, member.amount || 0);
      monthsCounted++;
      iterDate = new Date(iterDate.getFullYear(), iterDate.getMonth() + 1, iterDate.getDate());
    }
    return targetSocietyShare;
  }

  private countStartedMonths(
    member: TontineMember,
    session: TontineSession,
    useRegistrationDate: boolean,
    upToDateInclusive: Date
  ): number {
    const start = this.getEffectiveMemberStartDate(member, session, useRegistrationDate);
    let iterDate = new Date(start.getFullYear(), start.getMonth(), 1);
    const end = new Date(upToDateInclusive.getFullYear(), upToDateInclusive.getMonth(), 1);
    let monthsStarted = 0;
    while (iterDate.getTime() <= end.getTime() && monthsStarted < MAX_MONTHS) {
      monthsStarted++;
      iterDate = new Date(iterDate.getFullYear(), iterDate.getMonth() + 1, 1);
    }
    return monthsStarted;
  }

  private refreshV1MemberStatus(state: MutableMemberState): void {
    if (!state.amount) {
      return;
    }
    const availableContribution = Math.max(0, state.totalContribution - state.societyShare);
    const totalDaysAvailable = Math.trunc(availableContribution / state.amount);
    let validatedMonths = Math.trunc(totalDaysAvailable / DAYS_PER_MONTH);
    let remainderDays = totalDaysAvailable % DAYS_PER_MONTH;
    if (validatedMonths >= MAX_MONTHS) {
      validatedMonths = MAX_MONTHS;
      remainderDays = 0;
    }
    state.validatedMonths = validatedMonths;
    state.currentMonthDays = remainderDays;
    state.availableContribution = availableContribution;
  }

  private calculateV2(
    member: TontineMember,
    collections: TontineCollection[],
    history: TontineMemberAmountHistory[],
    isOfflineEstimate: boolean,
    isExact: boolean
  ): TontineMemberAllocationStatus {
    const months = new Map<string, V2MonthBucket>();
    const openedSocietyMonths = new Set<string>();
    let totalContribution = 0;
    let totalSocietyShare = 0;

    const getOrCreate = (month: string): V2MonthBucket => {
      let bucket = months.get(month);
      if (!bucket) {
        bucket = {
          month,
          dailyAmount: this.getDailyAmountForMonth(member, history, month),
          societyShareTarget: 0,
          societySharePaid: 0,
          capital: 0
        };
        months.set(month, bucket);
      }
      return bucket;
    };

    const openMonthForSocietyShareIfNeeded = (bucket: V2MonthBucket): void => {
      if (bucket.societyShareTarget > 0) {
        return;
      }
      if (openedSocietyMonths.size >= MAX_MONTHS) {
        return;
      }
      bucket.societyShareTarget = bucket.dailyAmount;
      openedSocietyMonths.add(bucket.month);
    };

    const paySocietyShare = (month: string, amount: number): number => {
      const bucket = getOrCreate(month);
      openMonthForSocietyShareIfNeeded(bucket);
      const deficit = Math.max(0, bucket.societyShareTarget - bucket.societySharePaid);
      const paid = Math.min(amount, deficit);
      bucket.societySharePaid += paid;
      totalSocietyShare += paid;
      return paid;
    };

    const addCapital = (month: string, capitalAmount: number): void => {
      if (capitalAmount <= 0) {
        return;
      }
      getOrCreate(month).capital += capitalAmount;
    };

    const applyAmountToMonth = (month: string, amount: number): number => {
      const society = paySocietyShare(month, amount);
      addCapital(month, amount - society);
      return society;
    };

    const daysInMonth = (bucket: V2MonthBucket): number => {
      if (bucket.dailyAmount <= 0) {
        return 0;
      }
      return Math.trunc(bucket.capital / bucket.dailyAmount);
    };

    const allocated = collections.map(collection => {
      const allocationDate = toDateOnlyString(collection.collectionDate);
      const baseMonth = (toContributionMonth(collection.contributionMonth, collection.collectionDate)
        || `${allocationDate?.substring(0, 7)}-01`).substring(0, 7);
      const advance = collection.advanceToNextMonth === true;
      const amount = collection.amount || 0;
      let societyShareAmount = 0;
      let resolvedContributionMonth = `${baseMonth}-01`;

      if (!advance) {
        societyShareAmount = applyAmountToMonth(baseMonth, amount);
      } else {
        const bucket = getOrCreate(baseMonth);
        const currentDays = daysInMonth(bucket);
        if (currentDays >= DAYS_PER_MONTH) {
          const nextMonth = this.plusMonths(baseMonth, 1);
          societyShareAmount = applyAmountToMonth(nextMonth, amount);
          resolvedContributionMonth = `${nextMonth}-01`;
        } else {
          let remaining = amount;
          const societyOnCurrent = paySocietyShare(baseMonth, remaining);
          remaining -= societyOnCurrent;
          const capitalNeededFor31 = Math.max(0, (DAYS_PER_MONTH - currentDays) * bucket.dailyAmount);
          if (remaining <= capitalNeededFor31 + 0.0001) {
            const projectedDays = currentDays + (bucket.dailyAmount > 0 ? Math.trunc(remaining / bucket.dailyAmount) : 0);
            if (projectedDays < DAYS_PER_MONTH) {
              throw new TontineAllocationValidationError(
                "Impossible de passer au mois suivant : le mois courant n'atteint pas 31 jours de cotisation."
              );
            }
            addCapital(baseMonth, remaining);
            societyShareAmount = societyOnCurrent;
          } else {
            addCapital(baseMonth, capitalNeededFor31);
            const overflow = remaining - capitalNeededFor31;
            const nextMonth = this.plusMonths(baseMonth, 1);
            const societyOnNext = applyAmountToMonth(nextMonth, overflow);
            societyShareAmount = societyOnCurrent + societyOnNext;
            resolvedContributionMonth = `${nextMonth}-01`;
          }
        }
      }

      totalContribution += amount;
      return {
        ...collection,
        societyShareAmount,
        contributionMonth: resolvedContributionMonth,
        advanceToNextMonth: advance
      };
    });

    const orderedMonths = Array.from(months.keys()).sort();
    let validatedMonths = 0;
    let latestDays = 0;
    for (const month of orderedMonths) {
      const bucket = months.get(month)!;
      if (bucket.capital <= 0 && bucket.societySharePaid <= 0) {
        continue;
      }
      const days = daysInMonth(bucket);
      if (days >= DAYS_PER_MONTH && validatedMonths < MAX_MONTHS) {
        validatedMonths++;
      }
      latestDays = days;
    }

    return {
      version: 'V2',
      totalCollected: totalContribution,
      societyShare: totalSocietyShare,
      availableBudget: Math.max(0, totalContribution - totalSocietyShare),
      validatedMonths,
      currentMonthDays: orderedMonths.length ? latestDays : 0,
      monthsStarted: openedSocietyMonths.size,
      targetSocietyShare: totalSocietyShare,
      isOfflineEstimate,
      isExact,
      collections: allocated
    };
  }

  /**
   * V3 : une mise dès qu'un mois est entamé, puis une de plus à chaque bloc de 31 jours bruts
   * collectés dans ce mois (32e, 63e jour...). Aucun plafond. Miroir de V3TontineAllocationPolicy.
   */
  private calculateV3(
    member: TontineMember,
    collections: TontineCollection[],
    history: TontineMemberAmountHistory[],
    isOfflineEstimate: boolean,
    isExact: boolean
  ): TontineMemberAllocationStatus {
    const EPSILON = 0.0001;
    const months = new Map<string, { dailyAmount: number; gross: number; societyPaid: number }>();
    let totalContribution = 0;
    let totalSocietyShare = 0;

    const bucketOf = (month: string) => {
      let bucket = months.get(month);
      if (!bucket) {
        bucket = { dailyAmount: this.getDailyAmountForMonth(member, history, month), gross: 0, societyPaid: 0 };
        months.set(month, bucket);
      }
      return bucket;
    };

    const blocks = (gross: number, daily: number): number =>
      daily <= 0 || gross <= EPSILON ? 0 : Math.ceil(gross / (DAYS_PER_MONTH * daily) - EPSILON);

    const applyToMonth = (month: string, amount: number): number => {
      if (amount <= 0) {
        return 0;
      }
      const bucket = bucketOf(month);
      bucket.gross += amount;
      const target = blocks(bucket.gross, bucket.dailyAmount) * bucket.dailyAmount;
      const paid = Math.min(amount, Math.max(0, target - bucket.societyPaid));
      bucket.societyPaid += paid;
      totalSocietyShare += paid;
      return paid;
    };

    const allocated = collections.map(collection => {
      const allocationDate = toDateOnlyString(collection.collectionDate);
      const baseMonth = (toContributionMonth(collection.contributionMonth, collection.collectionDate)
        || `${allocationDate?.substring(0, 7)}-01`).substring(0, 7);
      const advance = collection.advanceToNextMonth === true;
      const amount = collection.amount || 0;
      let societyShareAmount = 0;
      let resolved = baseMonth;

      if (!advance) {
        societyShareAmount = applyToMonth(baseMonth, amount);
      } else {
        const bucket = bucketOf(baseMonth);
        const blockAmount = DAYS_PER_MONTH * bucket.dailyAmount;
        const needed = Math.max(0, blockAmount - bucket.gross);
        if (bucket.gross >= blockAmount - EPSILON) {
          resolved = this.plusMonths(baseMonth, 1);
          societyShareAmount = applyToMonth(resolved, amount);
        } else if (amount <= needed + EPSILON) {
          const projectedDays = bucket.dailyAmount > 0
            ? Math.trunc((bucket.gross + amount) / bucket.dailyAmount + EPSILON) : 0;
          if (projectedDays < DAYS_PER_MONTH) {
            throw new TontineAllocationValidationError(
              "Impossible de passer au mois suivant : le mois courant n'atteint pas 31 jours de cotisation."
            );
          }
          societyShareAmount = applyToMonth(baseMonth, amount);
        } else {
          const onCurrent = applyToMonth(baseMonth, needed);
          resolved = this.plusMonths(baseMonth, 1);
          societyShareAmount = onCurrent + applyToMonth(resolved, amount - needed);
        }
      }

      totalContribution += amount;
      return {
        ...collection,
        societyShareAmount,
        contributionMonth: `${resolved}-01`,
        advanceToNextMonth: advance
      };
    });

    return {
      version: 'V3',
      totalCollected: totalContribution,
      societyShare: totalSocietyShare,
      availableBudget: Math.max(0, totalContribution - totalSocietyShare),
      validatedMonths: 0,
      currentMonthDays: 0,
      monthsStarted: months.size,
      targetSocietyShare: totalSocietyShare,
      isOfflineEstimate,
      isExact,
      collections: allocated
    };
  }

  private getEffectiveMemberStartDate(
    member: TontineMember,
    session: TontineSession,
    useRegistrationDate: boolean
  ): Date {
    let startDate = this.toLocalDate(session.startDate);
    if (useRegistrationDate && member.registrationDate) {
      const regDate = this.toLocalDate(member.registrationDate);
      if (regDate.getTime() > startDate.getTime()) {
        startDate = regDate;
      }
    }
    return startDate;
  }

  private getApplicableAmountForDate(
    history: TontineMemberAmountHistory[],
    date: Date,
    referenceDate: Date,
    currentAmount: number
  ): number {
    const monthEnd = new Date(date.getFullYear(), date.getMonth() + 1, 0);
    const lookupDate = monthEnd.getTime() > referenceDate.getTime() ? referenceDate : monthEnd;

    if (!history || history.length === 0) {
      return currentAmount;
    }

    const validEntry = history
      .filter(entry => this.toLocalDate(entry.startDate).getTime() <= lookupDate.getTime())
      .filter(entry => !entry.endDate || this.toLocalDate(entry.endDate).getTime() >= lookupDate.getTime())
      .sort((left, right) => this.toLocalDate(right.startDate).getTime() - this.toLocalDate(left.startDate).getTime())[0];

    return validEntry ? validEntry.amount : currentAmount;
  }

  private getDailyAmountForMonth(member: TontineMember, history: TontineMemberAmountHistory[], yearMonth: string): number {
    const [year, month] = yearMonth.split('-').map(Number);
    const lastDay = new Date(year, month, 0);
    const amount = this.getApplicableAmountForDate(history, lastDay, lastDay, member.amount || 0);
    return amount > 0 ? amount : 0;
  }

  private plusMonths(yearMonth: string, count: number): string {
    const [year, month] = yearMonth.split('-').map(Number);
    const date = new Date(year, month - 1 + count, 1);
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`;
  }

  private toLocalDate(value: string): Date {
    const ymd = toDateOnlyString(value);
    if (!ymd) {
      return new Date(NaN);
    }
    const [year, month, day] = ymd.split('-').map(Number);
    return new Date(year, month - 1, day);
  }
}
