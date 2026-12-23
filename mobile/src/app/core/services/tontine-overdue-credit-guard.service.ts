import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface MobileOverdueCreditPreview {
  memberId: number;
  availableContribution: number;
  totalOverdueRemaining: number;
  amountToSettle: number;
  remainingForDelivery: number;
  canDeliverGoods: boolean;
}

/**
 * Lot 4 (Mobile) : vérifie le crédit échu auprès du serveur avant remise tontine.
 * Hors ligne, si le téléphone ne peut pas confirmer le reste crédit à jour, la remise est refusée
 * jusqu'à synchronisation pour éviter de livrer sans imputer un crédit échu.
 */
@Injectable({ providedIn: 'root' })
export class MobileTontineOverdueCreditGuardService {
  private readonly baseUrl = `${environment.apiUrl}/v1/tontines/members`;

  constructor(private readonly http: HttpClient) {}

  async fetchPreviewOrThrowOffline(memberId: number): Promise<MobileOverdueCreditPreview> {
    try {
      const res = await firstValueFrom(
        this.http.get<any>(`${this.baseUrl}/${memberId}/overdue-credit-preview`),
      );
      if (!res?.data) {
        throw new Error('Réponse invalide lors du contrôle du crédit échu.');
      }
      return res.data as MobileOverdueCreditPreview;
    } catch {
      throw new Error(
        'Connexion requise : impossible de vérifier le reste crédit échu du client hors ligne. Synchronisez avant la remise.',
      );
    }
  }
}
