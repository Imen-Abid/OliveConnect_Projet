import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface HealthStatus {
  status: string;
}

/**
 * The first real HTTP call this frontend makes -- deliberately hits the
 * backend's one genuinely unauthenticated, non-domain endpoint
 * (/actuator/health, permitAll in SecurityConfig since step 17) rather than
 * a real API feature, so this step can prove the environment/HttpClient/CORS
 * wiring works end-to-end before any feature screen depends on it.
 */
@Injectable({ providedIn: 'root' })
export class HealthService {
  constructor(private readonly http: HttpClient) {}

  check(): Observable<HealthStatus> {
    return this.http.get<HealthStatus>(`${environment.apiBaseUrl}/actuator/health`);
  }
}
