export const MOCK_SESSION = {
  token: 'e2e-mock-jwt-token',
  refreshToken: 'e2e-refresh',
  tokenType: 'Bearer',
  clientId: '42',
  fullName: 'Jean K. Mensah',
  phone: '90123456',
  expiresAt: new Date(Date.now() + 86_400_000).toISOString(),
  activationStatus: 'ACTIVE',
};

/** Numéro utilisé par le parcours E2E d'auto-inscription. */
export const E2E_REGISTER_PHONE = '70155169';

/** Code OTP mock affiché / saisi en E2E (Notification Hub court-circuité via window.__E2E__). */
export const E2E_MOCK_OTP_CODE = '123456';

export const MOCK_REGISTER_SESSION = {
  token: 'e2e-mock-jwt-pending',
  refreshToken: 'e2e-refresh-pending',
  tokenType: 'Bearer',
  clientId: '701',
  fullName: 'Awa Mensah',
  phone: E2E_REGISTER_PHONE,
  expiresAt: new Date(Date.now() + 86_400_000).toISOString(),
  activationStatus: 'PENDING',
};

export const MOCK_PURCHASE_ID = '101';

export const MOCK_DASHBOARD = {
  clientId: '42',
  fullName: 'Jean K. Mensah',
  activeCreditCount: 1,
  totalCreditAmount: 350_000,
  totalPaidAmount: 120_000,
  totalRemainingAmount: 230_000,
  nextPaymentAmount: 35_000,
  nextPaymentDate: '2026-06-20',
  nextPaymentCreditId: MOCK_PURCHASE_ID,
  nextInstallmentNumber: 3,
  progressPercent: 34.3,
  activationStatus: 'ACTIVE',
  idDocumentUploaded: true,
  initialDepositStatus: 'NONE',
  recentActivities: [
    {
      id: '1',
      type: 'RECOVERY',
      label: 'Mise #12 validée',
      amount: 35_000,
      date: '2026-06-17',
      status: 'VALIDE',
    },
  ],
};

export const MOCK_PURCHASES = [
  {
    id: MOCK_PURCHASE_ID,
    reference: 'CRD-2026-0101',
    totalAmount: 350_000,
    paidAmount: 120_000,
    remainingAmount: 230_000,
    dailyPayment: 35_000,
    startDate: '2026-01-15',
    endDate: '2026-12-15',
    status: 'LIVRE',
    articleCount: 2,
    items: [],
    recoveries: [],
    installmentCount: 12,
    paidInstallmentCount: 4,
    lateInstallmentCount: 0,
    initiatedInstallmentCount: 1,
  },
];

export const MOCK_PURCHASE_DETAIL = {
  ...MOCK_PURCHASES[0],
  items: [
    {
      articleId: 'a1',
      articleName: 'Téléviseur 32"',
      quantity: 1,
      unitPrice: 200_000,
      totalPrice: 200_000,
    },
    {
      articleId: 'a2',
      articleName: 'Réfrigérateur',
      quantity: 1,
      unitPrice: 150_000,
      totalPrice: 150_000,
    },
  ],
};

export const MOCK_RECOVERIES = [
  { id: 'r1', installmentNumber: 1, amount: 35_000, paymentDate: '2026-02-01', status: 'VALIDE' },
  { id: 'r2', installmentNumber: 2, amount: 35_000, paymentDate: '2026-03-01', status: 'VALIDE' },
  { id: 'r3', installmentNumber: 3, amount: 35_000, paymentDate: '2026-04-01', status: 'INITIE' },
  { id: 'r4', installmentNumber: 4, amount: 35_000, paymentDate: '2026-05-01', status: 'RETARD' },
];

export const MOCK_ARTICLES = [
  {
    id: 'art-1',
    name: 'Mixeur électrique',
    commercialName: 'ELECTRO: Philips Philips 500W',
    displayName: 'ELECTRO: Philips Philips 500W Mixeur électrique',
    category: 'ELECTRO',
    creditSalePrice: 45_000,
    available: true,
  },
  {
    id: 'art-2',
    name: 'Ventilateur',
    commercialName: 'ELECTRO: Binatone Binatone 16"',
    displayName: 'ELECTRO: Binatone Binatone 16" Ventilateur',
    category: 'ELECTRO',
    creditSalePrice: 28_000,
    available: true,
  },
];

export const MOCK_TOP_ARTICLE_TYPES = [
  { type: 'ELECTRO', label: 'ELECTRO', totalQuantitySold: 120 },
  { type: 'HUILE', label: 'HUILE', totalQuantitySold: 95 },
];

export const MOCK_ORDER_RESPONSE = {
  orderId: 'ord-99',
  reference: 'CMD-2026-0099',
  status: 'INITIE',
  totalAmount: 73_000,
  createdAt: '2026-06-18T12:00:00',
};

export const MOCK_NOTIFICATIONS = [
  {
    id: 1,
    type: 'REGISTRATION_ACTIVATED',
    title: 'Compte activé',
    message: 'Votre compte est activé. Bienvenue !',
    linkPath: '/dashboard',
    read: false,
    createdAt: '2026-09-27T10:00:00',
  },
];

export const MOCK_TONTINES = [
  {
    memberId: '77',
    sessionYear: 2026,
    deliveryStatus: 'SESSION_INPROGRESS',
    dailyStake: 1_000,
    totalContribution: 120_000,
    availableContribution: 112_000,
    validatedMonths: 4,
    currentMonthDays: 10,
    registrationDate: '2026-01-10T09:00:00',
    sessionStartDate: '2026-01-01',
    sessionEndDate: '2026-11-30',
    sessionStatus: 'ACTIVE',
    sessionMonthCount: 11,
    progressPercent: 36,
    progressKind: 'SESSION',
    deliveryStatusLabel: 'Session active',
  },
];

export const MOCK_TONTINE_DETAIL = {
  ...MOCK_TONTINES[0],
  monthlySummaries: [
    { month: 'Janvier', year: 2026, count: 2, totalAmount: 30_000, equivalentDays: 30, isFuture: false, isCurrent: false },
    { month: 'Fevrier', year: 2026, count: 1, totalAmount: 10_000, equivalentDays: 10, isFuture: false, isCurrent: false },
    { month: 'Mars', year: 2026, count: 0, totalAmount: 0, equivalentDays: 0, isFuture: false, isCurrent: false },
  ],
};

export const MOCK_TONTINE_PAYMENTS = {
  items: [
    {
      id: 'tp-1',
      reference: 'TCL-2026-001',
      amount: 10_000,
      collectionDate: '2026-02-12T10:00:00',
      deliveryCollection: false,
      status: 'VALIDE',
    },
  ],
  page: 0,
  size: 50,
  totalElements: 1,
  totalPages: 1,
};

export const MOCK_TONTINE_SESSION = {
  available: true,
  year: 2026,
  startDate: '2026-01-01',
  endDate: '2026-12-31',
  status: 'ACTIVE',
  joinable: false,
  alreadyMember: true,
  memberId: '77',
  minDailyStake: 100,
};

export const MOCK_TONTINE_SESSION_JOINABLE = {
  available: true,
  year: 2026,
  startDate: '2026-02-01',
  endDate: '2026-11-30',
  status: 'ACTIVE',
  joinable: true,
  alreadyMember: false,
  minDailyStake: 100,
};

export function jsonResponse(body: unknown, status = 200) {
  return {
    status,
    contentType: 'application/json',
    body: JSON.stringify(body),
  };
}
