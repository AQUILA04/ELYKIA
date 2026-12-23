import { expect, Page } from '@playwright/test';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { TINY_PNG_BASE64, rawApi, signInAs, uniqueAlphaName, uniqueTogoPhone, unwrapData, unwrapList } from '../helpers/api-helper';
import { BasePage } from './base.page';

export interface CreatedClientUi {
  id: number;
  firstname: string;
  lastname: string;
  phone: string;
}

function tinyPngPath(): string {
  const file = path.join(os.tmpdir(), 'elykia-e2e-tiny.png');
  if (!fs.existsSync(file)) {
    fs.writeFileSync(file, Buffer.from(TINY_PNG_BASE64, 'base64'));
  }
  return file;
}

/** Formulaire client 2027 (`/client/add`). */
export class ClientFormPage extends BasePage {
  constructor(page: Page) {
    super(page);
  }

  async createActiveClient(options: {
    token: string;
    collector: string;
    accountBalance?: number;
  }): Promise<CreatedClientUi> {
    const firstname = uniqueAlphaName('Afi');
    const lastname = uniqueAlphaName('Adjo');
    const phone = uniqueTogoPhone(17);
    const cardID = `TG${Date.now().toString().slice(-8)}`;

    const rulesRes = await rawApi('/api/v1/clients/validation-rules', { token: options.token });
    const rules = unwrapData<{ idCardTypes?: Array<{ code: string; active?: boolean }> }>(rulesRes.data);
    const cardType = (rules.idCardTypes ?? []).find((t) => t.active !== false)?.code ?? 'CNI';

    const locRes = await rawApi('/api/v1/localities/all', { token: options.token });
    let quarter = unwrapList<{ name: string }>(locRes.data)[0]?.name;
    if (!quarter) {
      const created = await rawApi('/api/v1/localities', {
        method: 'POST',
        token: options.token,
        body: { name: `LOC_${uniqueAlphaName('CLI')}` },
      });
      quarter = unwrapData<{ name: string }>(created.data).name;
    }

    await this.navigateTo('/client/add');
    await expect(this.page.getByTestId('e2e-client-form')).toBeVisible({ timeout: 20_000 });

    const png = tinyPngPath();
    await this.page.locator('#profilePhotoInput').setInputFiles(png);
    await this.page.locator('#file').setInputFiles(png);
    await expect(this.page.getByAltText("Aperçu pièce d'identité")).toBeVisible({ timeout: 10_000 });

    await this.page.getByTestId('e2e-client-lastname').fill(lastname);
    await this.page.getByTestId('e2e-client-firstname').fill(firstname);
    await this.page.getByTestId('e2e-client-address').fill('Tokoin Hopital, Lome');
    await this.page.getByTestId('e2e-client-phone').fill(phone);
    await this.page.getByTestId('e2e-client-phone-verified').check();
    await this.page.getByTestId('e2e-client-card-type').selectOption(cardType);
    await this.page.getByTestId('e2e-client-card-id').fill(cardID);
    await this.page.getByTestId('e2e-client-birthdate').fill('1990-05-15');
    await this.page.getByTestId('e2e-client-occupation').fill('Commercante');
    await this.page.locator('.geo-toggle .slider').click();
    await expect(this.page.locator('#latitude')).toBeVisible({ timeout: 10_000 });
    await this.page.locator('#latitude').fill('6.1375');
    await this.page.locator('#longitude').fill('1.2123');
    await this.selectNgOption('[data-testid="e2e-client-quarter"]', quarter);
    await this.selectNgOption('[data-testid="e2e-client-collector"]', options.collector);
    await this.selectNgOption('[data-testid="e2e-client-tontine-collector"]', options.collector);
    const agencyCollector = this.page.getByTestId('e2e-client-agency-collector');
    const agencyLocked = await agencyCollector.evaluate((el) => {
      const node = el as HTMLElement;
      return (
        node.classList.contains('ng-select-disabled') ||
        node.getAttribute('aria-disabled') === 'true' ||
        !!node.querySelector('.ng-select-disabled, [disabled], [aria-disabled="true"]')
      );
    }).catch(() => true);
    if ((await agencyCollector.isVisible().catch(() => false)) && !agencyLocked) {
      await this.selectNgOption('[data-testid="e2e-client-agency-collector"]', options.collector);
    }
    await this.page.getByTestId('e2e-client-type').selectOption('CLIENT');
    const balance = this.page.locator('#accountBalance, [data-testid="e2e-client-account-balance"]').first();
    await expect(balance).toBeVisible({ timeout: 15_000 });
    await balance.fill(String(options.accountBalance ?? 50000));

    const submit = this.page.getByTestId('e2e-client-submit');
    try {
      await expect(submit).toBeEnabled({ timeout: 15_000 });
    } catch (error) {
      const missing = await this.page.locator('body').innerText();
      throw new Error(`Formulaire client incomplet avant enregistrement.\n${missing.slice(0, 1500)}\n${String(error)}`);
    }
    await submit.click({ timeout: 10_000 });
    try {
      await expect(this.page).toHaveURL(/\/client\/list/, { timeout: 30_000 });
    } catch (error) {
      const body = await this.page.locator('body').innerText();
      throw new Error(`Création client non redirigée.\n${body.slice(-800)}\n${String(error)}`);
    }

    const search = await rawApi('/api/v1/clients/elasticsearch?page=0&size=20', {
      method: 'POST',
      token: options.token,
      body: { keyword: lastname },
    });
    const rows = unwrapList<{ id: number; lastname?: string; phone?: string; activationStatus?: string }>(search.data);
    const found = rows.find((row) => row.lastname === lastname || row.phone === phone) ?? rows[0];
    if (!found?.id) {
      throw new Error(`Client créé introuvable pour ${lastname}: ${search.text}`);
    }
    await this.ensureActiveAfterRollover({
      id: found.id,
      token: options.token,
      collector: options.collector,
      firstname,
      lastname,
      phone,
      cardID,
      cardType,
      quarter,
      occupation: 'Commercante',
    });
    // Un client né dormant ne peut pas recevoir de compte : le formulaire UI
    // affiche quand même la liste. On ouvre le compte une fois la fiche active.
    await this.ensureFundedAccount(options.token, found.id, lastname, options.accountBalance ?? 50000);
    return { id: found.id, firstname, lastname, phone };
  }

