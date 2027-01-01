/**
 * Modèles métier — Espace Client ELYKIA
 * @author Francis AHONSU
 */

// ─── STATUTS ────────────────────────────────────────────────────────────────

export type RecoveryStatus = 'INITIE' | 'VALIDE' | 'RETARD';
/** Statuts crédit/commande exposés par l'API customer (crédits actifs = INPROGRESS). */
export type OrderStatus    = 'INITIE' | 'VALIDE' | 'LIVRE' | 'INPROGRESS';
export type TontineDeliveryStatus =
  | 'SESSION_INPROGRESS'
  | 'PENDING'
  | 'ORDER_AWAITING'
  | 'VALIDATED'
  | 'READY'
  | 'DELIVERED'
  | 'SETTLED_NO_DELIVERY';
export type TontineSessionStatus = 'ACTIVE' | 'CLOSED' | 'ENDED';

// ─── TABLEAU DE BORD ────────────────────────────────────────────────────────

export interface CustomerDashboard {
  clientId: string;
  fullName: string;
  activeCreditCount: number;
  totalCreditAmount: number;
  totalPaidAmount: number;
  totalRemainingAmount: number;
  nextPaymentAmount: number;
  nextPaymentDate: string;
  /** ID du crédit pour initier le paiement (absent si aucune mise en attente). */
  nextPaymentCreditId?: string;
  nextInstallmentNumber?: number;
  progressPercent: number;
  recentActivities: CustomerActivity[];
  activationStatus?: string;
  idDocumentUploaded?: boolean;
  initialDepositStatus?: string;
}

export interface CustomerOnboardingStatus {
  clientId: string;
  fullName: string;
  phone: string;
  activationStatus: string;
  idDocumentUploaded: boolean;
  profilPhotoUrl?: string;
  cardPhotoUrl?: string;
  cardType?: string;
  cardID?: string;
  initialDepositStatus: string;
  initialDepositAmount?: number;
  activationRejectionReason?: string;
}

export interface CustomerInitialDepositRequest {
  mobileMoneyPhone: string;
  mobileMoneyAmount: number;
  mobileMoneyReference: string;
  notes?: string;
  paymentProofId?: number | null;
}

export interface CustomerInitialDeposit {
  id: number;
  clientId: number;
  mobileMoneyPhone: string;
  mobileMoneyAmount: number;
  mobileMoneyReference: string;
  notes?: string;
  status: string;
}

export interface CustomerActivity {
  id: string;
  type: 'RECOVERY' | 'ORDER' | 'DELIVERY';
  label: string;
  amount: number;
  date: string;
  status: RecoveryStatus | OrderStatus;
}

// ─── ACHATS / DISTRIBUTIONS ─────────────────────────────────────────────────

export interface CustomerPurchase {
  id: string;
  reference: string;
  totalAmount: number;
  paidAmount: number;
  remainingAmount: number;
  dailyPayment: number;
  startDate: string;
  endDate: string;
  status: OrderStatus;
  articleCount: number;
  items: CustomerPurchaseItem[];
  recoveries: CustomerRecovery[];
  installmentCount: number;
  paidInstallmentCount: number;
  lateInstallmentCount: number;
  initiatedInstallmentCount: number;
}

export interface CustomerPurchaseItem {
  articleId: string;
  articleName: string;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
}

// ─── RECOUVREMENTS ──────────────────────────────────────────────────────────

export interface CustomerRecovery {
  id: string;
  installmentNumber: number;
  amount: number;
  paymentDate: string;
  status: RecoveryStatus;
  mobileMoneyPhone?: string;
  mobileMoneyAmount?: number;
  mobileMoneyReference?: string;
  validatedAt?: string;
  validatedBy?: string;
}

export interface MobileMoneyPaymentRequest {
  distributionId: string;
  installmentNumber: number;
  expectedAmount: number;
  mobileMoneyPhone: string;
  mobileMoneyAmount: number;
  mobileMoneyReference: string;
  notes?: string;
  paymentProofId?: number | null;
}

export interface TontineMobileMoneyPaymentRequest {
  expectedAmount: number;
  mobileMoneyPhone: string;
  mobileMoneyAmount: number;
  mobileMoneyReference: string;
  notes?: string;
  paymentProofId?: number | null;
}

export interface MobileMoneyRecipient {
  collector?: string;
  collectorName?: string;
  mixxNumber?: string;
  moovNumber?: string;
  mixxUsesGlobalDefault?: boolean;
  moovUsesGlobalDefault?: boolean;
}

// ─── TONTINE ────────────────────────────────────────────────────────────────

