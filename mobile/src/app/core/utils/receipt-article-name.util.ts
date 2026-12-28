/** Espaces multiples ou en bout de fiche : ramenés à un seul pour le ticket. */
function cleanSpaces(value: string | null | undefined): string {
  return String(value ?? '').replace(/\s+/g, ' ').trim();
}

/**
 * Libellé d'un article sur un reçu : nom commercial suivi du nom de l'article.
 * Quand les deux champs contiennent le même texte, il n'est écrit qu'une fois.
 */
export function receiptArticleName(
  article: { commercialName?: string | null; name?: string | null; articleName?: string | null } | null | undefined,
  fallback = 'Article'
): string {
  const commercialName = cleanSpaces(article?.commercialName);
  const name = cleanSpaces(article?.name || article?.articleName);
  if (commercialName && name && commercialName !== name) {
    return `${commercialName} - ${name}`;
  }
  return commercialName || name || cleanSpaces(fallback) || 'Article';
}
