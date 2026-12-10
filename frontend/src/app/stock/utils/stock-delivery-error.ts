const DELIVERY_FAILURE =
  "La livraison n'a pas pu être enregistrée. Aucune quantité n'est sortie du stock. Réessayez, ou prévenez le gestionnaire si cela se reproduit.";

const TECHNICAL = /duplicate key|unique constraint|violates|psql|hibernate|dataintegrity|constraintviolation|syntax error|null value in column|\bSQL\b|ERROR\s*:/i;

/** Message affiché au magasinier. Un texte SQL ou vide est remplacé. */
export function readableDeliveryError(message: string | null | undefined): string {
  const text = (message ?? '').trim();
  if (!text || TECHNICAL.test(text)) {
    return DELIVERY_FAILURE;
  }
  return text;
}
