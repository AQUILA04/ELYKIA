package com.optimize.elykia.shared.security;

public class UserPermissionConstant {
    private UserPermissionConstant() {
        // Default Constructor
    }

    public static final String SU = "ROLE_ROOT";
    public static final String MANAGER = "ROLE_MANAGER";
    public static final String ADMIN = "ROLE_ADMIN";
    public static final String GESTIONNAIRE = "ROLE_GESTIONNAIRE";
    public static final String PROMOTER = "ROLE_PROMOTER";

    public static final String EDIT_ARTICLE = "ROLE_EDIT_ARTICLE";
    public static final String CONSULT_ARTICLE = "ROLE_CONSULT_ARTICLE";
    public static final String VIEW_ARTICLE_RESERVATIONS = "ROLE_VIEW_ARTICLE_RESERVATIONS";
    public static final String DEL_ARTICLE = "ROLE_DEL_ARTICLE";

    public static final String EDIT_CLIENT = "ROLE_EDIT_CLIENT";
    public static final String CONSULT_CLIENT = "ROLE_CONSULT_CLIENT";
    public static final String DEL_CLIENT = "ROLE_DEL_CLIENT";

    public static final String EDIT_LOCALITY = "ROLE_EDIT_LOCALITY";
    public static final String CONSULT_LOCALITY = "ROLE_LOCALITY";
    public static final String DEL_LOCALITY = "ROLE_DEL_LOCALITY";

    public static final String EDIT_ACCOUNT = "ROLE_EDIT_ACCOUNT";
    public static final String CONSULT_ACCOUNT = "ROLE_ACCOUNT";
    public static final String DEL_ACCOUNT = "ROLE_DEL_ACCOUNT";

    public static final String EDIT_PROMOTER = "ROLE_EDIT_PROMOTER";
    public static final String CONSULT_PROMOTER = "ROLE_PROMOTER";
    public static final String DEL_PROMOTER = "ROLE_DEL_PROMOTER";

    public static final String OPEN_ACCOUNTING_DAY = "ROLE_OPEN_ACCOUNTING_DAY";
    public static final String CLOSE_ACCOUNTING_DAY = "ROLE_CLOSE_ACCOUNTING_DAY";
    public static final String CONSULT_OPEN_ACCOUNTING_DAY = "ROLE_CONSULT_OPEN_ACCOUNTING_DAY";

    public static final String EDIT_CREDIT = "ROLE_EDIT_CREDIT";
    public static final String CONSULT_CREDIT = "ROLE_CONSULT_CREDIT";
    public static final String DEL_CREDIT = "ROLE_DEL_CREDIT";
    public static final String VALIDATE_CREDIT = "ROLE_VALIDATE_CREDIT";
    public static final String START_CREDIT = "ROLE_START_CREDIT";


    public static final String EDIT_TONTINE = "ROLE_EDIT_TONTINE";
    public static final String CONSULT_TONTINE = "ROLE_CONSULT_TONTINE";
    public static final String DEL_TONTINE = "ROLE_DEL_TONTINE";

    public static final String EDIT_USER = "ROLE_EDIT_USER";
    public static final String CONSULT_USER = "ROLE_CONSULT_USER";
    public static final String DEL_USER = "ROLE_DEL_USER";

    public static final String OPEN_CASH_DESK = "ROLE_OPEN_CASH_DESK";
    public static final String CONSULT_DASHBOARD = "ROLE_CONSULT_DASHBOARD";
    public static final String CLOSE_CASH_DESK = "ROLE_CLOSE_CASH_DESK";
    public static final String SHOW_PURCHASE_PRICE = "ROLE_SHOW_PURCHASE_PRICE";

    public static final String AGENCY_DEPOSIT_CONSULT = "ROLE_CONSULT_AGENCY_DEPOSIT";
    public static final String AGENCY_DEPOSIT_EDIT = "ROLE_EDIT_AGENCY_DEPOSIT";
    public static final String AGENCY_DEPOSIT_DEL = "ROLE_DEL_AGENCY_DEPOSIT";

