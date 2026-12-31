import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EMPTY, of } from 'rxjs';
import { IonicModule } from '@ionic/angular';
import { ActivatedRoute, Router } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { TontineJoinPage } from './tontine-join.page';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import { LayoutService } from '../../shared/layout/layout.service';
import { CustomerNotificationInboxService } from '../../shared/services/customer-notification-inbox.service';

describe('TontineJoinPage', () => {
  let fixture: ComponentFixture<TontineJoinPage>;
  let api: jasmine.SpyObj<CustomerApiService>;
  let router: jasmine.SpyObj<Router>;
  let requiresRenewal = false;

  beforeEach(async () => {
    requiresRenewal = false;
    api = jasmine.createSpyObj('CustomerApiService', [
      'getCurrentTontineSession',
      'listJoinableTontineSessions',
      'getTontineJoinRecipients',
      'joinTontineSession',
      'getDashboard',
      'getPublishedTontinePacks',
    ]);
    api.getDashboard.and.returnValue(of({ activationStatus: 'ACTIVE' } as unknown as ReturnType<CustomerApiService['getDashboard']> extends import('rxjs').Observable<infer T> ? T : never));
    api.getPublishedTontinePacks.and.returnValue(of([]));
    api.listJoinableTontineSessions.and.returnValue(of([]));
    api.getCurrentTontineSession.and.returnValue(
      of({
        available: true,
        year: 2026,
        startDate: '2026-02-01',
        endDate: '2026-11-30',
        status: 'ACTIVE',
        joinable: true,
        alreadyMember: false,
        minDailyStake: 100,
      }),
    );
    api.getTontineJoinRecipients.and.returnValue(
      of({ mixxNumber: '90001111', moovNumber: '90002222' }),
    );
    api.joinTontineSession.and.returnValue(
      of({
        requestId: '42',
        requestStatus: 'PENDING',
        sessionYear: 2026,
        dailyStake: 200,
      }),
    );
    // NavController (Ionic) subscribes to router.events at construction.
    router = jasmine.createSpyObj('Router', ['navigate'], {
      events: EMPTY,
      url: '/',
    });

    await TestBed.configureTestingModule({
      imports: [TontineJoinPage, IonicModule.forRoot(), RouterTestingModule],
      providers: [
        { provide: CustomerApiService, useValue: api },
        { provide: Router, useValue: router },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: { get: () => null } } },
        },
        {
          provide: CustomerSessionService,
          useValue: {
            get requiresRenewal() {
              return requiresRenewal;
            },
            updateActivationStatus: () => undefined,
          },
        },
        { provide: LayoutService, useValue: { isDesktop: () => false, refresh: () => undefined } },
        { provide: CustomerNotificationInboxService, useValue: { unreadCount$: of(0) } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TontineJoinPage);
  });

  async function enterPage(): Promise<void> {
    fixture.componentInstance.ionViewWillEnter();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('loads joinable session and estimates monthly amount with 31 days', async () => {
    await enterPage();
    expect(fixture.componentInstance.session?.year).toBe(2026);
    fixture.componentInstance.selectShortcut(500);
    expect(fixture.componentInstance.monthlyEstimate).toBe(15500);
  });

  it('estimates remaining months from today to session end, without a 10-month cap', async () => {
    jasmine.clock().install();
    try {
      jasmine.clock().mockDate(new Date(2026, 5, 15)); // 15 juin 2026
      await enterPage();
      fixture.componentInstance.selectShortcut(100);
      // juin → novembre inclus = 6 mois
      expect(fixture.componentInstance.remainingSessionMonths).toBe(6);
      expect(fixture.componentInstance.sessionEstimate).toBe(6 * 31 * 100);
    } finally {
      jasmine.clock().uninstall();
    }
  });

  it('uses full session months when joining before session start', async () => {
    jasmine.clock().install();
    try {
      jasmine.clock().mockDate(new Date(2026, 0, 10)); // 10 janv 2026, session démarre le 1er fév
      await enterPage();
      // fév → nov = 10 mois
      expect(fixture.componentInstance.remainingSessionMonths).toBe(10);
    } finally {
      jasmine.clock().uninstall();
    }
  });

  it('returns 0 months when joining after session end', async () => {
    jasmine.clock().install();
    try {
      jasmine.clock().mockDate(new Date(2026, 11, 1)); // 1er déc 2026
      await enterPage();
      expect(fixture.componentInstance.remainingSessionMonths).toBe(0);
      expect(fixture.componentInstance.sessionEstimate).toBe(0);
    } finally {
      jasmine.clock().uninstall();
    }
  });

  async function remainingMonthsOnNewYearDay(endDate: string): Promise<number> {
    jasmine.clock().install();
    try {
      jasmine.clock().mockDate(new Date(2026, 0, 1));
      api.getCurrentTontineSession.and.returnValue(
        of({
          available: true,
          year: 2026,
          startDate: '2026-01-01',
          endDate,
          status: 'ACTIVE',
          joinable: true,
          alreadyMember: false,
          minDailyStake: 100,
        }),
      );
      await enterPage();
      fixture.componentInstance.selectShortcut(100);
      return fixture.componentInstance.remainingSessionMonths;
    } finally {
      jasmine.clock().uninstall();
    }
  }

  it('counts the real remaining months of a long session', async () => {
    expect(await remainingMonthsOnNewYearDay('2027-06-30')).toBe(18);
  });

  it('counts 11 months for a session from 1 January to 30 November', async () => {
    const months = await remainingMonthsOnNewYearDay('2026-11-30');
    expect(months).toBe(11);
    expect(months * 31 * 100).toBe(34100);
  });

  it('prefers Mixx then Moov then fallback for deposit destination', async () => {
    await enterPage();
    expect(fixture.componentInstance.depositDestinationNumber).toBe('90001111');

    fixture.componentInstance.recipients = { moovNumber: '90002222' };
    expect(fixture.componentInstance.depositDestinationNumber).toBe('90002222');

    fixture.componentInstance.recipients = {};
    expect(fixture.componentInstance.depositDestinationNumber).toBe('96186822');
  });

  it('redirects to member detail when already a member', async () => {
    api.getCurrentTontineSession.and.returnValue(
      of({
        available: true,
        year: 2026,
        startDate: '2026-02-01',
        endDate: '2026-11-30',
        status: 'ACTIVE',
        joinable: false,
        alreadyMember: true,
        memberId: '99',
        minDailyStake: 100,
      }),
    );
    await enterPage();
    expect(router.navigate).toHaveBeenCalledWith(['/tontines', '99'], { replaceUrl: true });
  });

  it('reloads session on ionViewWillEnter when not in success state', async () => {
    await enterPage();
    api.getCurrentTontineSession.calls.reset();
    await fixture.componentInstance.loadSession();
    expect(api.getCurrentTontineSession).toHaveBeenCalled();
  });

  it('does not join when the dossier requires renewal', async () => {
    requiresRenewal = true;
    await enterPage();
    fixture.componentInstance.selectShortcut(200);
    expect(fixture.componentInstance.canSubmit()).toBeFalse();
    await fixture.componentInstance.submit();
    expect(api.joinTontineSession).not.toHaveBeenCalled();
  });

  it('submits join without payment', async () => {
    await enterPage();
    fixture.componentInstance.selectShortcut(200);
    await fixture.componentInstance.submit();
    expect(api.joinTontineSession).toHaveBeenCalledWith({ dailyStake: 200, membershipFeeAmount: 0 });
    expect(fixture.componentInstance.success?.requestId).toBe('42');
  });

  it('keeps the fee of the request and refuses an empty manual declaration', async () => {
    await enterPage();
    const page = fixture.componentInstance;
    page.success = { requestId: '42', membershipFeeAmount: 300 } as typeof page.success;
    page.session = { ...page.session!, membershipFeeAmount: 500 };
    page.showManualPayment = true;

    await page.payMembershipFee();

    expect(page.membershipFee).toBe(300);
    expect(page.feeError).toContain('référence');
  });

  it('submits selected pack id and adjusts daily stake', async () => {
    await enterPage();
    fixture.componentInstance.selectPack({
      id: 7,
      tontineSessionId: 1,
      code: 'PACK-OR',
      name: 'Pack Or',
      retailValue: 90000,
      packPrice: 80000,
      discountAmount: 10000,
      associatedDailyStake: 300,
      enrolledCount: 2,
      items: [],
    });
    await fixture.componentInstance.submit();
    expect(api.joinTontineSession).toHaveBeenCalledWith({ dailyStake: 300, tontinePackId: 7, membershipFeeAmount: 0 });
  });

  it('sends the customised articles of the selected pack with the request', async () => {
    await enterPage();
    const page = fixture.componentInstance;
    const pack = {
      id: 7,
      tontineSessionId: 1,
      code: 'PACK-OR',
      name: 'Pack Or',
      retailValue: 90000,
      packPrice: 80000,
      discountAmount: 10000,
      associatedDailyStake: 300,
      enrolledCount: 2,
      items: [
        {
          id: 1, articleId: 10, articleName: 'riz local', quantity: 1, tontineUnitPrice: 500, retailLineAmount: 600,
          slotLabel: 'Riz',
          variants: [
            { articleId: 10, articleName: 'riz local', sortOrder: 0 },
            { articleId: 11, articleName: 'riz thaï', sortOrder: 1 },
          ],
        },
      ],
    };
    page.publishedPacks = [pack];
    page.selectPack(pack);
    page.setPackChoices([{ packItemId: 1, articleId: 11 }]);

    expect(page.selectedSlots[0].articleId).toBe(11);
    await page.submit();

    expect(api.joinTontineSession).toHaveBeenCalledWith({
      dailyStake: 300,
      tontinePackId: 7,
      packChoices: [{ packId: 7, packItemId: 1, articleId: 11 }],
      membershipFeeAmount: 0,
    });
  });
});
