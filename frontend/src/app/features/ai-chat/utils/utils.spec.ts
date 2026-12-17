import { describe, expect, it } from 'vitest';
import { groupConversations } from './group-conversations';
import { renderMarkdown } from './markdown';
import { columnLabel, formatCell, toCsv } from './result-format';

describe('renderMarkdown', () => {
  it('met en forme le gras et les listes', () => {
    const html = renderMarkdown('**Total**\n\n- un\n- deux');
    expect(html).toContain('<strong>Total</strong>');
    expect(html).toContain('<li>un</li>');
  });

  it('ne produit ni lien, ni image, ni HTML brut', () => {
    const html = renderMarkdown('[ici](https://exemple.test/x) ![alt](https://exemple.test/i.png) <img src=x>');
    expect(html).not.toContain('<a ');
    expect(html).not.toContain('<img');
    expect(html).toContain('ici');
    expect(html).toContain('alt');
  });
});

describe('résultats', () => {
  it('traduit les colonnes et signale les montants', () => {
    expect(columnLabel('total_amount_paid')).toBe('Total montant payé (FCFA)');
    expect(columnLabel('client_count')).toBe('Nombre de client');
    expect(columnLabel('commercialUsername')).toBe('Commercial');
    expect(columnLabel('last_date')).toBe('Dernière date');
  });

  it('formate dates, montants et identifiants', () => {
    expect(formatCell('begin_date', '2026-12-01')).toBe('01/12/2026');
    expect(formatCell('total_amount', 1245000)).toMatch(/^1\s245\s000$/);
    expect(formatCell('client_id', 12345)).toBe('12345');
    expect(formatCell('status', null)).toBe('—');
  });

  it('exporte un CSV sans formule exécutable', () => {
    expect(toCsv(['name', 'balance'], [{ name: '=1+1;x', balance: -5 }])).toBe(
      'Nom;Solde (FCFA)\r\n"\'=1+1;x";-5'
    );
  });
});

describe('groupConversations', () => {
  const at = (id: string, updatedAt: string, title = id) =>
    ({ id, title, updatedAt, createdAt: updatedAt, status: 'ACTIVE' });

  it('classe par date et filtre sans tenir compte des accents', () => {
    const list = [
      at('a', '2026-12-17T09:00:00', 'Écart'),
      at('b', '2026-12-13T09:00:00'),
      at('c', '2026-11-01T09:00:00'),
    ];
    const now = new Date('2026-12-17T12:00:00');
    expect(groupConversations(list, '', now).map((g) => g.label)).toEqual([
      "Aujourd'hui",
      '7 derniers jours',
      'Plus anciennes',
    ]);
    expect(groupConversations(list, 'ecart', now)[0].items.map((c) => c.id)).toEqual(['a']);
  });
});