    public static final String AGENCY_REPORT_CONSULT = "ROLE_CONSULT_AGENCY_REPORT";
    public static final String AGENCY_REPORT_EDIT = "ROLE_EDIT_AGENCY_REPORT";
    public static final String AGENCY_REPORT_DEL = "ROLE_DEL_AGENCY_REPORT";

    public static final String RECOVERY_MANAGER = "ROLE_RECOVERY_MANAGER";

    public static final String STOREKEEPER = "ROLE_STOREKEEPER";

    public static final String STOREKEEPER_DASHBOARD = "ROLE_STOREKEEPER_DASHBOARD";

    public static final String REPORT = "ROLE_REPORT";

    public static final String AI_CHAT = "ROLE_AI_CHAT";
    public static final String AI_REPORT = "ROLE_AI_REPORT";

    public static final String CONSULT_TONTINE_COLLECTION_RESET = "ROLE_CONSULT_TONTINE_COLLECTION_RESET";

    /** Archivage PDF et réinitialisation des collectes tontine (ADMIN uniquement). */
    public static final String RESET_TONTINE_COLLECTIONS = "ROLE_RESET_TONTINE_COLLECTIONS";
    public static final String CANCEL_TONTINE_COLLECTION = "ROLE_CANCEL_TONTINE_COLLECTION";
    public static final String TONTINE_MEMBER_PDF = "ROLE_TONTINE_MEMBER_PDF";
    /** Marquage « carnet vérifié » tontine (chef de recouvrement par défaut, pas les commerciaux). */
    public static final String TONTINE_CARNET_VERIFY = "ROLE_TONTINE_CARNET_VERIFY";
    /** Modification de la date d'adhésion d'un membre de tontine (admin et super admin par défaut). */
    public static final String EDIT_TONTINE_ADHESION_DATE = "ROLE_EDIT_TONTINE_ADHESION_DATE";
    /** Marquage « carnet vérifié » crédit (chef de recouvrement par défaut, pas les commerciaux). */
    public static final String CREDIT_CARNET_VERIFY = "ROLE_CREDIT_CARNET_VERIFY";

    /** Annulation d'un recouvrement crédit (ADMIN uniquement). */
    public static final String CANCEL_RECOVERY = "ROLE_CANCEL_RECOVERY";

    /** Annulation (suppression) d'une dépense non rattachée à une remise. ADMIN et SUPER_ADMIN par défaut. */
    public static final String CANCEL_EXPENSE = "ROLE_CANCEL_EXPENSE";

    /** Annulation d'une demande de sortie déjà validée, tant qu'elle n'est pas livrée. GESTIONNAIRE et STOREKEEPER par défaut. */
    public static final String VIEW_TONTINE_SOCIETY_SHARE = "ROLE_VIEW_TONTINE_SOCIETY_SHARE";
    /** Rendre une part société réajustée au calcul automatique. */
    public static final String RESET_TONTINE_SOCIETY_SHARE = "ROLE_RESET_TONTINE_SOCIETY_SHARE";
    public static final String CANCEL_VALIDATED_STOCK_REQUEST = "ROLE_CANCEL_VALIDATED_STOCK_REQUEST";

    public static final String CREATE_INVENTORY = "ROLE_CREATE_INVENTORY";
    public static final String RECONCILE_INVENTORY = "ROLE_RECONCILE_INVENTORY";
    public static final String FINALIZE_INVENTORY = "ROLE_FINALIZE_INVENTORY";
    /** Consultation historique inventaires et trajectoire article (ADMIN par défaut). */
    public static final String CONSULT_INVENTORY_HISTORY = "ROLE_CONSULT_INVENTORY_HISTORY";

    public static final String ASSIGN_CLIENT_COLLECTOR = "ROLE_ASSIGN_CLIENT_COLLECTOR";
    public static final String ASSIGN_CREDIT_COLLECTOR = "ROLE_ASSIGN_CREDIT_COLLECTOR";

    /** Validation des auto-inscriptions espace client. */
    public static final String VALIDATE_CLIENT_REGISTRATION = "ROLE_VALIDATE_CLIENT_REGISTRATION";
    /** Vérification secrétaire des nouveaux clients (SECRETARY, GESTIONNAIRE, ADMIN, SUPER_ADMIN). */
    public static final String VERIFY_CLIENT = "ROLE_VERIFY_CLIENT";

