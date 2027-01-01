import { MockData } from './mock-data';

function pathnameOf(apiPath: string): string {
  return apiPath.split('?')[0] ?? apiPath;
}

function findMockKeyByPathPrefix(pathPrefix: string): string | undefined {
  return Object.keys(MockData).find((key) => pathnameOf(key) === pathPrefix || key.startsWith(pathPrefix));
}

function findAccountsMockKey(): string | undefined {
  return Object.keys(MockData).find((key) => key.startsWith('/api/v1/accounts/by-commercial'));
}

/**
 * Replays a paginated mock for any page/size query (e.g. client PAGE_SIZE=200 in the app).
 */
function adaptPagedResponse(mock: Record<string, unknown>, apiPath: string): Record<string, unknown> {
  const url = new URL(apiPath, 'http://localhost');
  const page = Number(url.searchParams.get('page') ?? '0');
  const size = Number(url.searchParams.get('size') ?? '20');
  const source = (mock['data'] as Record<string, unknown>) ?? mock;
  const allContent = (source['content'] as unknown[]) ?? [];
  const totalElements =
    ((source['page'] as Record<string, number> | undefined)?.totalElements as number | undefined) ??
    allContent.length;
  const totalPages = Math.max(1, Math.ceil(totalElements / size));
  const content = page === 0 ? allContent : [];

  return {
    ...mock,
    data: {
      content,
      page: {
        size,
        number: page,
        totalElements,
        totalPages: content.length > 0 ? Math.max(1, Math.ceil(totalElements / size)) : totalPages,
      },
    },
  };
}

/** Catalogue complet utilisé par la commande tontine (GET /articles/enabled/all). */
function enabledArticlesFromCatalogueMock(): unknown[] {
  const mock = MockData['/api/v1/articles?page=0&size=1000'];
  const content = mock?.data?.content;
  return Array.isArray(content) ? content : [];
}

function paginatedTotal(keyPrefix: string): number {
  const key = Object.keys(MockData).find((candidate) => candidate.startsWith(keyPrefix));
  if (!key) {
    return 0;
  }
  return (MockData[key]?.data?.page?.totalElements as number | undefined) ?? 0;
}

/** Seed used by @smoke tontine delivery order scenarios (S1 / S2). Mutable for post-write refresh. */
const E2E_TONTINE_DELIVERY_MEMBERS: Array<Record<string, unknown>> = [
  {
    id: 91001,
    client: {
      id: 29,
      firstname: 'BOBO',
      lastname: 'DIOUF',
      fullName: 'BOBO DIOUF',
      phone: '90934343',
      collector: 'COM002',
      quarter: 'AGBODI KOKLO',
    },
    commercialUsername: 'COM002',
    totalContribution: 100000,
    availableContribution: 90000,
    societyShare: 10000,
    deliveryStatus: 'SESSION_INPROGRESS',
    registrationDate: '2026-02-01T00:00:00',
    frequency: 'WEEKLY',
    amount: 5000,
  },
  {
    id: 91002,
    client: {
      id: 4,
      firstname: 'VITOR',
      lastname: 'NOUHNA',
      fullName: 'VITOR NOUHNA',
      phone: '97779988',
      collector: 'COM002',
      quarter: 'DEVANT 1er PONT',
    },
    commercialUsername: 'COM002',
    totalContribution: 100000,
    availableContribution: 90000,
    societyShare: 10000,
    deliveryStatus: 'SESSION_INPROGRESS',
    registrationDate: '2026-02-01T00:00:00',
    frequency: 'WEEKLY',
    amount: 5000,
  },
];

/** Le téléphone n'affiche que l'édition de l'année en cours. */
const E2E_YEAR = new Date().getFullYear();

/** CLOSED annual session used by @smoke delivery scenarios (remise / livraison directe). */
const E2E_TONTINE_SESSION: Record<string, unknown> = {
  id: 1,
  year: E2E_YEAR,
  name: `Session ${E2E_YEAR}`,
  kind: 'ANNUAL',
  startDate: `${E2E_YEAR}-02-01`,
  endDate: `${E2E_YEAR}-11-30`,
  status: 'CLOSED',
  memberCount: E2E_TONTINE_DELIVERY_MEMBERS.length,
  totalCollected: 200000,
};

