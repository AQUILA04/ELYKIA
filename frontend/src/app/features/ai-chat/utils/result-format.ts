/** Présentation des résultats de requêtes : en-têtes en français, montants, dates, export. */

const WORDS: Record<string, string> = {
  agency: 'agence', amount: 'montant', article: 'article', articles: 'articles', balance: 'solde',
  begin: 'début', city: 'ville', client: 'client', clients: 'clients', code: 'code',
  collected: 'encaissé', collection: 'encaissement', collections: 'encaissements',
  collector: 'commercial', commercial: 'commercial', count: 'nombre', created: 'créé', credit: 'crédit',
  daily: 'journalier', date: 'date', delivery: 'livraison', end: 'fin', expected: 'prévue',
  firstname: 'prénom', lastname: 'nom', late: 'retard', name: 'nom', number: 'numéro', paid: 'payé',
  phone: 'téléphone', price: 'prix', quantity: 'quantité', remaining: 'restant', sales: 'ventes',
  stake: 'mise', status: 'statut', stock: 'stock', tontine: 'tontine', total: 'total', type: 'type',
  username: 'identifiant',
};

/** Colonnes fréquentes dont la traduction mot à mot serait bancale. */
const COLUMNS: Record<string, string> = {
  commercial_username: 'Commercial',
  client_name: 'Client',
  first_date: 'Première date',
  last_date: 'Dernière date',
};

const AMOUNT = /amount|montant|price|prix|balance|solde|stake|revenue|recette/i;
const NOT_AMOUNT = /count|nombre|quantity|quantite|(^|_)nb(_|$)/i;
const RAW_NUMBER = /(^|_)id$|year|annee|phone|code|numero|number/i;
const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2}))?/;

export function isAmountColumn(column: string): boolean {
  return AMOUNT.test(column) && !NOT_AMOUNT.test(column);
}

export function columnLabel(column: string): string {
  const snake = column.replace(/([a-z])([A-Z])/g, '$1_$2').toLowerCase();
  if (COLUMNS[snake]) {
    return COLUMNS[snake];
  }
  const words = snake.split(/[_\s]+/).filter(Boolean);
  const isCount = words.length > 1 && words[words.length - 1] === 'count';
  const translated = (isCount ? words.slice(0, -1) : words).map((word) => WORDS[word] ?? word).join(' ');
  const label = isCount ? `nombre de ${translated}` : translated;
  const capitalized = label.charAt(0).toUpperCase() + label.slice(1);
  return isAmountColumn(column) ? `${capitalized} (FCFA)` : capitalized;
}

export function formatCell(column: string, value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  if (typeof value === 'boolean') {
    return value ? 'Oui' : 'Non';
  }
  if (typeof value === 'number') {
    return RAW_NUMBER.test(column)
      ? String(value)
      : value.toLocaleString('fr-FR', { maximumFractionDigits: 2 });
  }
  const text = String(value);
  // Découpage textuel : une date sans heure ne doit pas changer de jour selon le fuseau.
  const date = ISO_DATE.exec(text);
  if (date) {
    const [, year, month, day, hour, minute] = date;
    return `${day}/${month}/${year}${hour ? ` ${hour}:${minute}` : ''}`;
  }
  return text;
}

export function isNumericColumn(column: string, rows: Record<string, unknown>[]): boolean {
  const values = rows.map((row) => row[column]).filter((v) => v !== null && v !== undefined);
  return values.length > 0 && !RAW_NUMBER.test(column) && values.every((v) => typeof v === 'number');
}

/** CSV pour tableur français (séparateur `;`), sans cellule interprétable comme formule. */
export function toCsv(columns: string[], rows: Record<string, unknown>[]): string {
  const cell = (value: unknown): string => {
    if (value === null || value === undefined) {
      return '';
    }
    let text = typeof value === 'number' ? String(value).replace('.', ',') : String(value);
    if (typeof value !== 'number' && /^[=+\-@\t\r]/.test(text)) {
      text = `'${text}`;
    }
    return /[";\n\r]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
  };
  return [
    columns.map((column) => cell(columnLabel(column))).join(';'),
    ...rows.map((row) => columns.map((column) => cell(row[column])).join(';')),
  ].join('\r\n');
}
