import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import {
  AdminAppointment, AdminNotifySettings, AppointmentStatus, CustomerDetail, CustomerSummary, NotificationFeed, BookingSettings, BusinessHours, Category, ContactMessage, ContactSettings,
  AnCalendarMonth, AnDailyReport, AnOverview, DashboardSummary, GalleryCategory, GalleryPhoto, Holiday, Page, Review, ServiceItem, SmsLog, SmsSettings, StaffMember, PosAppointmentRow, PosCallRow, PosCallSummary, PosCustomerDetail, PosCustomerRow, PosFilter, PosHourStat, PosImportBatch, PosImportPreview, PosImportResult, PosMeta, PosPeriodStat, PosServiceLineRow, PosStylistStat, PosSummary,
} from '../models/api.models';

export interface AppointmentFilter {
  q?: string; from?: string; to?: string; serviceId?: string; staffId?: string; status?: AppointmentStatus | ''; page?: number; size?: number;
}
export type ServicePayload = Omit<ServiceItem, 'id' | 'categoryName'>;
export type StaffPayload = Omit<StaffMember, 'id'>;

/** JWT-protected endpoints. The auth interceptor adds the token. */
@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl + '/admin';

  analytics(from: string, to: string): Observable<AnOverview> {
    return this.http.get<AnOverview>(this.base + '/dashboard/analytics', { params: { from, to } });
  }
  calendar(month: string): Observable<AnCalendarMonth> { return this.http.get<AnCalendarMonth>(this.base + '/dashboard/calendar', { params: { month } }); }
  dailyReport(date: string): Observable<AnDailyReport> { return this.http.get<AnDailyReport>(this.base + '/dashboard/daily', { params: { date } }); }

  dashboard(): Observable<DashboardSummary> { return this.http.get<DashboardSummary>(this.base + '/dashboard/summary'); }

  // imported POS history (reports)
  private posParams(f: PosFilter, extra: Record<string, string | number | boolean | undefined> = {}): HttpParams {
    let params = new HttpParams();
    for (const [k, v] of Object.entries({ ...f, ...extra })) {
      if (v !== undefined && v !== null && v !== '') params = params.set(k, String(v));
    }
    return params;
  }
  posMeta(): Observable<PosMeta> { return this.http.get<PosMeta>(this.base + '/pos/meta'); }
  posSummary(f: PosFilter): Observable<PosSummary> { return this.http.get<PosSummary>(this.base + '/pos/summary', { params: this.posParams(f) }); }
  posByStylist(f: PosFilter): Observable<PosStylistStat[]> { return this.http.get<PosStylistStat[]>(this.base + '/pos/by-stylist', { params: this.posParams(f) }); }
  posByHour(f: PosFilter): Observable<PosHourStat[]> { return this.http.get<PosHourStat[]>(this.base + '/pos/by-hour', { params: this.posParams(f) }); }
  posReport(f: PosFilter, granularity: 'DAY' | 'MONTH'): Observable<PosPeriodStat[]> { return this.http.get<PosPeriodStat[]>(this.base + '/pos/report', { params: this.posParams(f, { granularity }) }); }
  posAppointments(f: PosFilter, q: string, page: number): Observable<Page<PosAppointmentRow>> { return this.http.get<Page<PosAppointmentRow>>(this.base + '/pos/appointments', { params: this.posParams(f, { q, page, size: 15 }) }); }
  posCustomers(f: PosFilter, q: string, page: number): Observable<Page<PosCustomerRow>> { return this.http.get<Page<PosCustomerRow>>(this.base + '/pos/customers', { params: this.posParams(f, { q, page, size: 15 }) }); }
  posCustomer(id: number): Observable<PosCustomerDetail> { return this.http.get<PosCustomerDetail>(this.base + '/pos/customers/' + id); }
  posCalls(f: PosFilter, q: string, page: number): Observable<Page<PosCallRow>> { return this.http.get<Page<PosCallRow>>(this.base + '/pos/calls', { params: this.posParams({ date: f.date, month: f.month }, { q, page, size: 15 }) }); }
  posCallSummary(f: PosFilter): Observable<PosCallSummary> { return this.http.get<PosCallSummary>(this.base + '/pos/calls/summary', { params: this.posParams({ date: f.date, month: f.month }) }); }
  posServiceLines(f: PosFilter, page: number, size = 15, q = ''): Observable<Page<PosServiceLineRow>> { return this.http.get<Page<PosServiceLineRow>>(this.base + '/pos/service-lines', { params: this.posParams(f, { page, size, q }) }); }
  posImportPreview(file: File): Observable<PosImportPreview> {
    const body = new FormData();
    body.append('file', file, file.name);
    return this.http.post<PosImportPreview>(this.base + '/pos/import/preview', body);
  }
  posImportConfirm(jobId: string): Observable<PosImportResult> { return this.http.post<PosImportResult>(this.base + '/pos/import/' + jobId + '/confirm', {}); }
  posImportCancel(jobId: string): Observable<void> { return this.http.delete<void>(this.base + '/pos/import/' + jobId); }
  posImports(): Observable<PosImportBatch[]> { return this.http.get<PosImportBatch[]>(this.base + '/pos/imports'); }

  // appointments
  appointments(f: AppointmentFilter): Observable<Page<AdminAppointment>> {
    let params = new HttpParams();
    for (const [k, v] of Object.entries(f)) if (v !== undefined && v !== null && v !== '') params = params.set(k, String(v));
    return this.http.get<Page<AdminAppointment>>(this.base + '/appointments', { params });
  }
  confirm(id: string): Observable<AdminAppointment> { return this.http.put<AdminAppointment>(this.base + '/appointments/' + id + '/confirm', {}); }
  noShow(id: string): Observable<AdminAppointment> { return this.http.put<AdminAppointment>(this.base + '/appointments/' + id + '/no-show', {}); }
  cancel(id: string, reason: string | null): Observable<AdminAppointment> { return this.http.put<AdminAppointment>(this.base + '/appointments/' + id + '/cancel', { reason }); }
  complete(id: string, amountPaid: number | null, method = 'CASH'): Observable<AdminAppointment> { return this.http.put<AdminAppointment>(this.base + '/appointments/' + id + '/complete', { amountPaid, method }); }
  markRefunded(id: string): Observable<AdminAppointment> { return this.http.put<AdminAppointment>(this.base + '/appointments/' + id + '/mark-refunded', {}); }
  reschedule(id: string, startsAt: string, staffId: string | null): Observable<AdminAppointment> {
    return this.http.put<AdminAppointment>(this.base + '/appointments/' + id + '/reschedule', { startsAt, staffId });
  }

  // services & categories
  services(): Observable<ServiceItem[]> { return this.http.get<ServiceItem[]>(this.base + '/services'); }
  createService(p: ServicePayload): Observable<ServiceItem> { return this.http.post<ServiceItem>(this.base + '/services', p); }
  updateService(id: string, p: ServicePayload): Observable<ServiceItem> { return this.http.put<ServiceItem>(this.base + '/services/' + id, p); }
  deleteService(id: string): Observable<void> { return this.http.delete<void>(this.base + '/services/' + id); }
  categories(): Observable<Category[]> { return this.http.get<Category[]>(this.base + '/service-categories'); }
  saveCategory(c: Partial<Category> & { name: string }): Observable<Category> {
    const body = { name: c.name, description: c.description ?? null, sortOrder: c.sortOrder ?? 0 };
    return c.id ? this.http.put<Category>(this.base + '/service-categories/' + c.id, body) : this.http.post<Category>(this.base + '/service-categories', body);
  }
  deleteCategory(id: string): Observable<void> { return this.http.delete<void>(this.base + '/service-categories/' + id); }

  // staff
  staff(): Observable<StaffMember[]> { return this.http.get<StaffMember[]>(this.base + '/staff'); }
  createStaff(p: StaffPayload): Observable<StaffMember> { return this.http.post<StaffMember>(this.base + '/staff', p); }
  updateStaff(id: string, p: StaffPayload): Observable<StaffMember> { return this.http.put<StaffMember>(this.base + '/staff/' + id, p); }
  deleteStaff(id: string): Observable<void> { return this.http.delete<void>(this.base + '/staff/' + id); }

  // gallery & uploads
  gallery(): Observable<GalleryPhoto[]> { return this.http.get<GalleryPhoto[]>(this.base + '/gallery'); }
  saveGalleryPhoto(p: { id?: string; category: GalleryCategory; title: string | null; imageUrl: string; sortOrder: number }): Observable<GalleryPhoto> {
    const body = { category: p.category, title: p.title, imageUrl: p.imageUrl, sortOrder: p.sortOrder };
    return p.id ? this.http.put<GalleryPhoto>(this.base + '/gallery/' + p.id, body) : this.http.post<GalleryPhoto>(this.base + '/gallery', body);
  }
  deleteGalleryPhoto(id: string): Observable<void> { return this.http.delete<void>(this.base + '/gallery/' + id); }
  upload(file: File): Observable<{ url: string }> {
    const form = new FormData();
    form.append('file', file);
    return this.http.post<{ url: string }>(this.base + '/uploads', form);
  }

  // settings
  businessHours(): Observable<BusinessHours> { return this.http.get<BusinessHours>(this.base + '/settings/business-hours'); }
  saveBusinessHours(b: BusinessHours): Observable<BusinessHours> { return this.http.put<BusinessHours>(this.base + '/settings/business-hours', b); }
  holidays(): Observable<Holiday[]> { return this.http.get<Holiday[]>(this.base + '/settings/holidays'); }
  addHoliday(date: string, name: string): Observable<Holiday> { return this.http.post<Holiday>(this.base + '/settings/holidays', { date, name }); }
  deleteHoliday(id: string): Observable<void> { return this.http.delete<void>(this.base + '/settings/holidays/' + id); }
  bookingSettings(): Observable<BookingSettings> { return this.http.get<BookingSettings>(this.base + '/settings/booking'); }
  saveBookingSettings(b: BookingSettings): Observable<BookingSettings> { return this.http.put<BookingSettings>(this.base + '/settings/booking', b); }
  contactSettings(): Observable<ContactSettings> { return this.http.get<ContactSettings>(this.base + '/settings/contact'); }
  saveContactSettings(c: ContactSettings): Observable<ContactSettings> { return this.http.put<ContactSettings>(this.base + '/settings/contact', c); }
  smsSettings(): Observable<SmsSettings> { return this.http.get<SmsSettings>(this.base + '/settings/sms'); }
  saveSmsSettings(s: SmsSettings): Observable<SmsSettings> { return this.http.put<SmsSettings>(this.base + '/settings/sms', { enabled: s.enabled, reminderHours: s.reminderHours }); }

  // reviews
  reviews(): Observable<Review[]> { return this.http.get<Review[]>(this.base + '/reviews'); }
  saveReview(r: { id?: string; authorName: string; rating: number; text: string; source: string | null; published: boolean }): Observable<Review> {
    const body = { authorName: r.authorName, rating: r.rating, text: r.text, source: r.source, published: r.published };
    return r.id ? this.http.put<Review>(this.base + '/reviews/' + r.id, body) : this.http.post<Review>(this.base + '/reviews', body);
  }
  deleteReview(id: string): Observable<void> { return this.http.delete<void>(this.base + '/reviews/' + id); }

  // customers (merchant CRM)
  customers(q: string, page = 0): Observable<Page<CustomerSummary>> {
    let params = new HttpParams().set('page', page).set('size', 20);
    if (q) params = params.set('q', q);
    return this.http.get<Page<CustomerSummary>>(this.base + '/customers', { params });
  }
  customer(id: string): Observable<CustomerDetail> { return this.http.get<CustomerDetail>(this.base + '/customers/' + id); }
  saveCustomerNotes(id: string, notes: string): Observable<CustomerDetail> { return this.http.put<CustomerDetail>(this.base + '/customers/' + id + '/notes', { notes }); }
  exportCustomers(): Observable<Blob> { return this.http.get(this.base + '/customers/export', { responseType: 'blob' }); }

  // new-booking alerts
  notifications(): Observable<NotificationFeed> { return this.http.get<NotificationFeed>(this.base + '/notifications'); }
  markNotificationRead(id: string): Observable<void> { return this.http.put<void>(this.base + '/notifications/' + id + '/read', {}); }
  markAllNotificationsRead(): Observable<void> { return this.http.put<void>(this.base + '/notifications/read-all', {}); }
  notifySettings(): Observable<AdminNotifySettings> { return this.http.get<AdminNotifySettings>(this.base + '/settings/notifications'); }
  saveNotifySettings(s: AdminNotifySettings): Observable<AdminNotifySettings> { return this.http.put<AdminNotifySettings>(this.base + '/settings/notifications', s); }

  // inbox
  messages(): Observable<ContactMessage[]> { return this.http.get<ContactMessage[]>(this.base + '/contact-messages'); }
  markHandled(id: string): Observable<void> { return this.http.put<void>(this.base + '/contact-messages/' + id + '/handled', {}); }
  smsLogs(page = 0): Observable<Page<SmsLog>> { return this.http.get<Page<SmsLog>>(this.base + '/sms-logs', { params: { page, size: 25 } }); }
}