  private async ensureFundedAccount(token: string, clientId: number, lastname: string, balance: number): Promise<void> {
    const listed = await rawApi(`/api/v1/accounts?search=${encodeURIComponent(lastname)}&page=0&size=20`, { token });
    let accountId = unwrapList<{ id: number; clientId?: number; status?: string }>(listed.data)
      .find((row) => row.clientId === clientId)?.id;
    if (!accountId) {
      const created = await rawApi<{ id: number }>('/api/v1/accounts', {
        method: 'POST',
        token,
        body: { clientId, accountBalance: balance },
      });
      if (![200, 201, 409].includes(created.status)) {
        throw new Error(`Compte client ${lastname} non créé (${created.status}): ${created.text}`);
      }
      accountId = unwrapData<{ id: number }>(created.data).id;
    }
    if (!accountId) {
      throw new Error(`Compte client ${lastname} introuvable après création`);
    }
    const activated = await rawApi(`/api/v1/accounts/activate/${accountId}`, { method: 'POST', token });
    if (!activated.ok) {
      throw new Error(`Activation du compte ${accountId} refusée (${activated.status}): ${activated.text}`);
    }
  }

  /** Après une bascule d'exercice, une fiche créée par l'UI naît dormante : le commercial assigné la renouvelle. */
  private async ensureActiveAfterRollover(client: {
    id: number;
    token: string;
    collector: string;
    firstname: string;
    lastname: string;
    phone: string;
    cardID: string;
    cardType: string;
    quarter: string;
    occupation: string;
  }): Promise<void> {
    const got = await rawApi<{ activationStatus?: string }>(`/api/v1/clients/${client.id}`, { token: client.token });
    const status = unwrapData<{ activationStatus?: string }>(got.data).activationStatus;
    if (status !== 'DORMANT') {
      return;
    }
    const renewer = client.collector === 'COM020' ? await signInAs('commercial') : await signInAs('gestionnaire');
    const renew = await rawApi(`/api/v1/clients/${client.id}/renew`, {
      method: 'POST',
      token: renewer.token,
      body: {
        firstname: client.firstname,
        lastname: client.lastname,
        address: 'Tokoin Hopital, Lome',
        phone: client.phone,
        cardID: client.cardID,
        cardType: client.cardType,
        dateOfBirth: '1990-05-15',
        quarter: client.quarter,
        occupation: client.occupation,
        collector: client.collector,
        tontineCollector: client.collector,
        phoneVerifiedWithClient: true,
        profilPhoto: TINY_PNG_BASE64,
        cardPhoto: TINY_PNG_BASE64,
        source: 'WEB',
        latitude: 6.1375,
        longitude: 1.2123,
      },
    });
    if (!renew.ok) {
      throw new Error(`Renouvellement client ${client.lastname} refusé (${renew.status}): ${renew.text}`);
    }
    const after = await rawApi<{ activationStatus?: string }>(`/api/v1/clients/${client.id}`, { token: client.token });
    const next = unwrapData<{ activationStatus?: string }>(after.data).activationStatus;
    if (next !== 'ACTIVE') {
      throw new Error(`Client ${client.lastname} toujours ${next ?? 'sans statut'} après renouvellement`);
    }
  }
}