    public static final String CONSULT_ORDER = "ROLE_CONSULT_ORDER";
    public static final String EDIT_ORDER = "ROLE_EDIT_ORDER";
    public static final String DEL_ORDER = "ROLE_DEL_ORDER";
    /** Créer une demande de stock à partir d'une ou plusieurs commandes. Attribuable, non accordé par défaut. */
    public static final String ORDER_STOCK_REQUEST = "ROLE_ORDER_STOCK_REQUEST";

    /** Consultation du journal d'activité espace client (module Audit). */
    public static final String AUDIT = "ROLE_AUDIT";

    public static final String KPI_FINANCIER_VENTE = "ROLE_KPI_FINANCIER_VENTE";
    public static final String KPI_FINANCIER_RETARD = "ROLE_KPI_FINANCIER_RETARD";
    public static final String KPI_FINANCIER_ECHEANCE = "ROLE_KPI_FINANCIER_ECHEANCE";
    public static final String KPI_FINANCIER_DASHBOARD = "ROLE_KPI_FINANCIER_DASHBOARD";
    public static final String KPI_FINANCIER_RAPPORT_JOURNALIER = "ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER";
    public static final String KPI_FINANCIER_TONTINE = "ROLE_KPI_FINANCIER_TONTINE";
    public static final String KPI_FINANCIER_TONTINE_COLLECTE = "ROLE_KPI_FINANCIER_TONTINE_COLLECTE";
    public static final String KPI_FINANCIER_TONTINE_LIVRAISON = "ROLE_KPI_FINANCIER_TONTINE_LIVRAISON";
    public static final String KPI_FINANCIER_TRANSFERT_VENTE = "ROLE_KPI_FINANCIER_TRANSFERT_VENTE";
    public static final String KPI_FINANCIER_BI_DASHBOARD = "ROLE_KPI_FINANCIER_BI_DASHBOARD";
    public static final String KPI_FINANCIER_BI_VENTES = "ROLE_KPI_FINANCIER_BI_VENTES";
    public static final String KPI_FINANCIER_BI_RECOUVREMENT = "ROLE_KPI_FINANCIER_BI_RECOUVREMENT";
    public static final String KPI_FINANCIER_BI_STOCK = "ROLE_KPI_FINANCIER_BI_STOCK";
    public static final String KPI_FINANCIER_DEPENSE = "ROLE_KPI_FINANCIER_DEPENSE";

    /** Gestion des dettes commerciaux / magasinier (création, annulation, règlement). */
    public static final String DEBT_MANAGEMENT = "ROLE_DEBT_MANAGEMENT";

    /** Annuaire du personnel commercial et historique d'affectation des comptes COM. */
    public static final String MANAGE_COMMERCIAL_STAFF = "ROLE_MANAGE_COMMERCIAL_STAFF";


    /** Encaissement d'une vente comptant en caisse (CASHIER, SECRETARY, GESTIONNAIRE, ADMIN, SUPER_ADMIN par défaut). */
    public static final String CASH_REGISTER_SALE = "ROLE_CASH_REGISTER_SALE";
    /** Ouverture et clôture d'une session de caisse ventes comptant (CASHIER, GESTIONNAIRE, ADMIN, SUPER_ADMIN par défaut). */
    public static final String CASH_REGISTER_MANAGE = "ROLE_CASH_REGISTER_MANAGE";

    /** Chef Magasinier multi-agences (intervention sur le stock magasin de toutes les agences). */
    public static final String STOREKEEPER_MANAGER = "ROLE_STOREKEEPER_MANAGER";
    /** Pilotage des transferts de stock inter-agences (création, validation, expédition, réception, annulation). */
    public static final String INTER_AGENCY_STOCK_TRANSFER = "ROLE_INTER_AGENCY_STOCK_TRANSFER";