function findE2eMember(memberId: number): Record<string, unknown> | undefined {
  return E2E_TONTINE_DELIVERY_MEMBERS.find((member) => member.id === memberId);
}

function markE2eMemberDelivery(
  memberId: number,
  status: 'PENDING' | 'DELIVERED',
  deliveryId: number
): void {
  const member = findE2eMember(memberId);
  if (!member) {
    return;
  }
  member.deliveryStatus = status;
  member.delivery = {
    id: deliveryId,
    tontineMemberId: memberId,
    requestDate: '2026-09-18T10:00:00',
    deliveryDate: status === 'DELIVERED' ? '2026-09-18T10:05:00' : '2026-09-18T10:00:00',
    totalAmount: 5000,
    status,
    items: [
      {
        id: deliveryId * 10,
        articleId: 11,
        quantity: 1,
        unitPrice: 5000,
        totalPrice: 5000,
      },
    ],
  };
}
const E2E_TONTINE_STOCKS = [
  {
    id: 88001,
    commercial: 'COM002',
    articleId: 11,
    articleName: 'Article E2E Tontine',
    unitPrice: 5000,
    totalQuantity: 50,
    availableQuantity: 50,
    distributedQuantity: 0,
    year: E2E_YEAR,
    tontineSessionId: 1,
  },
  // Premier article du catalogue (tri commercialName) : BEURRE BLUE BAND.
  // Nom trié après « Article E2E » pour ne pas changer la carte stock du scénario direct.
  {
    id: 88002,
    commercial: 'COM002',
    articleId: 33,
    articleName: 'ZZ Stock commande catalogue',
    unitPrice: 700,
    totalQuantity: 50,
    availableQuantity: 50,
    distributedQuantity: 0,
    year: E2E_YEAR,
    tontineSessionId: 1,
  },
];

const E2E_TONTINE_COLLECTIONS = [
  {
    id: 50101,
    tontineMemberId: 91001,
    amount: 100000,
    collectionDate: '2026-03-15T00:00:00',
    societyShareAmount: 10000,
    contributionMonth: '2026-03-01',
    commercialUsername: 'COM002',
    advanceToNextMonth: false,
  },
  {
    id: 50102,
    tontineMemberId: 91002,
    amount: 100000,
    collectionDate: '2026-03-15T00:00:00',
    societyShareAmount: 10000,
    contributionMonth: '2026-03-01',
    commercialUsername: 'COM002',
    advanceToNextMonth: false,
  },
];

function buildDataSummary(commercial: string): Record<string, unknown> {
  const clientsKey = findMockKeyByPathPrefix(`/api/v1/clients/by-commercial/${commercial}`);
  const totalClients = clientsKey ? ((MockData[clientsKey]?.data?.page?.totalElements as number) ?? 0) : 0;

  const localitiesMock = MockData['/api/v1/localities/all'];
  const totalLocalities = Array.isArray(localitiesMock?.data) ? localitiesMock.data.length : 0;

  const recoveriesMock = MockData[`/api/v1/mobiles/credit-timelines/${commercial}`];
  const totalRecoveries = Array.isArray(recoveriesMock?.data) ? recoveriesMock.data.length : 0;

  return {
    status: 'OK',
    statusCode: 200,
    message: 'default.message.success',
    service: 'MOCK-SERVICE',
    data: {
      commercialUsername: commercial,
      generatedAt: '2026-07-17T00:00:00.000Z',
      totalClients,
      totalDistributions: paginatedTotal(`/api/v1/credits/by-commercial/${commercial}`),
      totalRecoveries,
      totalTontineMembers: E2E_TONTINE_DELIVERY_MEMBERS.length,
      totalTontineCollections: E2E_TONTINE_COLLECTIONS.length,
      totalTontineDeliveries: 0,
      totalArticles: paginatedTotal('/api/v1/articles'),
      totalLocalities,
      totalStockOutputs: 0,
      totalAccounts: paginatedTotal('/api/v1/accounts/by-commercial'),
      totalTontineStockItems: E2E_TONTINE_STOCKS.length,
      totalTontineStockAvailable: E2E_TONTINE_STOCKS.reduce((sum, s) => sum + s.availableQuantity, 0),
      totalCommercialStockItems: 0,
      totalCommercialStockRemaining: 0,
    },
  };
}

