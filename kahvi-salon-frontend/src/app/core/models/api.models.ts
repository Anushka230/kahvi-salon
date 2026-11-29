export type AppointmentStatus = 'PENDING' | 'CONFIRMED' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW';
export type PaymentMethod = 'PAY_AT_SALON' | 'ONLINE_CARD';
export type PaymentStatus = 'UNPAID' | 'PAID' | 'REFUND_DUE' | 'REFUNDED';
export type PaymentsProvider = 'STRIPE' | 'MOCK' | 'NONE';
export type GalleryCategory = 'HAIRCUTS' | 'HAIR_COLORING' | 'HIGHLIGHTS' | 'BALAYAGE' | 'HAIR_TRANSFORMATIONS' | 'STYLING' | 'FACIALS' | 'NAILS' | 'MAKEUP' | 'MASSAGE' | 'THREADING_WAXING';

export interface ApiProblem {
  status: number;
  message: string;
  fieldErrors?: Record<string, string> | null;
}

export interface ServiceItem {
  id: string;
  categoryId: string;
  categoryName: string;
  name: string;
  description: string | null;
  /** null => "Contact salon for pricing" (never invented). */
  price: number | null;
  durationMinutes: number;
  imageUrl: string | null;
  active: boolean;
  sortOrder: number;
}

export interface Category { id: string; name: string; description: string | null; sortOrder: number; }
export interface TimeWindow { dayOfWeek: number; startTime: string; endTime: string; }
export interface BreakWindow extends TimeWindow { label: string | null; }

export interface StaffMember {
  id: string;
  fullName: string;
  specialization: string | null;
  photoUrl: string | null;
  active: boolean;
  availability: TimeWindow[];
  breaks: BreakWindow[];
}

export interface Slot { startsAt: string; label: string; }
export interface Availability { date: string; open: boolean; message: string | null; slots: Slot[]; }

export interface BookingRequest {
  serviceId: string;
  staffId: string | null;
  startsAt: string;
  fullName: string;
  email: string;
  phone: string;
  specialRequests: string | null;
  smsConsent: boolean;
  paymentMethod?: PaymentMethod;
}

export interface AppointmentView {
  referenceNumber: string;
  status: AppointmentStatus;
  serviceName: string;
  staffName: string;
  startsAt: string;
  endsAt: string;
  durationMinutes: number;
  estimatedPrice: number | null;
  customerName: string;
  smsConsent: boolean;
  specialRequests: string | null;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus;
  cancelledBy?: 'CUSTOMER' | 'ADMIN' | 'SYSTEM' | null;
  updatedAt?: string;
}

export interface AdminAppointment {
  id: string;
  referenceNumber: string;
  status: AppointmentStatus;
  serviceId: string;
  serviceName: string;
  staffId: string;
  staffName: string;
  startsAt: string;
  endsAt: string;
  durationMinutes: number;
  price: number | null;
  amountPaid: number | null;
  customerName: string;
  customerEmail: string;
  customerPhone: string;
  specialRequests: string | null;
  smsConsent: boolean;
  cancelReason: string | null;
  createdAt: string;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus;
  paidVia: string | null;
  cancelledBy: 'CUSTOMER' | 'ADMIN' | 'SYSTEM' | null;
}

export interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number; }

export interface DashboardSummary {
  totalAppointments: number;
  todaysAppointments: number;
  upcomingAppointments: number;
  pendingAppointments: number;
  cancelledAppointments: number;
  completedAppointments: number;
  noShowAppointments: number;
  revenue: number;
}

export interface BusinessHoursDay { dayOfWeek: number; openTime: string | null; closeTime: string | null; closed: boolean; }
export interface BusinessHours { verified: boolean; hours: BusinessHoursDay[]; }
export interface Holiday { id: string; date: string; name: string; }
export interface BookingSettings {
  maxAdvanceDays: number;
  minNoticeHours: number;
  bufferMinutes: number;
  slotIntervalMinutes: number;
  cancellationMinHoursBefore: number;
  cancellationPolicyText: string;
}
export interface ContactSettings { name: string; address: string; phone: string; email: string; }
export interface ChatSuggestion { label: string; link: string; }
export interface ChatReply { reply: string; suggestions: ChatSuggestion[]; ai: boolean; }
export interface PublicSettings { contact: ContactSettings; booking: BookingSettings; hoursVerified: boolean; timezone: string; paymentsProvider: PaymentsProvider; }
export interface SmsSettings { enabled: boolean; reminderHours: number; provider?: string; }
export interface GalleryPhoto { id: string; category: GalleryCategory; title: string | null; imageUrl: string; sortOrder: number; }
export interface ContactRequest { name: string; email: string; phone: string | null; message: string; }
export interface ContactMessage { id: string; name: string; email: string; phone: string | null; message: string; createdAt: string; handled: boolean; }
export interface SmsLog {
  id: string;
  appointmentReference: string | null;
  recipient: string;
  messageType: string;
  status: 'PENDING' | 'SENT' | 'FAILED' | 'SKIPPED';
  provider: string | null;
  providerReference: string | null;
  errorDetails: string | null;
  attempts: number;
  createdAt: string;
  sentAt: string | null;
}
export interface AuthUser { id: string; email: string; fullName: string; role: 'ADMIN' | 'STAFF'; }
export interface AuthResponse { token: string; expiresAt: string; user: AuthUser; }

export interface Review { id: string; authorName: string; rating: number; text: string; source: string | null; published: boolean; createdAt: string; }

export interface CustomerSummary { id: string; fullName: string; email: string; phone: string; smsConsent: boolean; appointmentCount: number; lastAppointmentAt: string | null; createdAt: string; }
export interface CustomerDetail { customer: CustomerSummary; notes: string | null; appointments: AdminAppointment[]; }
export interface AdminNotification { id: string; type: string; message: string; appointmentId: string | null; referenceNumber: string | null; read: boolean; createdAt: string; }
export interface NotificationFeed { unreadCount: number; items: AdminNotification[]; }
export interface AdminNotifySettings { enabled: boolean; phone: string; }
