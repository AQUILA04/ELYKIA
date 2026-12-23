import { Browser, Page } from '@playwright/test';
import path from 'node:path';

const AUTH_DIR = path.resolve(__dirname, '../../.auth');

/** Ouvre une page déjà connectée via le storageState produit par auth.setup.ts. */
export async function withProfilePage<T>(
  browser: Browser,
  profile: 'gestionnaire' | 'magasinier' | 'commercial' | 'secretaire' | 'recoveryManager' | 'admin',
  run: (page: Page) => Promise<T>,
): Promise<T> {
  const context = await browser.newContext({
    storageState: path.join(AUTH_DIR, `${profile}.json`),
  });
  const page = await context.newPage();
  try {
    return await run(page);
  } finally {
    await context.close();
  }
}
