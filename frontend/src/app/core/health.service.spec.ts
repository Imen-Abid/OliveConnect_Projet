import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from '../../environments/environment';
import { HealthService } from './health.service';

/**
 * Unlike the backend's integration-style tests (real MongoDB, real HTTP via
 * MockMvc), a frontend unit test mocks the HTTP boundary instead of hitting a
 * real server -- HttpTestingController intercepts the request this service
 * issues and lets the test hand back a canned response, so this test (and
 * the whole suite) runs instantly with no backend process required.
 */
describe('HealthService', () => {
  let service: HealthService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(HealthService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('requests the backend actuator health endpoint and returns its status', () => {
    let result: { status: string } | undefined;
    service.check().subscribe((status) => (result = status));

    const req = httpMock.expectOne(`${environment.apiBaseUrl}/actuator/health`);
    expect(req.request.method).toBe('GET');
    req.flush({ status: 'UP' });

    expect(result).toEqual({ status: 'UP' });
  });
});
