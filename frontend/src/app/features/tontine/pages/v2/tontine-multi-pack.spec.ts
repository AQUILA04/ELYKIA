import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { AlertService } from '@shared/service/alert.service';
import { ClientService } from '@features/client/service/client.service';
import { TontinePackV2Service } from '../../services/tontine-pack-v2.service';
import { TontineV2Service } from '../../tontine-v2.service';
import { TontineCollectionFormComponent } from './tontine-collection-form.component';
import { TontineEnrollComponent } from './tontine-enroll.component';

describe('Adhésion et collecte à plusieurs packs', () => {
  const api = {
    sessions: vi.fn(() => of({ content: [{ id: 3, name: '2027', status: 'ACTIVE' }] })),
    enrollMember: vi.fn(() => of({})),
    member: vi.fn(() => of({ id: 12, clientName: 'Ama Koffi' })),
    recordCollection: vi.fn(() => of({ id: 1 })),
  };
  const packApi = {
    listPublished: vi.fn(() => of([
      { id: 7, name: 'Riz', associatedDailyStake: 200 },
      { id: 8, name: 'Huile', associatedDailyStake: 400 },
    ])),
    memberPacks: vi.fn(() => of([
      { packId: 7, packName: 'Riz', dailyStake: 200, startDate: '2027-02-01' },
      { packId: 8, packName: 'Huile', dailyStake: 400, startDate: '2027-02-01' },
    ])),
  };

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: TontineV2Service, useValue: api },
        { provide: TontinePackV2Service, useValue: packApi },
        { provide: ClientService, useValue: {} },
        { provide: AlertService, useValue: { showWarning: vi.fn(), showError: vi.fn(), showSuccess: vi.fn() } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => '12' } } } },
      ],
    });
  });

  it('impose la somme des mises des packs choisis et les envoie', () => {
    const component = TestBed.runInInjectionContext(() => new TontineEnrollComponent());
    component.ngOnInit();
    component.togglePack(7);
    component.togglePack(8);
    component.pickClient({ id: 55 } as never);
    component.submit();

    expect(component.amount).toBe(600);
    expect(api.enrollMember).toHaveBeenCalledWith(expect.objectContaining({ amount: 600, tontinePackIds: [7, 8] }));
  });

  it('désigne le pack couvert par un versement partiel', () => {
    const component = TestBed.runInInjectionContext(() => new TontineCollectionFormComponent());
    component.ngOnInit();
    component.togglePack(8);
    component.amount = 400;
    component.submit();

    expect(component.memberPacks().length).toBe(2);
    expect(api.recordCollection).toHaveBeenCalledWith(expect.objectContaining({ memberId: 12, coveredPackIds: [8] }));
  });
});
