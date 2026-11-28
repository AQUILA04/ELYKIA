import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { catchError, map, Observable, of } from 'rxjs';
import { environment } from '@env/environment';
import { AppModuleId } from '@core/navigation/app-modules.registry';
import { ElyAttentionItem, ElyKpiTone, ElyPanelRow, ElyPillTone } from '@shared/ui';

export type DashboardPeriod = 'DAY' | 'WEEK' | 'MONTH';

export interface ModuleDashboardKpi {
  id: string;
  label: string;
  value: string;
  subtext?: string | null;
  tone: ElyKpiTone;
  requiredPermission?: string | null;
}

export interface ModuleDashboardTableRow {
  id: string;
  primary: string;
  secondary?: string | null;
  metric: string;
  status?: string | null;
  statusTone?: ElyPillTone | null;
  route?: string | null;
}

export interface ModuleDashboardData {
  moduleId: AppModuleId | string;
  period: string;
  generatedAt: string;
  kpis: readonly ModuleDashboardKpi[];
  attentionPoints: readonly ElyAttentionItem[];
  panelTitle: string;
  panelRows: readonly ElyPanelRow[];
  tableTitle: string;
  tableColumns: readonly string[];
  tableRows: readonly ModuleDashboardTableRow[];
}

interface ApiResponse<T> {
  data?: T;
}

@Injectable({
  providedIn: 'root',
})
export class ModuleDashboardService {
  private readonly http = inject(HttpClient);

  getDashboard(moduleId: AppModuleId, period: DashboardPeriod): Observable<ModuleDashboardData | null> {
    const params = new HttpParams().set('period', period);
    return this.http
      .get<ApiResponse<ModuleDashboardData> | ModuleDashboardData>(
        `${environment.apiUrl}/api/v1/${moduleId}/dashboard`,
        { params },
      )
      .pipe(
        map((res) => {
          if (res && typeof res === 'object' && 'data' in res && res.data) {
            return res.data;
          }
          return (res as ModuleDashboardData) ?? null;
        }),
        catchError(() => of(null)),
      );
  }
}
