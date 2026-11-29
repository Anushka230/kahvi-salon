import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { StaffDay, StaffMe, StaffSummary } from '../models/api.models';

/** Endpoints for a signed-in STAFF member (their own appointments and earnings only). */
@Injectable({ providedIn: 'root' })
export class StaffApi {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl + '/staff-portal';

  me(): Observable<StaffMe> { return this.http.get<StaffMe>(this.base + '/me'); }
  summary(): Observable<StaffSummary> { return this.http.get<StaffSummary>(this.base + '/summary'); }
  day(date: string): Observable<StaffDay> { return this.http.get<StaffDay>(this.base + '/day', { params: { date } }); }
}
