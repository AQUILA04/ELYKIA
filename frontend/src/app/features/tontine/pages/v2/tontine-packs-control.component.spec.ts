import { TestBed } from '@angular/core/testing';
import { AlertService } from '@shared/service/alert.service';
import { TontinePackV2Service } from '../../services/tontine-pack-v2.service';
import { TontinePacksControlComponent } from './tontine-packs-control.component';

describe('TontinePacksControlComponent', () => {
  it('exports a CSV that Excel cannot evaluate as a formula', () => {
    TestBed.configureTestingModule({
      providers: [
        { provide: TontinePackV2Service, useValue: {} },
        { provide: AlertService, useValue: {} },
      ],
    });
    const component = TestBed.runInInjectionContext(() => new TontinePacksControlComponent());

    const csv = component.toCsv([
      {
        memberId: 1, clientName: '=cmd|x', commercialUsername: 'com1', enrolledBy: 'chef',
        registrationDate: '2026-12-01T10:00:00', status: 'PENDING', late: true,
        confirmationDelayHours: null, rejectedReason: null, carnetGaps: 0, packCount: 2,
      },
    ]);

    expect(csv).toContain(`"'=cmd|x"`);
    expect(csv).toContain('"En attente";"oui"');
  });
});
