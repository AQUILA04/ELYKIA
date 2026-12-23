import fs from 'node:fs';
import path from 'node:path';
import { test as setup } from '@playwright/test';
import { loginAs, E2eUserKey } from '../../fixtures/auth';

const AUTH_DIR = path.resolve(__dirname, '../../.auth');

const PROFILES: E2eUserKey[] = [
  'gestionnaire',
  'magasinier',
  'commercial',
  'secretaire',
  'recoveryManager',
  'admin',
];

setup('authenticate all core E2E profiles into storageState', async ({ browser }) => {
  fs.mkdirSync(AUTH_DIR, { recursive: true });
  for (const profile of PROFILES) {
    const context = await browser.newContext();
    const page = await context.newPage();
    await loginAs(page, profile);
    await context.storageState({ path: path.join(AUTH_DIR, `${profile}.json`) });
    await context.close();
  }
});