export interface CustomerTontineContributionSummary {
  memberId: string;
  sessionYear: number;
  sessionName?: string;
  deliveryStatus: TontineDeliveryStatus;
  dailyStake: number;
  availableContribution: number;
  validatedMonths: number;
  currentMonthDays: number;
  registrationDate: string;
  sessionStartDate: string;
  sessionEndDate: string;
  sessionStatus: TontineSessionStatus;
  deliveryStatusLabel?: string;
  packId?: number;
  packName?: string;
  packPrice?: number;
  packProgressPercent?: number;
  packProgressStatus?: string;
  packProgressStatusLabel?: string;
  sessionMonthCount?: number;
  remainingSessionMonths?: number;
  progressPercent?: number;
  progressKind?: 'PACK' | 'SESSION';
}

export interface CustomerTontineMonthlySummary {
  month: string;
  year: number;
  count: number;
  totalAmount: number;
  equivalentDays: number;
  isFuture: boolean;
  isCurrent: boolean;
}

export interface CustomerTontineContributionDetail extends CustomerTontineContributionSummary {
  monthlySummaries: CustomerTontineMonthlySummary[];
}

export interface CustomerTontinePayment {
  id: string;
  reference?: string;
  amount: number;
  collectionDate: string;
  deliveryCollection: boolean;
  status: RecoveryStatus | 'VALIDE';
}

