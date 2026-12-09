import { of } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { OrderEditPage } from './order-edit.page';
import { TontineOrderEditOutcomeService } from './tontine-order-edit-outcome.service';
import { DailyConsentCancelledError } from 'src/app/core/daily-consent/daily-consent.errors';

describe('OrderEditPage', () => {
  const member = { id: 'm2', clientId: 'c1', deliveryStatus: 'PENDING', availableContribution: 25500 };
  const order = {
    id: '5', status: 'PENDING', reference: 'LIV-A', requestDate: '2026-11-21', totalAmount: 12800,
    items: [{ id: 'i1', tontineDeliveryId: '5', articleId: 'a1', articleName: 'Riz', quantity: 4, unitPrice: 3200, totalPrice: 12800 }]
  };

  function create(options: { ceiling?: number; replace?: () => Promise<{ total: number; savedOffline: boolean }>; deliveries?: any[]; members?: any[]; consent?: () => Promise<void> } = {}) {
    const loading = {
      present: vi.fn().mockResolvedValue(undefined),
      dismiss: vi.fn().mockResolvedValue(true)
    };
    const loadingCtrl = { create: vi.fn().mockResolvedValue(loading) };
    const navCtrl = { back: vi.fn() };
    const feedback = {
      error: vi.fn().mockResolvedValue('ok'),
      warning: vi.fn().mockResolvedValue('ok'),
      success: vi.fn().mockResolvedValue('close'),
      confirm: vi.fn().mockResolvedValue(false)
    };
    const writeService = {
      replaceDeliveryItemsWithMode: vi.fn().mockImplementation(
        options.replace ?? (() => Promise.resolve({ total: 16000, savedOffline: false }))),
      stockRequestImpactMessage: vi.fn().mockResolvedValue('')
    };
    const consentGuard = { requireDailyConsent: vi.fn().mockImplementation(options.consent ?? (() => Promise.resolve())) };
    const outcome = new TontineOrderEditOutcomeService();
    const page = new OrderEditPage(
      { snapshot: { paramMap: { get: () => 'm2' } } } as any,
      navCtrl as any,
      loadingCtrl as any,
      {} as any,
      { select: () => of({ username: 'com1', id: 'sess', status: 'CLOSED' }) } as any,
      { findAll: () => Promise.resolve(options.members ?? [member]) } as any,
      { getByMemberId: () => Promise.resolve([]) } as any,
      { findById: () => Promise.resolve({ fullName: 'Ama KOFFI' }) } as any,
      {
        getByMemberAndCommercial: () => Promise.resolve((options.deliveries ?? [order]).map(d => ({ ...d, items: d.items.map((i: any) => ({ ...i })) }))),
        getServerId: () => Promise.resolve(null)
      } as any,
      writeService as any,
      feedback as any,
      { forMember: () => Promise.resolve({ ceiling: options.ceiling ?? 1_000_000, projected: 0, available: 0 }) } as any,
      outcome,
      consentGuard as any
    );
    return { page, loading, navCtrl, feedback, writeService, outcome, consentGuard };
  }

  it('loads the pending order with its ceiling and keeps Save disabled until something changes', async () => {
    const { page } = create({ ceiling: 25500 });
    await page.ngOnInit();

    expect(page.clientName).toBe('Ama KOFFI');
    expect(page.lines.length).toBe(1);
    expect(page.ceiling?.ceiling).toBe(25500);
    expect(page.canSave).toBe(false);

    page.change(page.lines[0], 1);
    expect(page.total).toBe(16000);
    expect(page.canSave).toBe(true);
  });

  it('lets the planned date be changed alone and sends it with the save', async () => {
    const { page, writeService } = create();
    await page.ngOnInit();
    expect(page.plannedDate).toBeNull();
    expect(page.canSave).toBe(false);

    page.onPlannedDateChange('2026-12-15');
    expect(page.canSave).toBe(true);
    await page.save();

    expect(writeService.replaceDeliveryItemsWithMode.mock.lastCall![2]).toEqual({ plannedDeliveryDate: '2026-12-15' });
  });

  it('does not send the date when only the articles changed', async () => {
    const { page, writeService } = create();
    await page.ngOnInit();
    page.change(page.lines[0], 1);
    await page.save();

    expect(writeService.replaceDeliveryItemsWithMode.mock.lastCall![2]).toBeUndefined();
  });

  it('blocks a total above the ceiling and never calls the server', async () => {
    const { page, writeService, feedback } = create({ ceiling: 25500 });
    await page.ngOnInit();
    page.applyPick({ articleId: 'a2', articleName: 'Huile 25 L', unitPrice: 24000, stockAvailable: 10 });

    expect(page.ceilingExcess).toBe(11300);
    expect(page.canSave).toBe(false);
    await page.save();

    expect(writeService.replaceDeliveryItemsWithMode).not.toHaveBeenCalled();
    expect(feedback.error.mock.lastCall![0]).toContain('plafond de ce membre (25 500 FCFA) de 11 300 FCFA');
  });

  it('closes the loading before the success window, then goes back and asks for the receipt', async () => {
    const { page, loading, feedback, navCtrl, outcome } = create();
    await page.ngOnInit();
    page.change(page.lines[0], 1);
    feedback.success.mockImplementation(async () => {
      expect(loading.dismiss).toHaveBeenCalled();
      return 'receipt';
    });

    await page.save();

    expect(navCtrl.back).toHaveBeenCalled();
    expect(outcome.consumeReceiptRequest('m2')).toBe(true);
    expect(outcome.consumeReceiptRequest('m2')).toBe(false);
  });

  it('shows the backend message and stays on the page when the server refuses', async () => {
    const refused = new HttpErrorResponse({
      status: 400, statusText: 'OK', url: 'https://x/api/v1/tontines/deliveries/5/items',
      error: { message: 'La commande (62 300 FCFA) dépasse le plafond.' }
    });
    const { page, feedback, loading, navCtrl } = create({ replace: () => Promise.reject(refused) });
    await page.ngOnInit();
    page.change(page.lines[0], 1);

    await page.save();

    expect(loading.dismiss).toHaveBeenCalled();
    expect(feedback.error.mock.lastCall![0]).toBe(refused);
    expect(navCtrl.back).not.toHaveBeenCalled();
    expect(page.saving).toBe(false);
  });

  it('asks before abandoning unsaved changes', async () => {
    const { page, feedback, navCtrl } = create();
    await page.ngOnInit();
    page.change(page.lines[0], 1);

    await page.cancel();
    expect(feedback.confirm).toHaveBeenCalled();
    expect(navCtrl.back).not.toHaveBeenCalled();

    feedback.confirm.mockResolvedValue(true);
    await page.cancel();
    expect(navCtrl.back).toHaveBeenCalled();
  });

  it('refuses to edit an order already delivered', async () => {
    const { page } = create({ members: [{ ...member, deliveryStatus: 'DELIVERED' }], deliveries: [{ ...order, status: 'DELIVERED' }] });
    await page.ngOnInit();

    expect(page.unavailableReason).toContain('déjà livrée');
    expect(page.canSave).toBe(false);
  });

  it('lets an order that is not on the server yet be edited, and says it will be sent at the next sync', async () => {
    const { page, feedback, navCtrl } = create({
      replace: () => Promise.resolve({ total: 16000, savedOffline: true })
    });
    await page.ngOnInit();
    page.change(page.lines[0], 1);

    expect(page.canSave).toBe(true);
    await page.save();

    expect(feedback.success.mock.lastCall![0]).toContain('prochaine synchronisation');
    expect(navCtrl.back).toHaveBeenCalled();
  });

  it('asks the daily consent when saving, then saves the order', async () => {
    const { page, writeService, consentGuard } = create();
    await page.ngOnInit();
    page.change(page.lines[0], 1);
    await page.save();

    expect(consentGuard.requireDailyConsent).toHaveBeenCalledTimes(1);
    expect(writeService.replaceDeliveryItemsWithMode).toHaveBeenCalled();
  });

  it('leaves the order unchanged without writing when the daily consent is declined', async () => {
    const { page, writeService, feedback } = create({ consent: () => Promise.reject(new DailyConsentCancelledError()) });
    await page.ngOnInit();
    page.change(page.lines[0], 1);
    await page.save();

    expect(writeService.replaceDeliveryItemsWithMode).not.toHaveBeenCalled();
    expect(feedback.warning).toHaveBeenCalled();
    expect(page.saving).toBe(false);
  });
});
