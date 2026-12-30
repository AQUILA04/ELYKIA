import { RmEnrolmentSheetComponent } from './rm-enrolment-sheet.component';

describe('RmEnrolmentSheetComponent', () => {
  const sheet = (pack: object) => {
    const component = new RmEnrolmentSheetComponent(
      {} as never, {} as never, {} as never, { getPack: () => pack } as never
    );
    component.client = { id: 7, tontineCollector: 'awa' };
    component.ngOnInit();
    component.amount = 200;
    return component;
  };

  it('exige le carnet après la clôture de la collecte', () => {
    const component = sheet({ tontineCollectionClosed: true });
    expect(component.problem()).toContain('carnet');

    component.notebookMonth = '2026-11';
    component.notebookAmount = 4000;

    expect(component.problem()).toBeNull();
    expect(component.buildPayload().fieldControl?.months).toEqual([
      { year: 2026, month: 11, commercialUsername: 'awa', notebookAmount: 4000 }
    ]);
  });

  it("demande la confirmation du droit d'entrée et envoie la session du pack", () => {
    const component = sheet({ tontineSessionId: 3, tontineStaffFee: 500 });
    expect(component.problem()).toContain("droit d'entrée");

    component.feeConfirmed = true;

    expect(component.problem()).toBeNull();
    expect(component.buildPayload().member).toEqual(expect.objectContaining({
      sessionId: 3, membershipFeeAmount: 500, membershipFeeConfirmed: true
    }));
  });

  it('refuse une mise sous 100 FCFA', () => {
    const component = sheet({});
    component.amount = 50;

    expect(component.problem()).toContain('100');
  });
});