export function resolveMockResponse(apiPath: string, method: string): unknown {
  if (MockData[apiPath]) {
    return MockData[apiPath];
  }

  const pathname = pathnameOf(apiPath);

  if (method === 'POST' && pathname.includes('/auth/signin')) {
    const loginPath = Object.keys(MockData).find((key) => key.includes('/auth/signin'));
    return loginPath ? MockData[loginPath] : null;
  }

  const clientsMatch = pathname.match(/^\/api\/v1\/clients\/by-commercial\/([^/]+)$/);
  if (clientsMatch && method === 'GET') {
    const mockKey = findMockKeyByPathPrefix(`/api/v1/clients/by-commercial/${clientsMatch[1]!}`);
    if (mockKey) {
      return adaptPagedResponse(MockData[mockKey], apiPath);
    }
  }

  if (pathname === '/api/v1/accounts/by-commercial' && method === 'GET') {
    const mockKey = findAccountsMockKey();
    if (mockKey) {
      return adaptPagedResponse(MockData[mockKey], apiPath);
    }
  }

  const summaryMatch = pathname.match(/^\/api\/v1\/mobiles\/data-summary\/([^/]+)$/);
  if (summaryMatch && method === 'GET') {
    return buildDataSummary(summaryMatch[1]!);
  }

  if (pathname === '/api/v1/articles/enabled/all' && method === 'GET') {
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: enabledArticlesFromCatalogueMock(),
    };
  }

  if (pathname === '/api/v1/articles/enabled' && method === 'GET') {
    return adaptPagedResponse(
      {
        status: 'OK',
        statusCode: 200,
        message: 'default.message.success',
        service: 'MOCK-SERVICE',
        data: {
          content: enabledArticlesFromCatalogueMock(),
          page: {
            size: 20,
            number: 0,
            totalElements: enabledArticlesFromCatalogueMock().length,
            totalPages: 1,
          },
        },
      },
      apiPath
    );
  }

  const overduePreviewMatch = pathname.match(/^\/api\/v1\/tontines\/members\/(\d+)\/overdue-credit-preview$/);
  if (overduePreviewMatch && method === 'GET') {
    const member = findE2eMember(Number(overduePreviewMatch[1]));
    const available = Number(member?.['availableContribution'] ?? 0);
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: {
        memberId: Number(overduePreviewMatch[1]),
        availableContribution: available,
        totalOverdueRemaining: 0,
        amountToSettle: 0,
        remainingForDelivery: available,
        canDeliverGoods: true,
      },
    };
  }

  if (pathname === '/api/parameters/enabled/CLIENT_SECRETARY_VERIFICATION_REQUIRED' && method === 'GET') {
    return false;
  }

  if (pathname === '/api/parameters/enabled/CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION' && method === 'GET') {
    return true;
  }

  if (pathname === '/api/v1/tontines/members' && method === 'GET') {
    return adaptPagedResponse(
      {
        status: 'OK',
        statusCode: 200,
        message: 'default.message.success',
        service: 'MOCK-SERVICE',
        data: {
          content: E2E_TONTINE_DELIVERY_MEMBERS,
          page: {
            size: 20,
            number: 0,
            totalElements: E2E_TONTINE_DELIVERY_MEMBERS.length,
            totalPages: 1,
          },
        },
      },
      apiPath
    );
  }

  if (pathname === '/api/v1/tontines/sessions/operational' && method === 'GET') {
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: [E2E_TONTINE_SESSION],
    };
  }

  if (pathname === '/api/v1/tontines/sessions/current' && method === 'GET') {
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: E2E_TONTINE_SESSION,
    };
  }

  if (pathname === '/api/v1/tontines/stock' && method === 'GET') {
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: {
        content: E2E_TONTINE_STOCKS,
        page: {
          size: E2E_TONTINE_STOCKS.length,
          number: 0,
          totalElements: E2E_TONTINE_STOCKS.length,
          totalPages: 1,
        },
      },
    };
  }

  if (pathname === '/api/v1/tontines/deliveries/distribute' && method === 'POST') {
    markE2eMemberDelivery(91001, 'DELIVERED', 92001);
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: {
        id: 92001,
        tontineMemberId: 91001,
        reference: 'TNT-E2E-DIR',
        totalAmount: 5000,
        status: 'DELIVERED',
        deliveryStatus: 'DELIVERED',
        requestDate: '2026-09-18T10:00:00',
        deliveryDate: '2026-09-18T10:05:00',
      },
    };
  }

  if (pathname === '/api/v1/tontines/deliveries' && method === 'POST') {
    markE2eMemberDelivery(91002, 'PENDING', 92002);
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: {
        id: 92002,
        tontineMemberId: 91002,
        reference: 'TNT-E2E-ORD',
        totalAmount: 5000,
        status: 'PENDING',
        deliveryStatus: 'PENDING',
        requestDate: '2026-09-18T10:00:00',
        deliveryDate: '2026-09-18T10:00:00',
      },
    };
  }

  const deliverMatch = pathname.match(/^\/api\/v1\/tontines\/deliveries\/(\d+)\/deliver$/);
  if (deliverMatch && method === 'PATCH') {
    markE2eMemberDelivery(91002, 'DELIVERED', Number(deliverMatch[1]));
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: {
        id: Number(deliverMatch[1]),
        tontineMemberId: 91002,
        reference: 'TNT-E2E-ORD',
        totalAmount: 5000,
        status: 'DELIVERED',
        deliveryStatus: 'DELIVERED',
        requestDate: '2026-09-18T10:00:00',
        deliveryDate: '2026-09-18T11:00:00',
      },
    };
  }

  if (pathname === '/api/v1/tontines/collections' && method === 'GET') {
    return adaptPagedResponse(
      {
        status: 'OK',
        statusCode: 200,
        message: 'default.message.success',
        service: 'MOCK-SERVICE',
        data: {
          content: E2E_TONTINE_COLLECTIONS,
          page: {
            size: 20,
            number: 0,
            totalElements: E2E_TONTINE_COLLECTIONS.length,
            totalPages: 1,
          },
        },
      },
      apiPath
    );
  }

  if (pathname === '/api/v1/tontines/collections' && method === 'POST') {
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: {
        id: 501,
        amount: 5000,
        collectionDate: '2026-03-15T00:00:00',
        societyShareAmount: 1000,
        contributionMonth: '2026-03-01',
        advanceToNextMonth: false,
      },
    };
  }

  if (pathname === '/api/v1/mobiles/reliquats' && method === 'GET') {
    return {
      status: 'OK',
      statusCode: 200,
      message: 'default.message.success',
      service: 'MOCK-SERVICE',
      data: { content: [] },
    };
  }

  const syncV2 = resolveSyncV2Mock(apiPath, method);
  if (syncV2 !== undefined) {
    return syncV2;
  }

  return undefined;
}

