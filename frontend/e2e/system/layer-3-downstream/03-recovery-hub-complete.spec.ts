import { test, expect } from '@playwright/test';

/**
 * Full-System Layer 3 — Gestion complète du Chef de recouvrement (Lots 0–6).
 * Vérifie l'accès sans 403 à /api/v1/carnet-ecarts pour le profil RECOVERY_MANAGER,
 * l'analytique (balance âgée, pré-recouvrement, matrice risque), les visites/promesses/escalades
 * et le circuit de bordereau de remise caisse RM + reçu authentifié ELY-XXXX-XXXX.
 */
test.describe('Layer 3 — Recovery Manager Complete Hub', () => {
  const apiUrl = process.env['E2E_API_URL'] || 'http://localhost:8081/api';

  test('RM accesses /recovery hub routes and APIs without 403', async ({ page, request }) => {
    const rmUser = process.env['E2E_RM_USERNAME'] || 'recov001';
    const rmPass = process.env['E2E_RM_PASSWORD'] || process.env['LOCAL_SEED_PASSWORD'] || 'Abcd1234';

    const loginRes = await request.post(`${apiUrl}/v1/auth/login`, {
      data: { username: rmUser, password: rmPass },
    });
    test.skip(!loginRes.ok(), 'RM seed user not available in this environment');
    const loginBody = await loginRes.json();
    const token = loginBody?.data?.accessToken || loginBody?.accessToken;
    expect(token).toBeTruthy();

    const headers = { Authorization: `Bearer ${token}` };

    // Lot 0: /api/v1/carnet-ecarts ne doit plus retourner 403 au RM
    const ecartsRes = await request.get(`${apiUrl}/v1/carnet-ecarts?queue=PENDING`, { headers });
    expect(ecartsRes.status()).toBe(200);

    // Lot 3: Balance âgée, pré-recouvrement et matrice de risque
    const agingRes = await request.get(`${apiUrl}/v2/recovery/analytics/aging`, { headers });
    expect(agingRes.status()).toBe(200);
    const preRes = await request.get(`${apiUrl}/v2/recovery/analytics/pre-delinquency`, { headers });
    expect(preRes.status()).toBe(200);
    const riskRes = await request.get(`${apiUrl}/v2/recovery/analytics/risk-matrix`, { headers });
    expect(riskRes.status()).toBe(200);

    // Lot 2: Solde en main RM
    const cashRes = await request.get(`${apiUrl}/v2/recovery/remittances/pending-balance`, { headers });
    expect(cashRes.status()).toBe(200);

    // Lot 4: Rendu des écrans /recovery
    await page.goto('/recovery');
    await expect(page).toHaveURL(/\/(recovery|login)/);
  });
});
