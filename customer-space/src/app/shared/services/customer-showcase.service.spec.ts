import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { CustomerShowcaseService } from './customer-showcase.service';
import { environment } from '../../../environments/environment';

describe('CustomerShowcaseService', () => {
  let service: CustomerShowcaseService;
  let http: HttpTestingController;
  const endpoint = `${environment.apiUrl.replace(/\/+$/, '')}/api/public/customer/showcase`;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
    });
    service = TestBed.inject(CustomerShowcaseService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('loads published packs from the public showcase endpoint', () => {
    let result: unknown;
    service.listPublishedPacks().subscribe((packs) => (result = packs));
    http.expectOne(endpoint).flush([{ id: 1, name: 'Pack Famille', description: 'Maison' }]);
    expect(result).toEqual([{ id: 1, name: 'Pack Famille', description: 'Maison' }]);
  });

  it('falls back to an empty list when the showcase is unavailable', () => {
    let result: unknown;
    service.listPublishedPacks().subscribe((packs) => (result = packs));
    http.expectOne(endpoint).flush('nope', { status: 500, statusText: 'err' });
    expect(result).toEqual([]);
  });
});
