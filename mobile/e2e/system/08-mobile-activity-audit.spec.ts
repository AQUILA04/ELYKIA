import { test, expect } from '@playwright/test';

/**
 * Full-System Mobile — Audit d'activité mobile terrain (Commercial & Chef de recouvrement).
 * Vérifie que la route d'ingestion /api/v2/mobile/activity-logs :
 *  1) accepte les événements pré-auth autorisés de manière idempotente (200 OK),
 *  2) refuse en 401 Unauthorized tout lot contenant un événement métier sans JWT valide ou avec un Bearer expiré
 *     afin que la file SQLite mobile conserve les événements hors ligne jusqu'au rafraîchissement du jeton.
 */
test.describe('Mobile Activity Audit Telemetry', () => {
  test('ingests whitelisted pre-auth events idempotently and returns 401 on unauthenticated business events', async ({ request }) => {
    const apiBase = process.env['E2E_API_URL'] || 'http://127.0.0.1:8081';
    const preAuthEventId = crypto.randomUUID();

    const preAuthPayload = {
      events: [
        {
          eventId: preAuthEventId,
          occurredAt: new Date().toISOString(),
          category: 'AUTH',
          eventType: 'APP_OPEN',
          offline: false,
          deviceId: 'e2e-mobile-dev-1',
          sessionId: 'e2e-mobile-sess-1',
          platform: 'web',
          appVersion: '3.20.0',
          message: 'Ouverture E2E mobile',
        },
      ],
    };

    const res1 = await request.post(`${apiBase}/api/v2/mobile/activity-logs`, { data: preAuthPayload });
    expect(res1.status()).toBe(200);
    const body1 = await res1.json();
    expect(body1?.data?.accepted).toBe(1);

    // Rejeu idempotent : 0 doublon accepté
    const res2 = await request.post(`${apiBase}/api/v2/mobile/activity-logs`, { data: preAuthPayload });
    expect(res2.status()).toBe(200);
    const body2 = await res2.json();
    expect(body2?.data?.accepted).toBe(0);

    // Lot métier sans JWT valide -> 401 Unauthorized (anti-perte hors ligne)
    const businessRes = await request.post(`${apiBase}/api/v2/mobile/activity-logs`, {
      data: {
        events: [
          {
            eventId: crypto.randomUUID(),
            occurredAt: new Date().toISOString(),
            category: 'BUSINESS',
            eventType: 'RECOVERY_RECORDED',
            offline: true,
            deviceId: 'e2e-mobile-dev-1',
            sessionId: 'e2e-mobile-sess-1',
            platform: 'web',
            appVersion: '3.20.0',
          },
        ],
      },
    });
    expect(businessRes.status()).toBe(401);
  });
});