const SYNC_V2_BOOTSTRAP_ORDER = [
  'PARAMETER',
  'ARTICLE',
  'LOCALITY',
  'COMMERCIAL_STOCK',
  'CLIENT',
  'ACCOUNT',
  'DISTRIBUTION',
  'RECOVERY',
  'ORDER',
  'RELIQUAT',
  'TONTINE_SESSION',
  'TONTINE_PACK',
  'TONTINE_MEMBER',
  'TONTINE_AMOUNT_HISTORY',
  'TONTINE_COLLECTION',
  'TONTINE_DELIVERY',
];

function syncRecord(entityType: string, serverId: number, payload: Record<string, unknown>) {
  return {
    entityType,
    uid: String(serverId),
    serverId,
    serverSeq: 1,
    payload,
  };
}

function syncV2Envelope(data: unknown) {
  return {
    status: 'OK',
    statusCode: 200,
    message: 'default.message.success',
    service: 'MOCK-SERVICE',
    data,
  };
}

function bootstrapItems(entityType: string | null): unknown[] {
  if (entityType === 'ARTICLE') {
    const byId = new Map<number, Record<string, unknown>>();
    for (const article of enabledArticlesFromCatalogueMock() as Array<Record<string, unknown>>) {
      const id = Number(article['id']);
      if (Number.isFinite(id)) {
        byId.set(id, article);
      }
    }
    for (const stock of E2E_TONTINE_STOCKS) {
      if (!byId.has(stock.articleId)) {
        byId.set(stock.articleId, {
          id: stock.articleId,
          name: stock.articleName,
          commercialName: stock.articleName,
          creditSalePrice: stock.unitPrice,
          sellingPrice: stock.unitPrice,
          state: 'ENABLED',
        });
      }
    }
    return [...byId.values()].map((article) =>
      syncRecord('ARTICLE', Number(article['id']), {
        name: article['name'],
        commercialName: article['commercialName'] ?? article['name'],
        marque: article['marque'] ?? null,
        model: article['model'] ?? null,
        type: article['type'] ?? null,
        creditSalePrice: article['creditSalePrice'] ?? 0,
        sellingPrice: article['sellingPrice'] ?? article['creditSalePrice'] ?? 0,
        state: article['state'] ?? 'ENABLED',
      })
    );
  }
  if (entityType === 'CLIENT') {
    return E2E_TONTINE_DELIVERY_MEMBERS.map((member) => {
      const client = member['client'] as Record<string, unknown>;
      return syncRecord('CLIENT', Number(client['id']), {
        firstname: client['firstname'],
        lastname: client['lastname'],
        fullName: client['fullName'],
        phone: client['phone'],
        quarter: client['quarter'],
        commercial: client['collector'],
        tontineCollector: client['collector'],
      });
    });
  }
  if (entityType === 'COMMERCIAL_STOCK') {
    return E2E_TONTINE_STOCKS.map((stock) =>
      syncRecord('COMMERCIAL_STOCK', stock.id, {
        articleUid: String(stock.articleId),
        quantityRemaining: stock.availableQuantity,
        commercialUsername: stock.commercial,
        unitPrice: stock.unitPrice,
        activityType: 'TONTINE',
      })
    );
  }
  if (entityType === 'TONTINE_SESSION') {
    return [
      syncRecord('TONTINE_SESSION', Number(E2E_TONTINE_SESSION['id']), {
        year: E2E_TONTINE_SESSION['year'],
        name: E2E_TONTINE_SESSION['name'],
        kind: E2E_TONTINE_SESSION['kind'],
        startDate: E2E_TONTINE_SESSION['startDate'],
        endDate: E2E_TONTINE_SESSION['endDate'],
        status: E2E_TONTINE_SESSION['status'],
        totalCollected: E2E_TONTINE_SESSION['totalCollected'],
      }),
    ];
  }
  if (entityType === 'TONTINE_MEMBER') {
    return E2E_TONTINE_DELIVERY_MEMBERS.map((member) => {
      const client = member['client'] as Record<string, unknown>;
      return syncRecord('TONTINE_MEMBER', Number(member['id']), {
        tontineSessionUid: '1',
        clientUid: String(client['id']),
        commercialUsername: member['commercialUsername'],
        totalContribution: member['totalContribution'],
        availableContribution: member['availableContribution'],
        societyShare: member['societyShare'],
        deliveryStatus: member['deliveryStatus'],
        registrationDate: member['registrationDate'],
        frequency: member['frequency'],
        amount: member['amount'],
      });
    });
  }
  return [];
}

