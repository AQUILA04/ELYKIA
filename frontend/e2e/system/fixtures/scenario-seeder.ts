import { ApiClient, TestArticle } from '../../fixtures/api-client';
import { E2eControlClient } from '../helpers/e2e-control-client';
import { TEST_COMMERCIAL_USERNAME, uniqueE2eLabel, uniqueE2ePhone } from '../../fixtures/test-data';

export interface SeededFoundationContext {
  gestionnaire: ApiClient;
  magasinier: ApiClient;
  commercial: ApiClient;
  commercialUsername: string;
  agencyId: number;
}

/**
 * Composable API-level pre-condition builder (Pilier 2: UI-Tested-Once, API-Seeded-After).
 * Uses real backend REST endpoints (never raw SQL) so all business invariants are respected.
 */
export class ScenarioSeeder {
  readonly control = new E2eControlClient();

  async createAuthenticatedClients(): Promise<{
    gestionnaire: ApiClient;
    magasinier: ApiClient;
    commercial: ApiClient;
    secretaire: ApiClient;
    recoveryManager: ApiClient;
    admin: ApiClient;
  }> {
    const gestionnaire = new ApiClient();
    const magasinier = new ApiClient();
    const commercial = new ApiClient();
    const secretaire = new ApiClient();
    const recoveryManager = new ApiClient();
    const admin = new ApiClient();

    await Promise.all([
      gestionnaire.signInAsGestionnaire(),
      magasinier.signInAsMagasinier(),
      commercial.signInAsCommercial(),
      secretaire.signInAsSecretaire(),
      recoveryManager.signInAsRecoveryManager(),
      admin.signInAsAdmin(),
    ]);

    return { gestionnaire, magasinier, commercial, secretaire, recoveryManager, admin };
  }

  async resolveDefaultAgencyId(client: ApiClient): Promise<number> {
    const res = await client.get<
      | Array<{ id: number; code?: string }>
      | { content?: Array<{ id: number }>; data?: Array<{ id: number }> | { content?: Array<{ id: number }> } }
    >('/api/v1/agencies');
    const inner = !Array.isArray(res) && res?.data ? res.data : res;
    const list = Array.isArray(inner) ? inner : (inner?.content ?? []);
    if (!list.length) {
      throw new Error(`No agency returned by /api/v1/agencies: ${JSON.stringify(res)}`);
    }
    return list[0]!.id;
  }

  async seedFoundationContext(): Promise<SeededFoundationContext> {
    const gestionnaire = new ApiClient();
    const magasinier = new ApiClient();
    const commercial = new ApiClient();
    await Promise.all([
      gestionnaire.signInAsGestionnaire(),
      magasinier.signInAsMagasinier(),
      commercial.signInAsCommercial(),
    ]);
    const agencyId = await this.resolveDefaultAgencyId(gestionnaire);
    return {
      gestionnaire,
      magasinier,
      commercial,
      commercialUsername: TEST_COMMERCIAL_USERNAME,
      agencyId,
    };
  }

  async seedArticleWithWarehouseStock(minQuantity = 20): Promise<TestArticle> {
    const gestionnaire = new ApiClient();
    await gestionnaire.signInAsGestionnaire();
    return gestionnaire.ensureArticleWithStock(minQuantity);
  }

  async seedCommercialWithStock(
    minQuantity = 5,
    commercialUsername = TEST_COMMERCIAL_USERNAME,
  ): Promise<{ article: TestArticle; commercialUsername: string; agencyId: number }> {
    const ctx = await this.seedFoundationContext();
    const article = await ctx.gestionnaire.ensureArticleWithStock(Math.max(15, minQuantity * 2));
    await ctx.gestionnaire.ensureCommercialStockRemaining(article.id, minQuantity, commercialUsername);
    return { article, commercialUsername, agencyId: ctx.agencyId };
  }

  async seedOpenAccountingDay(): Promise<void> {
    const gestionnaire = new ApiClient();
    await gestionnaire.signInAsGestionnaire();
    await gestionnaire.ensureAccountingDayOpen();
  }

  async seedActiveTontineSession(): Promise<void> {
    const gestionnaire = new ApiClient();
    await gestionnaire.signInAsGestionnaire();
    await gestionnaire.ensureTontineSessionActive();
  }

  buildUniqueClientPayload(labelPrefix = 'SYS') {
    const suffix = uniqueE2eLabel(labelPrefix);
    return {
      firstname: 'Client',
      lastname: suffix,
      phone: uniqueE2ePhone(),
      quarter: 'Tokoin',
    };
  }
}