    // Refonte du stock magasin (plan stock_redesign §7)
    /** Créer, envoyer et clôturer un bon de commande fournisseur. */
    public static final String PURCHASE_ORDER = "ROLE_PURCHASE_ORDER";
    /** Valider une réception fournisseur saisie par un magasinier. */
    public static final String VALIDATE_RECEPTION = "ROLE_VALIDATE_RECEPTION";
    /** Créer et soumettre un ajustement de stock motivé. */
    public static final String STOCK_ADJUSTMENT = "ROLE_STOCK_ADJUSTMENT";
    /** Approuver ou refuser un ajustement de stock (jamais le sien). */
    public static final String APPROVE_STOCK_ADJUSTMENT = "ROLE_APPROVE_STOCK_ADJUSTMENT";
    /** Planifier, lancer et annuler une campagne d’inventaire. */
    public static final String PLAN_STOCK_COUNT = "ROLE_PLAN_STOCK_COUNT";
    /** Saisir les comptages d’une campagne d’inventaire. */
    public static final String COUNT_STOCK = "ROLE_COUNT_STOCK";
    /** Décider des écarts et approuver une campagne d’inventaire. */
    public static final String APPROVE_STOCK_COUNT = "ROLE_APPROVE_STOCK_COUNT";
    /** Préparer et clôturer la période mensuelle du stock. */
    public static final String CLOSE_STOCK_PERIOD = "ROLE_CLOSE_STOCK_PERIOD";
    /** Rouvrir une période de stock close (avec motif). */
    public static final String REOPEN_STOCK_PERIOD = "ROLE_REOPEN_STOCK_PERIOD";
    /** Régler seuils, emplacements, tolérances, motifs et fournisseurs. */
    public static final String STOCK_SETTINGS = "ROLE_STOCK_SETTINGS";
    /** Remettre au commercial la quantité préparée d'une demande de sortie (sortie de stock magasin). */
    public static final String HAND_OVER_COMMERCIAL_STOCK = "ROLE_HAND_OVER_COMMERCIAL_STOCK";

    /**
     * Approuver une demande de remise.
     *
     * @deprecated la remise n'existe plus qu'à la caisse, accordée directement avec {@link #CASH_SALE_DISCOUNT}.
     */
    @Deprecated(since = "2.26.0", forRemoval = true)
    public static final String SALE_DISCOUNT_APPROVE = "ROLE_SALE_DISCOUNT_APPROVE";
    /** Accorder une remise à la caisse (permission nominative, plafond {@code CASH_SALE_DISCOUNT_MAX_PERCENT}). */
    public static final String CASH_SALE_DISCOUNT = "ROLE_CASH_SALE_DISCOUNT";
    /** Demander une annulation ou un échange client. */
    public static final String SALE_CANCEL_REQUEST = "ROLE_SALE_CANCEL_REQUEST";
    /** Approuver une annulation ou un échange client (jamais le sien). */
    public static final String SALE_CANCEL_APPROVE = "ROLE_SALE_CANCEL_APPROVE";
    /**
     * Accepter ou refuser un litige de synchronisation.
     *
     * @deprecated les refus de synchronisation sont historisés ({@code sale_sync_failure}) et corrigés par le commercial.
     */
    @Deprecated(since = "2.26.0", forRemoval = true)
    public static final String SALE_SYNC_DISPUTE = "ROLE_SALE_SYNC_DISPUTE";
    /** Enregistrer une relance et clôturer une promesse de paiement. */
    public static final String RECOVERY_PROMISE = "ROLE_RECOVERY_PROMISE";
    /** Saisir des encaissements au nom d'un commercial. */
    public static final String RECOVERY_ENTRY_FOR_OTHERS = "ROLE_RECOVERY_ENTRY_FOR_OTHERS";
    /** Clôturer la journée des ventes d'une agence. */
    public static final String SALE_DAY_CLOSE = "ROLE_SALE_DAY_CLOSE";
    /** Rouvrir une journée de ventes déjà clôturée. */
    public static final String SALE_DAY_REOPEN = "ROLE_SALE_DAY_REOPEN";
    /** Saisir une vente sur une journée déjà clôturée. */
    public static final String SALE_DAY_REGULARIZE = "ROLE_SALE_DAY_REGULARIZE";
    /** Régler les paramètres des ventes et le plafond d'encours de chaque commercial. */
    public static final String SALE_SETTINGS = "ROLE_SALE_SETTINGS";

