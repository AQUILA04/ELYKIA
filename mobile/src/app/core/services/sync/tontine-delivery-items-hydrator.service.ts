import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Store } from '@ngrx/store';
import { firstValueFrom } from 'rxjs';
import { take, timeout } from 'rxjs/operators';
import { environment } from 'src/environments/environment';
import { selectToken } from '../../../store/auth/auth.selectors';
import { TontineDeliveryRepository } from '../../repositories/tontine-delivery.repository';
import { TontineDeliveryItem } from '../../../models/tontine.model';
import { ConnectivityService } from '../connectivity.service';
import { LoggerService } from '../logger.service';

/**
 * Rapatrie en local les articles d'une commande tontine dont les lignes manquent sur le téléphone.
 *
 * Pourquoi : la liste des membres (`GET /tontines/members`) ne renvoie pas toujours les articles de la
 * commande ; la commande est alors enregistrée sans ses lignes et l'écran affiche « Aucun article ».
 * Les articles sont stockés dans SQLite : une fois rapatriés, ils s'affichent aussi hors ligne.
 * Hors ligne (ou en cas d'échec), rien n'est modifié et la méthode renvoie `false`.
 */
@Injectable({ providedIn: 'root' })
export class TontineDeliveryItemsHydrator {
  private readonly apiUrl = environment.apiUrl + '/api/v1';
  private readonly inFlight = new Map<string, Promise<boolean>>();

  constructor(
    private readonly http: HttpClient,
    private readonly store: Store,
    private readonly deliveryRepo: TontineDeliveryRepository,
    private readonly connectivity: ConnectivityService,
    private readonly log: LoggerService
  ) {}

  /** `true` si des articles ont été enregistrés en local pour cette commande. */
  hydrate(deliveryId: string, memberId: string): Promise<boolean> {
    const key = `${deliveryId}:${memberId}`;
    const running = this.inFlight.get(key);
    if (running) {
      return running;
    }
    const task = this.doHydrate(deliveryId, memberId)
      .catch(error => {
        void this.log.log(`TontineDeliveryItemsHydrator: échec pour la commande ${deliveryId}: ${String(error?.message ?? error)}`);
        return false;
      })
      .finally(() => this.inFlight.delete(key));
    this.inFlight.set(key, task);
    return task;
  }

  private async doHydrate(deliveryId: string, memberId: string): Promise<boolean> {
    // Seules les commandes connues du serveur (ID numérique) ont des articles à rapatrier.
    if (!/^\d+$/.test(String(deliveryId)) || !/^\d+$/.test(String(memberId))) {
      return false;
    }
    if ((await this.deliveryRepo.getItems(deliveryId)).length > 0) {
      return false;
    }
    if (!(await this.connectivity.checkBackendReachable())) {
      return false;
    }

    const token = await firstValueFrom(this.store.select(selectToken).pipe(take(1)));
    let headers = new HttpHeaders();
    if (token) {
      headers = headers.set('Authorization', `Bearer ${token}`);
    }
    const response: any = await firstValueFrom(
      this.http.get<any>(`${this.apiUrl}/tontines/deliveries/member/${memberId}`, { headers }).pipe(timeout(15000))
    );
    const remote = response?.data;
    if (!remote || String(remote.id) !== String(deliveryId) || !Array.isArray(remote.items) || remote.items.length === 0) {
      return false;
    }

    const items: TontineDeliveryItem[] = remote.items
      .map((i: any) => ({
        id: String(i.id),
        tontineDeliveryId: String(deliveryId),
        articleId: String(i.articleId ?? i.articles?.id ?? i.article?.id ?? ''),
        quantity: i.quantity,
        unitPrice: i.unitPrice,
        totalPrice: i.totalPrice,
        salePackMode: i.salePackMode ?? undefined,
        packCount: i.packCount ?? undefined,
        unitsPerPack: i.unitsPerPack ?? undefined,
        packLabel: i.packLabel ?? undefined
      }))
      .filter((i: TontineDeliveryItem) => i.articleId !== '');
    if (items.length === 0) {
      return false;
    }
    return this.deliveryRepo.saveServerItems(deliveryId, items);
  }
}