function resolveSyncV2Mock(apiPath: string, method: string): unknown {
  const pathname = pathnameOf(apiPath);
  const url = new URL(apiPath, 'http://localhost');
  if (pathname === '/api/v2/mobile/sync/capabilities' && method === 'GET') {
    return syncV2Envelope({
      protocolVersion: 2,
      retentionDays: 35,
      historyWindowDays: 35,
      maxBatchSize: 300,
      latestCursor: 1,
      serverTimeUtc: '2026-12-28T00:00:00Z',
      bootstrapOrder: SYNC_V2_BOOTSTRAP_ORDER,
    });
  }
  if (pathname === '/api/v2/mobile/sync/bootstrap' && method === 'GET') {
    const entityType = url.searchParams.get('entityType');
    return syncV2Envelope({
      entityType,
      snapshotCursor: 1,
      items: bootstrapItems(entityType),
      nextAfterId: null,
      hasMore: false,
      serverTimeUtc: '2026-12-28T00:00:00Z',
    });
  }
  if (pathname === '/api/v2/mobile/sync/pull' && method === 'GET') {
    return syncV2Envelope({
      nextCursor: 1,
      hasMore: false,
      upserts: [],
      deletes: [],
      serverTimeUtc: '2026-12-28T00:00:00Z',
    });
  }
  if (pathname === '/api/v2/mobile/sync/push' && method === 'POST') {
    return applySyncV2PushMock(null);
  }
  if (pathname === '/api/v2/commercial-stocks/positions' && method === 'GET') {
    const activityType = url.searchParams.get('activityType') ?? 'CREDIT';
    if (activityType !== 'TONTINE') {
      return [];
    }
    return E2E_TONTINE_STOCKS.map((stock) => ({
      articleId: stock.articleId,
      quantityOnHand: stock.availableQuantity,
      currentSaleUnitPrice: stock.unitPrice,
    }));
  }
  return undefined;
}

