import { SyncEntityType, SyncRecord } from '../sync-v2.models';

/**
 * Un exemple par type synchronisé, avec tous les champs que `MobileSyncHydratorService` envoie.
 * `nullable` liste les champs que le serveur peut envoyer à null.
 * Un nouveau type de synchro ne compile pas tant qu'il n'a pas son exemple ici.
 */
/** Exemples rangés dans l'ordre d'envoi du serveur (`BOOTSTRAP_ORDER`) : les parents d'abord. */
/** Les types `RM_*` et la demande d'annulation ne sont qu'envoyés : le téléphone ne les reçoit jamais. */
type SyncedType = Exclude<SyncEntityType, `RM_${string}` | 'TONTINE_COLLECTION_CANCEL_REQUEST'>;

interface Sample {
  table: string;
  payload: Record<string, unknown>;
  nullable: string[];
  children?: { table: string; parentColumn: string };
}

const uid = (n: number) => `0190f000-0000-7000-8000-${String(n).padStart(12, '0')}`;
const ARTICLE = uid(2);
const CLIENT = uid(5);
const AT = '2026-12-31T08:00:00Z';
const DAY = '2026-12-31';

export const SERVER_SAMPLES: Record<SyncedType, Sample> = {
  PARAMETER: { table: 'parameters', payload: { key: 'K', value: '1', description: 'd' }, nullable: ['value', 'description'] },
  ARTICLE: {
    table: 'articles',
    payload: {
      name: 'Riz', commercialName: 'Riz', marque: 'M', model: 'X', type: 'T', creditSalePrice: 100, sellingPrice: 90,
      warehouseOnHandQuantity: 1, warehouseReservedQuantity: 0, warehouseAvailableQuantity: 1, state: 'ENABLED',
      substitutes: [{ articleUid: uid(90), articleServerId: 90, sortOrder: 0 }]
    },
    nullable: ['marque', 'model', 'type', 'creditSalePrice', 'sellingPrice', 'state']
  },
  LOCALITY: { table: 'localities', payload: { name: 'Tokoin', isActive: true, createdAt: AT }, nullable: ['name', 'createdAt'] },
  COMMERCIAL_STOCK: {
    table: 'commercial_stock_items',
    payload: {
      articleUid: ARTICLE, articleServerId: 2, activityType: 'CREDIT', quantityRemaining: 3, unitPrice: 100,
      commercialUsername: 'comm1', updatedAt: AT
    },
    nullable: ['activityType', 'unitPrice', 'updatedAt']
  },
  CLIENT: {
    table: 'clients',
    payload: {
      firstname: 'Kofi', lastname: 'Doe', fullName: 'Kofi Doe', phone: '90000000', address: 'a', dateOfBirth: DAY,
      occupation: 'o', clientType: 'CLIENT', cardType: 'CNI', cardID: 'TG1', quarter: 'Tokoin', commercial: 'comm1',
      tontineCollector: 'comm1', latitude: 6.1, longitude: 1.2, mll: 'm', contactPersonName: 'n',
      contactPersonPhone: 'p', contactPersonAddress: 'a', code: 'C1', creditInProgress: false,
      businessCreditInProgress: false, businessCreditAuthorized: false, businessCreditAuthorizedBy: 'x',
      businessCreditAuthorizedAt: AT, profilPhotoUrl: 'u', cardPhotoUrl: 'u', profilPhotoThumbUrl: 'u',
      cardPhotoThumbUrl: 'u', activationStatus: 'ACTIVE', capturedAt: AT, lastRenewedAt: AT,
      phoneVerifiedWithClient: true, activeCycleYear: 2026, secretaryVerificationStatus: 'NOT_REQUIRED',
      createdAt: AT, creditAssignmentStatus: 'x', tontineAssignmentStatus: 'x'
    },
    nullable: ['firstname', 'lastname', 'phone', 'address', 'dateOfBirth', 'occupation', 'clientType', 'cardType',
      'cardID', 'quarter', 'commercial', 'tontineCollector', 'latitude', 'longitude', 'mll', 'code', 'capturedAt',
      'activationStatus', 'createdAt']
  },
  ACCOUNT: {
    table: 'accounts',
    payload: {
      accountNumber: 'A1', accountBalance: 0, status: 'ACTIF', clientUid: CLIENT, clientServerId: 5,
      commercialUsername: 'comm1', createdAt: AT
    },
    nullable: ['accountNumber', 'status', 'commercialUsername', 'createdAt']
  },
  DISTRIBUTION: {
    table: 'distributions',
    children: { table: 'distribution_items', parentColumn: 'distributionId' },
    payload: {
      reference: 'R', totalAmount: 100, paidAmount: 0, remainingAmount: 100, advance: 0, dailyPayment: 10,
      startDate: DAY, endDate: DAY, status: 'INPROGRESS', clientUid: CLIENT, clientServerId: 5,
      commercialUsername: 'comm1', creditPurpose: 'PERSONAL', carnetVerified: false, carnetVerifiedAt: AT,
      carnetVerifiedBy: 'x', createdAt: AT, articleCount: 1,
      items: [{ uid: uid(71), articleUid: ARTICLE, articleServerId: 2, quantity: 1, unitPrice: 100, totalPrice: 100,
        substitutedFromArticleId: null, substitutedFromArticleUid: null }]
    },
    nullable: ['reference', 'startDate', 'endDate', 'status', 'commercialUsername', 'creditPurpose', 'createdAt']
  },
  RECOVERY: {
    table: 'recoveries',
    payload: {
      amount: 10, paymentDate: AT, reference: 'R', distributionUid: uid(7), distributionServerId: 7,
      clientUid: CLIENT, clientServerId: 5, commercialUsername: 'comm1', isDefaultStake: false,
      reliquatGeneratedAmount: 0, reliquatUsedAmount: 0, operationConsentCode: 'x', confirmedAmount: 10, createdAt: AT
    },
    nullable: ['paymentDate', 'commercialUsername', 'operationConsentCode', 'confirmedAmount', 'createdAt']
  },
  ORDER: {
    table: 'orders',
    children: { table: 'order_items', parentColumn: 'orderId' },
    payload: {
      reference: 'ORD-9', totalAmount: 100, startDate: AT, status: 'PENDING', clientUid: CLIENT, clientServerId: 5,
      commercialUsername: 'comm1', operationConsentCode: 'x', confirmedAmount: 100, createdAt: AT, articleCount: 1,
      items: [{ uid: uid(72), articleUid: ARTICLE, articleServerId: 2, articleName: 'Riz', quantity: 1,
        unitPrice: 100, totalPrice: 100, substitutedFromArticleId: null }]
    },
    nullable: ['startDate', 'status', 'commercialUsername', 'operationConsentCode', 'confirmedAmount', 'createdAt']
  },
  RELIQUAT: {
    table: 'client_reliquats',
    payload: {
      clientUid: CLIENT, clientServerId: 5, totalAmount: 5, lastRecoveryId: uid(8), lastAccountedDate: DAY,
      commercialUsername: 'comm1'
    },
    nullable: ['lastRecoveryId', 'lastAccountedDate', 'commercialUsername']
  },
  TONTINE_SESSION: {
    table: 'tontine_sessions',
    payload: {
      year: 2026, name: 'S', code: 'S26', kind: 'ANNUAL', startDate: DAY, endDate: DAY, status: 'ACTIVE',
      totalCollected: 0, societyShareAdjustmentMode: 'x', membershipFeeStaff: 0, membershipFeeCustomerSpace: 0
    },
    nullable: ['name', 'code', 'kind', 'startDate', 'endDate', 'status', 'totalCollected',
      'societyShareAdjustmentMode', 'membershipFeeStaff', 'membershipFeeCustomerSpace']
  },
  TONTINE_PACK: {
    table: 'tontine_packs',
    children: { table: 'tontine_pack_items', parentColumn: 'packId' },
    payload: {
      tontineSessionUid: uid(11), tontineSessionServerId: 11, code: 'P', name: 'Pack', retailValue: 100,
      packPrice: 90, discountAmount: 10, associatedDailyStake: 1, quota: 5, enrolledCount: 0, status: 'PUBLISHED',
      enrollmentStartDate: DAY, enrollmentEndDate: DAY,
      items: [{ uid: uid(73), serverId: 73, slotLabel: 'Riz', defaultArticleUid: ARTICLE, defaultArticleServerId: 2,
        articleUid: ARTICLE, articleServerId: 2, articleName: 'Riz', quantity: 1, tontineUnitPrice: 90,
        retailLineAmount: 100, allocatedLineAmount: 90,
        variants: [{ articleUid: ARTICLE, articleServerId: 2, articleName: 'Riz', sortOrder: 0, tontineUnitPrice: 90 }] }]
    },
    nullable: ['code', 'name', 'retailValue', 'packPrice', 'discountAmount', 'associatedDailyStake', 'quota',
      'status', 'enrollmentStartDate', 'enrollmentEndDate']
  },
  TONTINE_MEMBER: {
    table: 'tontine_members',
    payload: {
      tontineSessionUid: uid(11), tontineSessionServerId: 11, clientUid: CLIENT, clientServerId: 5,
      commercialUsername: 'comm1', totalContribution: 0, deliveryStatus: 'PENDING', registrationDate: AT,
      frequency: 'DAILY', amount: 500, notes: 'n', operationConsentCode: 'x', societyShare: 0,
      availableContribution: 0, validatedMonths: 0, currentMonthDays: 0, societyShareOverride: 0,
      societyShareStatus: 'AUTO', societyShareLocked: false, societyShareComputed: 0, tontinePackId: 1,
      tontinePackUid: uid(12), formulaType: 'FREE', packName: 'Pack', packPrice: 90, membershipFeeAmount: 0,
      membershipFeeSource: 'x', packs: []
    },
    nullable: ['commercialUsername', 'deliveryStatus', 'registrationDate', 'frequency', 'amount', 'notes',
      'operationConsentCode', 'societyShareOverride', 'societyShareStatus', 'societyShareComputed',
      'tontinePackId', 'tontinePackUid', 'formulaType', 'packName', 'packPrice', 'membershipFeeAmount',
      'membershipFeeSource']
  },
  TONTINE_AMOUNT_HISTORY: {
    table: 'tontine_member_amount_history',
    payload: {
      tontineMemberUid: uid(13), tontineMemberServerId: 13, amount: 500, startDate: DAY, endDate: DAY,
      creationDate: AT
    },
    nullable: ['startDate', 'endDate', 'creationDate']
  },
  TONTINE_COLLECTION: {
    table: 'tontine_collections',
    payload: {
      tontineMemberUid: uid(13), tontineMemberServerId: 13, amount: 500, collectionDate: AT,
      commercialUsername: 'comm1', isDeliveryCollection: false, notes: 'n', operationConsentCode: 'x',
      confirmedAmount: 500, societyShareAmount: 0, contributionMonth: '2026-12', advanceToNextMonth: false,
      cotisationDate: DAY, receivedOn: DAY, deliveryReference: 'd'
    },
    nullable: ['collectionDate', 'commercialUsername', 'notes', 'operationConsentCode', 'confirmedAmount',
      'contributionMonth', 'cotisationDate', 'receivedOn', 'deliveryReference']
  },
  TONTINE_DELIVERY: {
    table: 'tontine_deliveries',
    children: { table: 'tontine_delivery_items', parentColumn: 'tontineDeliveryId' },
    payload: {
      reference: 'L', tontineMemberUid: uid(13), tontineMemberServerId: 13, commercialUsername: 'comm1',
      requestDate: AT, deliveryDate: AT, totalAmount: 90, status: 'PENDING', operationConsentCode: 'x',
      authenticityCode: 'x', plannedDeliveryDate: DAY,
      items: [{ uid: uid(74), articleUid: ARTICLE, articleServerId: 2, quantity: 1, unitPrice: 90, totalPrice: 90,
        substitutedFromArticleId: null, salePackMode: null, packCount: null, unitsPerPack: null, packLabel: null }]
    },
    nullable: ['reference', 'commercialUsername', 'requestDate', 'deliveryDate', 'status', 'operationConsentCode',
      'authenticityCode', 'plannedDeliveryDate']
  }
};

/** Identifiants auxquels les autres exemples se réfèrent. */
const RECORD_UIDS: Partial<Record<SyncedType, string>> = {
  ARTICLE, CLIENT, DISTRIBUTION: uid(7), TONTINE_SESSION: uid(11), TONTINE_PACK: uid(12), TONTINE_MEMBER: uid(13)
};

export function serverRecord(type: SyncedType, serverSeq: number, sparse = false): SyncRecord {
  const sample = SERVER_SAMPLES[type];
  const payload: Record<string, unknown> = { ...sample.payload };
  if (sparse) {
    sample.nullable.forEach(field => (payload[field] = null));
  }
  const index = Object.keys(SERVER_SAMPLES).indexOf(type) + 1;
  return { entityType: type, uid: RECORD_UIDS[type] ?? uid(1000 + index), serverId: index, serverSeq, payload } as SyncRecord;
}

export const SYNCED_TYPES = Object.keys(SERVER_SAMPLES) as SyncedType[];
