import { expect, test } from '@playwright/test';

test.describe('Customer Space System — registration follows validation rules @layer-3', () => {
  test('public validation rules expose min age and allowed prefixes used at registration', async ({ request }) => {
    const apiUrl = process.env['E2E_API_URL'] ?? 'http://localhost:8081';
    const rules = await request.get(`${apiUrl}/api/customer/auth/validation-rules`);
    expect(rules.ok()).toBeTruthy();
    const body = await rules.json();
    const data = body?.data ?? body;
    expect(Number(data.minAge)).toBeGreaterThan(0);
    expect(Array.isArray(data.allowedPhonePrefixes)).toBeTruthy();
    expect(data.allowedPhonePrefixes.length).toBeGreaterThan(0);
  });
});
