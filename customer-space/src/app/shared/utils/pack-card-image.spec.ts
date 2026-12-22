import { packCardImage } from './pack-card-image';

describe('packCardImage', () => {
  const cards = [
    { title: 'Pack Famille', subtitle: 'Maison', image: 'assets/company-pack/pack-famille.jpg' },
    { title: 'Nos Vivres', subtitle: 'Qualité', image: 'assets/company-pack/pack-vivres.jpg' },
  ];

  it('returns the marketing image when the pack name matches a card', () => {
    expect(packCardImage('Pack Famille 2026', cards)).toBe('assets/company-pack/pack-famille.jpg');
  });

  it('returns null when no marketing card matches', () => {
    expect(packCardImage('Lot scolaire', cards)).toBeNull();
  });
});
