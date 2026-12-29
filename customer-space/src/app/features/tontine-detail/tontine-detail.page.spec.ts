import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { ActivatedRoute } from '@angular/router';
import { IonicModule } from '@ionic/angular';
import { RouterTestingModule } from '@angular/router/testing';
import { TontineDetailPage } from './tontine-detail.page';
import { CustomerApiService } from '../../shared/services/customer-api.service';
import { LayoutService } from '../../shared/layout/layout.service';

describe('TontineDetailPage', () => {
  let fixture: ComponentFixture<TontineDetailPage>;
  let api: { getTontineContributionById: jasmine.Spy };

  beforeEach(async () => {
    api = {
      getTontineContributionById: jasmine.createSpy('getTontineContributionById').and.returnValue(
        of({
          memberId: '77',
          validatedMonths: 5,
          sessionStartDate: '2026-01-01',
          sessionEndDate: '2026-11-30',
          sessionMonthCount: 11,
          progressPercent: 45,
          progressKind: 'SESSION',
          monthlySummaries: [],
        }),
      ),
    };
    await TestBed.configureTestingModule({
      imports: [TontineDetailPage, IonicModule.forRoot(), RouterTestingModule],
      providers: [
        { provide: ActivatedRoute, useValue: { snapshot: { params: { id: '77' } } } },
        { provide: CustomerApiService, useValue: api },
        { provide: LayoutService, useValue: { isDesktop: () => false, refresh: () => undefined } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(TontineDetailPage);
  });

  it('uses the real session length instead of a 10-month booklet', () => {
    fixture.detectChanges();
    expect(fixture.componentInstance.detail?.memberId).toBe('77');
    expect(fixture.componentInstance.memberMonths).toBe(11);
    expect(fixture.componentInstance.progressPercent()).toBe(45);
  });

  it('pack member gauge follows net over pack price, not elapsed months', () => {
    api.getTontineContributionById.and.returnValue(
      of({
        memberId: '77',
        validatedMonths: 3,
        sessionStartDate: '2026-01-01',
        sessionEndDate: '2026-11-30',
        sessionMonthCount: 11,
        progressKind: 'PACK',
        packId: 9,
        packName: 'Pack G9',
        packPrice: 80_000,
        availableContribution: 40_000,
        packProgressPercent: 50,
        progressPercent: 50,
        monthlySummaries: [
          { month: 'Janvier', year: 2026 },
          { month: 'Février', year: 2026 },
        ],
      }),
    );
    fixture = TestBed.createComponent(TontineDetailPage);
    fixture.detectChanges();
    expect(fixture.componentInstance.progressPercent()).toBe(50);
    expect(fixture.componentInstance.desktopProgressPercent()).toBe(50);
    expect(fixture.componentInstance.gaugeCaption()).toContain('50 % du pack');
  });
});
