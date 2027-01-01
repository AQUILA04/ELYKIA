import { HttpErrorResponse } from '@angular/common/http';
import { refusalMessage } from './refusal-message';

describe('refusalMessage', () => {
  it('rend la raison donnée par le serveur pour un refus', () => {
    const error = new HttpErrorResponse({ status: 400, error: { message: 'Votre compte est en attente de validation.' } });
    expect(refusalMessage(error)).toBe('Votre compte est en attente de validation.');
  });

  it('reste vide pour une panne réseau ou serveur', () => {
    expect(refusalMessage(new HttpErrorResponse({ status: 0 }))).toBe('');
    expect(refusalMessage(new HttpErrorResponse({ status: 500, error: { message: 'x' } }))).toBe('');
    expect(refusalMessage(undefined)).toBe('');
  });
});
