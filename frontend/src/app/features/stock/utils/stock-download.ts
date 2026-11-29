import { HttpResponse } from '@angular/common/http';

/**
 * Nom de fichier annoncé par le serveur (`Content-Disposition`), avec repli.
 * Gère `filename*=UTF-8''…` (RFC 5987) puis `filename="…"`.
 */
export function fileNameFromDisposition(disposition: string | null | undefined, fallback: string): string {
  if (!disposition) {
    return fallback;
  }
  const star = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(disposition);
  if (star?.[1]) {
    try {
      return decodeURIComponent(star[1].trim());
    } catch {
      return star[1].trim();
    }
  }
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(disposition);
  return plain?.[1]?.trim() || fallback;
}

/** Déclenche l'enregistrement d'un fichier reçu en `Blob` (PDF, Excel, CSV). */
export function saveBlob(blob: Blob, filename: string): void {
  const url = window.URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.URL.revokeObjectURL(url);
}

/** Enregistre la réponse d'un téléchargement authentifié (`observe: 'response'`). */
export function saveDownload(response: HttpResponse<Blob>, fallback: string): void {
  if (!response.body) {
    return;
  }
  saveBlob(response.body, fileNameFromDisposition(response.headers.get('Content-Disposition'), fallback));
}
