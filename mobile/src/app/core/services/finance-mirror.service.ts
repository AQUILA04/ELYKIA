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
      await firstValueFrom(this.http.post(`${this.api}/day-sheets`, {
        businessDate: row.businessDate,
        credit: row.creditAmount,
        tontine: row.tontineAmount,
        adhesion: row.adhesionAmount ?? 0,
        fieldControl: row.fieldControlAmount ?? 0,
        note: row.note,
      }));
      await this.database.markDaySheetSynced(username, row.businessDate);
    }
  }

  async signToday(note: string): Promise<void> {
    const username = this.auth.currentUser?.username;
    if (!username) {
      return;
    }
    const day = localDay();
    const due = await this.database.localDue(username, day);
    try {
      await firstValueFrom(this.http.post(`${this.api}/day-sheets`, {
        businessDate: day,
        credit: due.credit,
        tontine: due.tontine,
        adhesion: 0,
        fieldControl: 0,
        note,
      }));
      await this.database.saveLocalDaySheet({
        commercialUsername: username,
        businessDate: day,
        creditAmount: due.credit,
        tontineAmount: due.tontine,
        note,
        synced: 1,
      });
    } catch (error) {
      await this.database.saveLocalDaySheet({
      commercialUsername: username,
      businessDate: day,
      creditAmount: due.credit,
      tontineAmount: due.tontine,
      note,
      synced: 0,
    });
    throw error;
    }
  }
}

function localDay(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}
