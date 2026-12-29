import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';
import { DatabaseService } from './database.service';

interface OwnDeskPayload {
  creditBalance: number;
  deposits: { id: number; receiptNumber: string; authenticityCode: string; businessDate: string; amount: number; status: string }[];
  gaps: { id: number; businessDate: string; remaining: number; status: string; deferUntil: string | null; note: string | null }[];
}

@Injectable({ providedIn: 'root' })
export class FinanceMirrorService {
  private readonly api = `${environment.apiUrl}/api/v2/finance`;

  constructor(
    private readonly http: HttpClient,
    private readonly auth: AuthService,
    private readonly database: DatabaseService
  ) {}

  async pull(): Promise<void> {
    const username = this.auth.currentUser?.username;
    if (!username) {
      return;
    }
    const desk = await firstValueFrom(this.http.get<OwnDeskPayload>(`${this.api}/own-desk`));
    await this.database.replaceFinanceMirror(username, desk.creditBalance ?? 0, desk.deposits ?? [], desk.gaps ?? []);
    const pending = await this.database.listUnsyncedDaySheets(username);
    for (const row of pending) {
      try {
        await firstValueFrom(this.http.post(`${this.api}/day-sheets`, {
          businessDate: row.businessDate,
          credit: row.creditAmount,
          tontine: row.tontineAmount,
          adhesion: row.adhesionAmount ?? 0,
          fieldControl: row.fieldControlAmount ?? 0,
          tontineMembershipFee: row.tontineMembershipFeeAmount ?? 0,
          note: row.note,
        }));
        await this.database.markDaySheetSynced(username, row.businessDate);
      } catch (error) {
        if (isRefusal(error)) {
          // Journée close ou mois clos : le serveur ne la prendra jamais, on ne la renvoie plus.
          await this.database.markDaySheetSynced(username, row.businessDate, 2);
          continue;
        }
        // Réseau absent : on garde les fiches restantes pour la prochaine synchronisation.
        break;
      }
    }
  }

  /**
   * Signe la journée. Renvoie `SENT` si le serveur l'a reçue, `QUEUED` si elle est gardée sur le téléphone
   * faute de réseau. Un refus du serveur (journée close) lève une erreur avec son message.
   */
  async signToday(note: string): Promise<'SENT' | 'QUEUED'> {
    const username = this.auth.currentUser?.username;
    if (!username) {
      throw new Error('Connectez-vous pour signer la journée.');
    }
    const day = localDay();
    const due = await this.database.localDue(username, day);
    const row = {
      commercialUsername: username,
      businessDate: day,
      creditAmount: due.credit,
      tontineAmount: due.tontine,
      membershipFeeAmount: due.membershipFee,
      note,
    };
    try {
      await firstValueFrom(this.http.post(`${this.api}/day-sheets`, {
        businessDate: day,
        credit: due.credit,
        tontine: due.tontine,
        adhesion: 0,
        fieldControl: 0,
        tontineMembershipFee: due.membershipFee,
        note,
      }));
      await this.database.saveLocalDaySheet({ ...row, synced: 1 });
      return 'SENT';
    } catch (error) {
      if (isRefusal(error)) {
        throw new Error(refusalMessage(error));
      }
      await this.database.saveLocalDaySheet({ ...row, synced: 0 });
      return 'QUEUED';
    }
  }
}

function localDay(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

/** Refus métier du serveur (400 à 499, hors authentification, délai et débit) : renvoyer ne changerait rien. */
function isRefusal(error: unknown): boolean {
  const status = (error as { status?: number })?.status;
  return status != null && status >= 400 && status < 500 && status !== 401 && status !== 408 && status !== 429;
}

function refusalMessage(error: unknown): string {
  const body = (error as { error?: { message?: string } | string })?.error;
  if (typeof body === 'string' && body.trim()) {
    return body;
  }
  if (body && typeof body === 'object' && body.message) {
    return body.message;
  }
  return 'Le serveur a refusé la signature de cette journée.';
}
