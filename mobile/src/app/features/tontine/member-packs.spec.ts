import { isOfferOpen, packPaymentError, parseMemberPacks, totalDailyStake } from './member-packs';

describe('packs du membre', () => {
  const packs = [
    { packUid: 'a', name: 'Riz', dailyStake: 200 },
    { packUid: 'b', name: 'Huile', dailyStake: 400 },
  ];

  it('refuse 400 sur une mise de 600 sans choix', () => {
    expect(packPaymentError(400, packs, [])).toContain('600');
  });

  it('accepte 400 quand le pack à 400 est désigné, et 1200 sans choix', () => {
    expect(packPaymentError(400, packs, ['b'])).toBeNull();
    expect(packPaymentError(1200, packs, [])).toBeNull();
  });

  it('ne contraint pas un membre à un seul pack', () => {
    expect(packPaymentError(150, packs.slice(0, 1), [])).toBeNull();
  });

  it('lit les packs du membre et ignore un contenu illisible', () => {
    expect(totalDailyStake(parseMemberPacks({ packsJson: JSON.stringify(packs) }))).toBe(600);
    expect(parseMemberPacks({ packsJson: '{' })).toEqual([]);
  });

  it('ferme une offre hors de sa fenêtre d’adhésion', () => {
    const offer = { enrollmentStartDate: '2027-02-01', enrollmentEndDate: '2027-03-01' };
    expect(isOfferOpen(offer, '2027-03-01')).toBe(true);
    expect(isOfferOpen(offer, '2027-03-02')).toBe(false);
    expect(isOfferOpen(offer, '2027-01-31')).toBe(false);
  });
});
