import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { fileNameFromDisposition, saveDownload } from './stock-download';

describe('stock-download', () => {
  afterEach(() => vi.restoreAllMocks());

  it('lit le nom de fichier annoncé par le serveur, encodé ou non, avec repli', () => {
    expect(fileNameFromDisposition("attachment; filename*=UTF-8''BC-2026-0042.pdf", 'x.pdf')).toBe('BC-2026-0042.pdf');
    expect(fileNameFromDisposition('attachment; filename="journal-stock.xlsx"', 'x.xlsx')).toBe('journal-stock.xlsx');
    expect(fileNameFromDisposition(
      'attachment; filename="CL_TURE.pdf"; filename*=UTF-8\'\'CL%C3%94TURE.pdf', 'x.pdf')).toBe('CLÔTURE.pdf');
    expect(fileNameFromDisposition(null, 'repli.pdf')).toBe('repli.pdf');
  });

  it('enregistre le fichier sous le nom du serveur', () => {
    const create = vi.spyOn(window.URL, 'createObjectURL').mockReturnValue('blob:1');
    vi.spyOn(window.URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    const response = new HttpResponse<Blob>({
      body: new Blob(['%PDF']),
      headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename="AJ-12.pdf"' }),
    });

    saveDownload(response, 'repli.pdf');

    expect(create).toHaveBeenCalledOnce();
    expect(click).toHaveBeenCalledOnce();
    const link = click.mock.contexts[0] as HTMLAnchorElement;
    expect(link.download).toBe('AJ-12.pdf');
  });
});
