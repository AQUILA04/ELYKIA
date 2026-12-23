import { Locator, Page, expect } from '@playwright/test';

/** Sélectionne une option Angular `[ngValue]` par le texte visible. */
export async function selectByVisibleText(select: Locator, text: string): Promise<void> {
  await expect(select).toBeVisible({ timeout: 20_000 });
  // Les `<option>` d'un select fermé n'ont souvent pas d'`innerText` ; `textContent` reste lisible.
  await expect
    .poll(async () => {
      const options = select.locator('option');
      const count = await options.count();
      for (let i = 0; i < count; i++) {
        const label = ((await options.nth(i).textContent()) ?? '').trim();
        if (label.includes(text)) {
          return i;
        }
      }
      return -1;
    }, { timeout: 20_000 })
    .toBeGreaterThanOrEqual(0);
  const options = select.locator('option');
  const count = await options.count();
  for (let i = 0; i < count; i++) {
    const label = ((await options.nth(i).textContent()) ?? '').trim();
    if (label.includes(text)) {
      await select.selectOption({ index: i });
      return;
    }
  }
  throw new Error(`Option contenant « ${text} » introuvable`);
}

/** Remplit le billetage TFJ (billets puis pièces) pour un montant multiple de 25. */
export async function fillBilletageAmount(page: Page, amount: number): Promise<void> {
  const notes = [10000, 5000, 2000, 1000, 500];
  const coins = [500, 250, 200, 100, 50, 25];
  let remaining = Math.round(amount);
  for (const note of notes) {
    const count = Math.floor(remaining / note);
    if (count > 0) {
      const input = page.getByTestId(`e2e-billetage-${note}`);
      await expect(input).toBeVisible({ timeout: 10_000 });
      await input.fill(String(count));
      remaining -= count * note;
    }
  }
  for (const coin of coins) {
    const count = Math.floor(remaining / coin);
    if (count > 0) {
      const input = page.getByTestId(`e2e-billetage-piece-${coin}`);
      await expect(input).toBeVisible({ timeout: 10_000 });
      await input.fill(String(count));
      remaining -= count * coin;
    }
  }
  if (remaining !== 0) {
    throw new Error(`Billetage incomplet pour ${amount} F, reste ${remaining}`);
  }
}

/** Remplit le billetage du guichet finance (libellés français, billets puis pièces). */
export async function fillFinanceCash(page: Page, amount: number): Promise<void> {
  const bills = [10000, 5000, 2000, 1000, 500];
  const coins = [500, 250, 200, 100, 50, 25];
  let remaining = Math.round(amount);
  for (const note of bills) {
    const count = Math.floor(remaining / note);
    if (count > 0) {
      const label = note.toLocaleString('fr-FR');
      await page.locator(`[aria-label="Nombre de ${label}"]`).first().fill(String(count));
      remaining -= count * note;
    }
  }
  for (const coin of coins) {
    const count = Math.floor(remaining / coin);
    if (count > 0) {
      const label = coin.toLocaleString('fr-FR');
      const inputs = page.locator(`[aria-label="Nombre de ${label}"]`);
      const target = coin === 500 && (await inputs.count()) > 1 ? inputs.nth(1) : inputs.first();
      await target.fill(String(count));
      remaining -= count * coin;
    }
  }
  if (remaining !== 0) {
    throw new Error(`Versement : montant ${amount} non composable, reste ${remaining}`);
  }
}
