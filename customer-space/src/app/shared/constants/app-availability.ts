/** Message affiché lorsque l'espace client est désactivé via feature flag. */
export function appUnavailableMessage(companyName: string): string {
  return `L'application est indisponible pour le moment. Veuillez contacter l'agence ${companyName} pour plus d'informations.`;
}

/** @deprecated use appUnavailableMessage(companyName) */
export const APP_UNAVAILABLE_MESSAGE = appUnavailableMessage('AMENOUVEVE-YAVEH');
