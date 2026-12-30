/**
 * Un profil global n'écrit qu'avec une agence de travail choisie (L4-02). Les autres
 * profils gardent leur agence rattachée : le serveur ignore alors cet en-tête.
 */
export async function workingAgencyHeader(apiUrl: string, token: string): Promise<Record<string, string>> {
  const res = await fetch(`${apiUrl}/api/v1/agencies/all`, { headers: { Authorization: `Bearer ${token}` } });
  if (!res.ok) {
    return {};
  }
  const body = (await res.json()) as { data?: Array<{ id: number; code?: string }> };
  const agencies = body.data ?? [];
  const agency = agencies.find((item) => item.code === 'DEFAULT') ?? agencies[0];
  return agency ? { 'X-Agency-Id': String(agency.id) } : {};
}
