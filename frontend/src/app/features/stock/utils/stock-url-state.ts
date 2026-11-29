import { ActivatedRoute, Router } from '@angular/router';

/** Lit un entier positif dans les paramètres d'URL, avec repli. */
export function readIntParam(route: ActivatedRoute, key: string, fallback: number): number {
  const raw = route.snapshot.queryParamMap.get(key);
  const value = Number(raw ?? fallback);
  return Number.isFinite(value) && value >= 0 ? value : fallback;
}

/**
 * Reporte l'état d'une liste (page, taille, filtres) dans l'URL sans empiler l'historique,
 * pour qu'un rechargement ou un lien partagé rouvre la même vue (contrat §10.4).
 * Les valeurs vides, nulles ou par défaut sont retirées de l'URL.
 */
export function writeListState(
  router: Router,
  route: ActivatedRoute,
  params: Record<string, string | number | null | undefined>,
): void {
  const queryParams: Record<string, string | number | null> = {};
  Object.entries(params).forEach(([k, v]) => {
    queryParams[k] = v === '' || v === undefined ? null : v;
  });
  router.navigate([], { relativeTo: route, queryParams, queryParamsHandling: 'merge', replaceUrl: true });
}