export interface CustomerTontinePaymentPage {
  items: CustomerTontinePayment[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CustomerTontineSession {
  pendingPackSlots?: CustomerPackChoiceSlot[] | null;
  available: boolean;
  id?: string;
  name?: string;
  kind?: string;
  year?: number;
  startDate?: string;
  endDate?: string;
  status?: TontineSessionStatus;
  joinable: boolean;
  alreadyMember: boolean;
  memberId?: string;
  pendingMembershipRequest?: boolean;
  pendingRequestId?: string | null;
  membershipFeeAmount?: number;
  membershipFeeStatus?: string | null;
  minDailyStake: number;
  sessionMonthCount?: number;
  remainingSessionMonths?: number;
}

export interface CustomerTontineInitialPaymentRequest {
  mobileMoneyPhone: string;
  mobileMoneyAmount: number;
  mobileMoneyReference: string;
  notes?: string;
  paymentProofId?: number | null;
}

export interface CustomerTontinePackItem {
  id: number;
  articleId: number;
  articleName: string;
  quantity: number;
  tontineUnitPrice: number;
  retailLineAmount: number;
  slotLabel?: string | null;
  customizable?: boolean;
  variants?: CustomerPackVariant[];
}

export interface CustomerPackVariant {
  articleId: number;
  articleName: string;
  sortOrder: number;
}

export interface CustomerPackChoice {
  packItemId: number;
  articleId: number;
}

/** Poste d'un pack avec l'article retenu. */
export interface CustomerPackChoiceSlot {
  packItemId: number;
  slotLabel: string;
  articleId: number;
  articleName?: string;
  defaultArticleId: number;
  variants: CustomerPackVariant[];
}

export interface CustomerTontineMemberPack {
  packId: number;
  packName: string | null;
  slots: CustomerPackChoiceSlot[];
  /** Faux dès qu'une commande existe. */
  editable: boolean;
}

export interface CustomerTontinePack {
  id: number;
  tontineSessionId: number;
  code: string;
  name: string;
  description?: string | null;
  retailValue: number;
  packPrice: number;
  discountAmount: number;
  associatedDailyStake: number;
  quota?: number | null;
  enrolledCount: number;
  items: CustomerTontinePackItem[];
}

export interface CustomerTontineJoinRequest {
  sessionId?: number;
  dailyStake: number;
  tontinePackId?: number;
  packChoices?: Array<{ packId: number; packItemId: number; articleId: number }>;
  initialPayment?: CustomerTontineInitialPaymentRequest;
  automaticInitialPayment?: { network: string; phone: string };
  membershipFeeAmount?: number;
}

export interface PaymentNetworkQuote {
  network: string;
  label: string;
  installmentAmount?: number;
  withdrawalFee?: number;
  gatewayFeeRate?: number;
  gatewayFee?: number;
  amountCharged?: number;
  unavailableReason?: string | null;
}

export interface PaymentCollectionOptions {
  mode: 'MANUAL' | 'AUTOMATIC' | 'BOTH';
  networks: PaymentNetworkQuote[];
}

export interface AutomaticPaymentRequest {
  purpose: 'CREDIT' | 'TONTINE';
  distributionId?: string;
  memberId?: number;
  installmentNumber?: number;
  amount: number;
  network: string;
  phone: string;
}

export interface AutomaticPaymentResult {
  submissionId: number;
  purpose: string;
  status: string;
  network?: string;
  installmentAmount?: number;
  withdrawalFee?: number;
  gatewayFeeRate?: number;
  gatewayFee?: number;
  amountCharged?: number;
  message?: string;
}

export interface CustomerTontineJoinResponse {
  memberId?: string | null;
  requestId?: string | null;
  requestStatus?: string | null;
  sessionYear: number;
  dailyStake: number;
  membershipFeeAmount?: number;
  membershipFeeStatus?: string | null;
  initialPaymentStatus?: string | null;
  automaticPaymentId?: number | null;
}

// ─── COMMANDES ──────────────────────────────────────────────────────────────

export interface CustomerArticle {
  id: string;
  name: string;
  commercialName?: string;
  displayName?: string;
  description?: string;
  category: string;
  creditSalePrice: number;
  imageUrl?: string;
  available: boolean;
}

export interface CustomerArticleSubstitute {
  articleId: number;
  name: string;
  commercialName?: string;
  creditSalePrice: number;
  availableQuantity: number;
}

export interface CustomerArticleType {
  type: string;
  label: string;
  totalQuantitySold: number;
}

export interface CartItem {
  article: CustomerArticle;
  quantity: number;
}

export type AdhesionType = 'PERSONAL' | 'BUSINESS' | 'EVENT';

export interface CustomerAdhesion {
  id: number;
  clientId: number;
  adhesionType: AdhesionType;
  status: string;
  adhesionFee: number;
  feeWaived: boolean;
  balance: number;
  creditCeiling: number;
  source: string;
}

export interface CustomerAdhesionSubmission {
  id: number;
  adhesionType: AdhesionType;
  requestKind: 'SUBSCRIBE' | 'TOP_UP';
  mobileMoneyAmount: number;
  mobileMoneyReference: string;
  status: string;
  rejectionReason?: string;
}

export interface CustomerAdhesionOverview {
  adhesions: CustomerAdhesion[];
  submissions: CustomerAdhesionSubmission[];
}

export interface OrderRequest {
  items: { articleId: string; quantity: number; substitutedFromArticleId?: number | null }[];
  deliveryAddress?: string;
  notes?: string;
  creditPurpose?: AdhesionType;
}

export interface OrderResponse {
  orderId: string;
  reference: string;
  status: OrderStatus;
  totalAmount: number;
  createdAt: string;
}

// ─── NOTIFICATIONS ──────────────────────────────────────────────────────────

export type CustomerNotificationType =
  | 'REGISTRATION_ACTIVATED'
  | 'REGISTRATION_REJECTED'
  | 'CREDIT_PAYMENT_VALIDATED'
  | 'CREDIT_PAYMENT_REJECTED'
  | 'TONTINE_PAYMENT_VALIDATED'
  | 'TONTINE_PAYMENT_REJECTED'
  | 'ORDER_STATUS_CHANGED'
  | 'TONTINE_CONTRIBUTION_REMINDER';

export interface CustomerNotification {
  id: number;
  type: CustomerNotificationType;
  entityId?: number;
  entityReference?: string;
  title: string;
  message: string;
  amount?: number;
  operationDate?: string;
  linkPath?: string;
  linkQuery?: string;
  read: boolean;
  createdAt?: string;
}

// ─── JUSTIFICATIF DE PAIEMENT ───────────────────────────────────────────────

export type PaymentProofOcrStatus = 'SUCCESS' | 'NO_REFERENCE' | 'FAILED' | 'UNAVAILABLE';

export interface CustomerPaymentProof {
  id: number;
  fileName: string;
  contentType: string;
  size: number;
  ocrStatus: PaymentProofOcrStatus;
  detectedReference?: string | null;
}

// ─── RÈGLES DE VALIDATION COMMUNES (RG-01) ──────────────────────────────────

export interface CustomerIdCardTypeRule {
  code: string;
  label: string;
  regexPattern?: string | null;
  minLength: number;
  maxLength: number;
  active: boolean;
}

export interface CustomerValidationRules {
  minAge: number;
  allowedPhonePrefixes: string[];
  forbiddenGenericPhones: string[];
  forbiddenGenericCardIds: string[];
  idCardTypes?: CustomerIdCardTypeRule[];
  idCardPhotoRequired: boolean;
  contactPersonRequired: boolean;
  activeCycleYear: number;
  strictValidationEnabled: boolean;
}

export type CustomerOrderStatus = 'PENDING' | 'ACCEPTED' | 'READY' | 'SOLD' | 'DENIED' | 'CANCEL';

export interface CustomerOrder {
  id: string;
  reference: string;
  status: CustomerOrderStatus;
  totalAmount: number;
  createdAt: string;
  articleCount: number;
  items?: { articleName: string; quantity: number; unitPrice: number; totalPrice: number }[];
  history?: { status: CustomerOrderStatus; at: string }[];
}