    /** Lire le module Finance (journées, versements, trésorerie). */
    public static final String FINANCE_VIEW = "ROLE_FINANCE_VIEW";
    /** Lire les données de toute l'agence, pas seulement les siennes. */
    public static final String FINANCE_VIEW_AGENCY = "ROLE_FINANCE_VIEW_AGENCY";
    /** Recevoir un versement au guichet. */
    public static final String FINANCE_DEPOSIT_RECEIVE = "ROLE_FINANCE_DEPOSIT_RECEIVE";
    /** Annuler un versement dans les 3 jours. */
    public static final String FINANCE_DEPOSIT_CANCEL = "ROLE_FINANCE_DEPOSIT_CANCEL";
    /** Annuler un versement dans les 7 jours. */
    public static final String FINANCE_DEPOSIT_CANCEL_EXTENDED = "ROLE_FINANCE_DEPOSIT_CANCEL_EXTENDED";
    /** Annuler un versement sans limite de temps. */
    public static final String FINANCE_DEPOSIT_CANCEL_UNLIMITED = "ROLE_FINANCE_DEPOSIT_CANCEL_UNLIMITED";
    /** Recompter et réceptionner la remise d'une session de caisse ventes. */
    public static final String FINANCE_SESSION_REMITTANCE_RECEIVE = "ROLE_FINANCE_SESSION_REMITTANCE_RECEIVE";
    /** Restituer un avoir en fin d'exercice ou au départ du commercial. */
    public static final String FINANCE_CREDIT_BALANCE_REFUND = "ROLE_FINANCE_CREDIT_BALANCE_REFUND";
    /** Enregistrer une dépense déjà payée. */
    public static final String FINANCE_EXPENSE_PAY = "ROLE_FINANCE_EXPENSE_PAY";
    /** Créer une remise au gestionnaire. */
    public static final String FINANCE_REMITTANCE_SUBMIT = "ROLE_FINANCE_REMITTANCE_SUBMIT";
    /** Réceptionner une remise, ou la déclarer et la réceptionner. */
    public static final String FINANCE_REMITTANCE_RECEIVE = "ROLE_FINANCE_REMITTANCE_RECEIVE";
    /** Déposer, retirer, apporter ou virer entre comptes de trésorerie. */
    public static final String FINANCE_TREASURY_MOVE = "ROLE_FINANCE_TREASURY_MOVE";
    /** Saisir un comptage de caisse. */
    public static final String FINANCE_CASH_COUNT = "ROLE_FINANCE_CASH_COUNT";
    /** Décider un écart de caisse (report, imputation, dette). */
    public static final String FINANCE_GAP_DECIDE = "ROLE_FINANCE_GAP_DECIDE";
    /** Accorder un écart (perte). */
    public static final String FINANCE_GAP_WRITE_OFF = "ROLE_FINANCE_GAP_WRITE_OFF";
    /** Clôturer la journée de caisse de l'agence. */
    public static final String FINANCE_DAY_CLOSE = "ROLE_FINANCE_DAY_CLOSE";
    /** Saisir sur une journée de caisse déjà close. */
    public static final String FINANCE_DAY_REGULARIZE = "ROLE_FINANCE_DAY_REGULARIZE";
    /** Rouvrir une journée de caisse ou un mois clos. */
    public static final String FINANCE_DAY_REOPEN = "ROLE_FINANCE_DAY_REOPEN";
    /** Clôturer le mois de l'agence. */
    public static final String FINANCE_MONTH_CLOSE = "ROLE_FINANCE_MONTH_CLOSE";
    /** Régler les paramètres Finance et les types de dépense. */
    public static final String FINANCE_SETTINGS = "ROLE_FINANCE_SETTINGS";

    // Clôture d'exercice (plan year_end_closure §9)
    public static final String YEAR_CLOSE_AGENCY = "ROLE_YEAR_CLOSE_AGENCY";
    public static final String YEAR_CLOSE = "ROLE_YEAR_CLOSE";
    public static final String YEAR_REOPEN = "ROLE_YEAR_REOPEN";

