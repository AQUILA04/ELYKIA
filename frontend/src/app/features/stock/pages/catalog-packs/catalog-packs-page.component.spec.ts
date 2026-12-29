import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { NgxPermissionsService } from 'ngx-permissions';
import { AlertService } from '@shared/service/alert.service';
import { ItemService } from '@features/article/service/item.service';
import { CatalogPackService } from '../../services/catalog-pack.service';
import { CatalogPacksPageComponent } from './catalog-packs-page.component';

describe('CatalogPacksPageComponent', () => {
  let service: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(() => {
    service = {
      list: vi.fn().mockReturnValue(of({
        content: [{
          id: 1, code: 'PACK-OR', name: 'Pack Or', status: 'DRAFT', currentVersionNumber: 1,
          usages: ['TONTINE'], usedByOffer: false, items: [{ id: 1, articleId: 2, articleName: 'Riz', quantity: 1, unitsPerPack: 1, salePackMode: 'UNIT', articleEnabled: true }],
          versions: [],
        }],
        page: { size: 50, number: 0, totalElements: 1, totalPages: 1 },
      })),
      activate: vi.fn().mockReturnValue(of({})),
    };
    TestBed.configureTestingModule({
      imports: [CatalogPacksPageComponent],
      providers: [
        { provide: CatalogPackService, useValue: service },
        { provide: ItemService, useValue: { getEnabledArticlesPage: vi.fn().mockReturnValue(of({ data: { content: [] } })) } },
        { provide: AlertService, useValue: { showError: vi.fn(), toastSuccess: vi.fn(), showConfirmation: vi.fn() } },
        { provide: NgxPermissionsService, useValue: { getPermission: () => true } },
      ],
    });
  });

  it('loads catalog packs', () => {
    const fixture = TestBed.createComponent(CatalogPacksPageComponent);
    fixture.detectChanges();
    expect(service['list']).toHaveBeenCalled();
    expect(fixture.componentInstance.packs().length).toBe(1);
    expect(fixture.nativeElement.textContent).toContain('PACK-OR');
  });
});