let rejectReplaceItemsMessage: string | null = null;

export function rejectNextTontineItemReplace(message: string): void {
  rejectReplaceItemsMessage = message;
}

export function applySyncV2PushMock(rawBody: string | null): unknown {
  let mutations: Array<Record<string, unknown>> = [];
  if (rawBody) {
    try {
      const parsed = JSON.parse(rawBody) as { mutations?: Array<Record<string, unknown>> };
      mutations = Array.isArray(parsed.mutations) ? parsed.mutations : [];
    } catch {
      mutations = [];
    }
  }
  const results = mutations.map((mutation, index) => {
    const payload = (mutation['payload'] as Record<string, unknown> | undefined) ?? {};
    const operation = String(mutation['operation'] ?? '');
    const memberUid = String(payload['tontineMemberUid'] ?? mutation['dependsOnUid'] ?? '');
    const memberId = Number(memberUid);
    const deliveryId = 92000 + index + 1;
    if (mutation['aggregateType'] === 'TONTINE_DELIVERY' && Number.isFinite(memberId)) {
      if (operation === 'CREATE_AND_DELIVER' || operation === 'DELIVER') {
        markE2eMemberDelivery(memberId, 'DELIVERED', deliveryId);
      } else if (operation === 'CREATE') {
        markE2eMemberDelivery(memberId, 'PENDING', deliveryId);
      }
    }
    if (operation === 'REPLACE_ITEMS' && rejectReplaceItemsMessage) {
      const message = rejectReplaceItemsMessage;
      rejectReplaceItemsMessage = null;
      return {
        mutationId: mutation['mutationId'],
        status: 'REJECTED',
        uid: mutation['aggregateUid'],
        serverId: null,
        serverSeq: null,
        canonicalEntity: null,
        errorCode: 'CEILING',
        errorMessage: message,
        existingEntityUid: null,
        mergedFields: [],
        serverOverriddenFields: [],
      };
    }
    const status = operation === 'CREATE' || operation === 'REPLACE_ITEMS' ? 'PENDING' : 'DELIVERED';
    return {
      mutationId: mutation['mutationId'],
      status: 'APPLIED',
      uid: mutation['aggregateUid'],
      serverId: deliveryId,
      serverSeq: 2,
      canonicalEntity: {
        entityType: mutation['aggregateType'],
        uid: mutation['aggregateUid'],
        serverId: deliveryId,
        serverSeq: 2,
        payload: {
          ...payload,
          status,
          deliveryDate: status === 'DELIVERED' ? '2026-09-18T10:05:00' : null,
          commercialUsername: 'COM002',
        },
      },
      errorCode: null,
      errorMessage: null,
      existingEntityUid: null,
      mergedFields: [],
      serverOverriddenFields: [],
    };
  });
  return syncV2Envelope({
    serverTimeUtc: '2026-12-28T00:00:00Z',
    latestCursor: 2,
    results,
  });
}
