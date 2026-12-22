import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { CustomerCompanyPackService } from './customer-company-pack.service';

describe('CustomerCompanyPackService', () => {
  let service: CustomerCompanyPackService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
    });
    service = TestBed.inject(CustomerCompanyPackService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('loads slides and marketing cards from the pack manifest', async () => {
    const promise = service.init();
    http.expectOne('assets/company-pack/manifest.json').flush({
      slug: 'amenouveve-yaveh',
      supportHours: 'Lomé · Togo',
      heroSlides: [{ title: 'Vivres', text: 'Lots', image: 'assets/company-pack/hero-vivres.jpg' }],
      marketingCards: [{ title: 'Pack Famille', subtitle: 'Maison', image: null }],
    });
    await promise;
    expect(service.manifest().heroSlides.length).toBe(1);
    expect(service.manifest().marketingCards[0].title).toBe('Pack Famille');
    expect(service.manifest().supportHours).toBe('Lomé · Togo');
  });

  it('keeps an empty manifest when the pack file is missing', async () => {
    const promise = service.init();
    http.expectOne('assets/company-pack/manifest.json').flush('missing', { status: 404, statusText: 'Not Found' });
    await promise;
    expect(service.manifest().heroSlides).toEqual([]);
    expect(service.manifest().marketingCards).toEqual([]);
  });
});
