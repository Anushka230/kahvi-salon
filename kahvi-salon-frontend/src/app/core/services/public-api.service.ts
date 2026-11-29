import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import {
  Availability, AppointmentView, CustomerNotification, AuthUser, BookingRequest, BusinessHours, Category, ChatReply, CheckoutInfo, ContactRequest, GalleryCategory, GalleryPhoto,
  Holiday, PublicSettings, Review, ServiceItem, StaffMember,
} from '../models/api.models';

/** All public (unauthenticated) endpoints. Components never build URLs themselves. */
@Injectable({ providedIn: 'root' })
export class PublicApi {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl;

  services(): Observable<ServiceItem[]> { return this.http.get<ServiceItem[]>(this.base + '/services'); }
  categories(): Observable<Category[]> { return this.http.get<Category[]>(this.base + '/service-categories'); }
  staff(): Observable<StaffMember[]> { return this.http.get<StaffMember[]>(this.base + '/staff'); }

  gallery(category?: GalleryCategory): Observable<GalleryPhoto[]> {
    let params = new HttpParams();
    if (category) params = params.set('category', category);
    return this.http.get<GalleryPhoto[]>(this.base + '/gallery', { params });
  }

  reviews(): Observable<Review[]> { return this.http.get<Review[]>(this.base + '/reviews'); }

  settings(): Observable<PublicSettings> { return this.http.get<PublicSettings>(this.base + '/settings/public'); }
  businessHours(): Observable<BusinessHours> { return this.http.get<BusinessHours>(this.base + '/settings/business-hours'); }
  holidays(): Observable<Holiday[]> { return this.http.get<Holiday[]>(this.base + '/settings/holidays'); }

  availability(serviceId: string, staffId: string | null, date: string): Observable<Availability> {
    let params = new HttpParams().set('serviceId', serviceId).set('date', date);
    if (staffId) params = params.set('staffId', staffId);
    return this.http.get<Availability>(this.base + '/appointments/availability', { params });
  }

  book(req: BookingRequest): Observable<AppointmentView> {
    return this.http.post<AppointmentView>(this.base + '/appointments', req);
  }

  lookup(reference: string, phone: string): Observable<AppointmentView> {
    const params = new HttpParams().set('phone', phone);
    return this.http.get<AppointmentView>(this.base + '/appointments/' + encodeURIComponent(reference), { params });
  }

  cancel(reference: string, phone: string, reason: string | null): Observable<AppointmentView> {
    return this.http.post<AppointmentView>(this.base + '/appointments/' + encodeURIComponent(reference) + '/cancel', { phone, reason });
  }

  razorpayVerify(reference: string, orderId: string, paymentId: string, signature: string): Observable<AppointmentView> {
    return this.http.post<AppointmentView>(this.base + '/payments/razorpay/verify', { reference, orderId, paymentId, signature });
  }

  checkout(reference: string, phone: string): Observable<CheckoutInfo> {
    return this.http.post<CheckoutInfo>(this.base + '/appointments/' + encodeURIComponent(reference) + '/checkout', { phone });
  }

  mockComplete(reference: string, session: string): Observable<AppointmentView> {
    return this.http.post<AppointmentView>(this.base + '/payments/mock/complete', { reference, session });
  }

  sendContact(req: ContactRequest): Observable<void> { return this.http.post<void>(this.base + '/contact', req); }

  /** Needs a customer login (the auth interceptor attaches the token). */
  myNotifications(): Observable<CustomerNotification[]> { return this.http.get<CustomerNotification[]>(this.base + '/me/notifications'); }
  myAppointments(): Observable<AppointmentView[]> { return this.http.get<AppointmentView[]>(this.base + '/me/appointments'); }

  setMyPhone(phone: string): Observable<AuthUser> { return this.http.put<AuthUser>(this.base + '/me/phone', { phone }); }

  chat(message: string, history: { role: string; text: string }[]): Observable<ChatReply> {
    return this.http.post<ChatReply>(this.base + '/chat', { message, history });
  }
}