    // Refonte Tontine (plan tontine_redesign §6)
    /** Créer, modifier ou prolonger une session tontine. */
    public static final String TONTINE_SESSION_MANAGE = "ROLE_TONTINE_SESSION_MANAGE";
    /** Clôturer manuellement une session tontine. */
    public static final String TONTINE_SESSION_CLOSE = "ROLE_TONTINE_SESSION_CLOSE";
    /** Rouvrir une session tontine close (avec motif, réservé ADM). */
    public static final String TONTINE_SESSION_REOPEN = "ROLE_TONTINE_SESSION_REOPEN";
    /** Enregistrer une collecte ou un rattrapage de cotisation tontine. */
    public static final String TONTINE_COLLECT = "ROLE_TONTINE_COLLECT";
    /** Demander l'annulation d'une collecte tontine (commercial). */
    public static final String TONTINE_COLLECTION_CANCEL_REQUEST = "ROLE_TONTINE_COLLECTION_CANCEL_REQUEST";
    /** Approuver ou refuser l'annulation d'une collecte tontine (ADM seul). */
    public static final String TONTINE_COLLECTION_CANCEL = "ROLE_TONTINE_COLLECTION_CANCEL";
    /** Saisir ou modifier une commande tontine. */
    public static final String TONTINE_ORDER_CREATE = "ROLE_TONTINE_ORDER_CREATE";
    /** Valider une commande tontine (à l'unité ou par lot). */
    public static final String TONTINE_ORDER_VALIDATE = "ROLE_TONTINE_ORDER_VALIDATE";
    /** Remettre la marchandise tontine au client. */
    public static final String TONTINE_DELIVER = "ROLE_TONTINE_DELIVER";
    /** Solder un membre tontine sans livraison (motif obligatoire). */
    public static final String TONTINE_SETTLE_MEMBER = "ROLE_TONTINE_SETTLE_MEMBER";
    /** Régler les paramètres du module Tontine. */
    public static final String TONTINE_SETTINGS = "ROLE_TONTINE_SETTINGS";

    // Personnel & Paie (Étape 4 — Lots 4.1 à 4.3)
    /** Consulter l'annuaire du personnel et les fiches employés. */
    public static final String STAFF_VIEW = "ROLE_STAFF_VIEW";
    /** Créer et modifier les fiches personnel, documents et contrats brouillons. */
    public static final String STAFF_MANAGE = "ROLE_STAFF_MANAGE";
    /** Valider, renouveler, amender ou résilier un contrat du personnel. */
    public static final String STAFF_CONTRACT_DECIDE = "ROLE_STAFF_CONTRACT_DECIDE";
    /** Suspendre ou réactiver un membre du personnel (révocation immédiate de session). */
    public static final String STAFF_SUSPEND = "ROLE_STAFF_SUSPEND";
    /** Configurer les barèmes de commissions, primes et règles de paie. */
    public static final String PAYROLL_SETTINGS = "ROLE_PAYROLL_SETTINGS";
    /** Préparer une campagne de paie, saisir avances, prêts et retenues. */
    public static final String PAYROLL_PREPARE = "ROLE_PAYROLL_PREPARE";
    /** Valider et figer une campagne de paie (double contrôle préparateur != valideur). */
    public static final String PAYROLL_VALIDATE = "ROLE_PAYROLL_VALIDATE";
    /** Décaisser les bulletins de paie et solder les sorties personnel. */
    public static final String PAYROLL_PAY = "ROLE_PAYROLL_PAY";
    /** Auditer les campagnes, barèmes et historiques de rémunération. */
    public static final String PAYROLL_AUDIT = "ROLE_PAYROLL_AUDIT";
    /** Consulter sa propre fiche personnel et ses propres gains/bulletins (self-service). */
    public static final String STAFF_SELF_VIEW = "ROLE_STAFF_SELF_VIEW";

    public static final String CANCEL_TONTINE_ORDER = "ROLE_CANCEL_TONTINE_ORDER";
    public static final String CANCEL_TONTINE_DELIVERY = "ROLE_CANCEL_TONTINE_DELIVERY";
    public static final String CHANGE_TONTINE_PLANNED_DATE = "ROLE_CHANGE_TONTINE_PLANNED_DATE";
    public static final String TONTINE_DELIVERY_BOARD = "ROLE_TONTINE_DELIVERY_BOARD";
    public static final String TONTINE_WAREHOUSE_GAP = "ROLE_TONTINE_WAREHOUSE_GAP";
}
