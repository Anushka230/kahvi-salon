export type AppointmentStatus = 'PENDING' | 'CONFIRMED' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW';
export type PaymentMethod = 'PAY_AT_SALON' | 'ONLINE_CARD';
export type PaymentStatus = 'UNPAID' | 'PAID' | 'REFUND_DUE' | 'REFUNDED';
export type PaymentsProvider = 'STRIPE' | 'RAZORPAY' | 'MOCK' | 'NONE';
/** Redirect providers send url; Razorpay sends keyId/orderId/amount/currency for its popup. */
export interface CheckoutInfo { url?: string | null; provider?: string; keyId?: string | null; orderId?: string | null; amount?: number; currency?: string | null; }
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
export interface Availability { date: string; open: boolean; message: string | null; slots: Slot[]; busy?: Slot[]; }
export interface CustomerNotification { type: string; message: string; referenceNumber: string; createdAt: string; }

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
  bookedToday: number;
  collectedToday: number;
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
export interface DemoAccount { role: 'ADMIN' | 'STAFF' | 'CUSTOMER'; label: string; email: string; password: string; }
export interface ChatSuggestion { label: string; link: string; }
export interface ChatReply { reply: string; suggestions: ChatSuggestion[]; ai: boolean; }
export interface PublicSettings { contact: ContactSettings; booking: BookingSettings; hoursVerified: boolean; timezone: string; paymentsProvider: PaymentsProvider; googleClientId?: string; demoAccounts?: DemoAccount[]; }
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
export interface AuthUser { id: string; email: string; fullName: string; role: 'ADMIN' | 'STAFF' | 'CUSTOMER'; phone?: string | null; }
export interface AuthResponse { token: string; expiresAt: string; user: AuthUser; }

export interface Review { id: string; authorName: string; rating: number; text: string; source: string | null; published: boolean; createdAt: string; }

export interface CustomerSummary { id: string; fullName: string; email: string; phone: string; smsConsent: boolean; appointmentCount: number; lastAppointmentAt: string | null; createdAt: string; totalSpent: number; }
export interface CustomerDetail { customer: CustomerSummary; notes: string | null; appointments: AdminAppointment[]; }
export interface AdminNotification { id: string; type: string; message: string; appointmentId: string | null; referenceNumber: string | null; read: boolean; createdAt: string; }
export interface NotificationFeed { unreadCount: number; items: AdminNotification[]; }
export interface AdminNotifySettings { enabled: boolean; phone: string; }

// ---- merchant dashboard analytics (all figures come from recorded payments and real bookings)
export interface AnKpis { bookings: number; completed: number; cancelled: number; noShow: number; revenue: number; averageSale: number; payments: number; uniqueCustomers: number; newCustomers: number; returningCustomers: number; }
export interface AnDay { date: string; bookings: number; revenue: number; }
export interface AnHour { hour: number; bookings: number; revenue: number; }
export interface AnWeekday { dayOfWeek: number; name: string; bookings: number; revenue: number; }
export interface AnService { name: string; category: string; bookings: number; revenue: number; }
export interface AnStaff { name: string; bookings: number; completed: number; cancelled: number; revenue: number; }
export interface AnMethod { method: string; payments: number; amount: number; }
export interface AnCustomer { name: string; phone: string; email: string; bookings: number; spent: number; }
export interface AnPayment { recordedAt: string; reference: string; customerName: string; phone: string; service: string; staff: string; method: string; amount: number; }
export interface AnOverview {
  from: string; to: string; kpis: AnKpis; byDay: AnDay[]; byHour: AnHour[]; byWeekday: AnWeekday[]; services: AnService[]; staff: AnStaff[];
  paymentMethods: AnMethod[]; topCustomers: AnCustomer[]; peakHour: number | null; peakWeekday: string | null; payments: AnPayment[];
}
export interface AnCalendarDay { date: string; total: number; pending: number; confirmed: number; completed: number; cancelled: number; noShow: number; }
export interface AnCalendarMonth { month: string; days: AnCalendarDay[]; }
export interface AnDailyRow { time: string; reference: string; customerName: string; phone: string; service: string; staff: string; status: string; price: number | null; paid: number; paymentMethod: string | null; paymentStatus: string; }
export interface AnDailyReport { date: string; total: number; completed: number; cancelled: number; noShow: number; revenue: number; paymentMethods: AnMethod[]; services: AnService[]; rows: AnDailyRow[]; payments: AnPayment[]; }

// ---- staff portal
export interface StaffMe { fullName: string; specialization: string | null; photoUrl: string | null; linked: boolean; }
export interface StaffSummary { todayBookings: number; upcomingBookings: number; monthBookings: number; monthCompleted: number; monthEarnings: number; todayEarnings: number; }
export interface StaffDay { date: string; total: number; completed: number; earnings: number; rows: AnDailyRow[]; }

// ---- Imported POS history (admin /api/admin/pos/*). Phones arrive masked except in the single-customer detail.
export interface PosImportBatch {
  id: string; source: string; fileName: string; rowsRead: number; rowsLoaded: number; rowsSkipped: number; rowsDuplicate: number; rowsFailed: number;
  status: string; via: string; importedBy: string | null; notes: string | null; importedAt: string;
}
export type PosImportStatus = 'READY' | 'ALREADY_IMPORTED' | 'NOTHING_NEW' | 'INVALID';
export interface PosImportPreview {
  jobId: string | null; fileName: string; sizeBytes: number; source: string | null; sourceLabel: string; status: PosImportStatus; message: string;
  rowsRead: number; records: number; newRecords: number; rowsToImport: number; duplicateRows: number; failedRows: number;
  dateFrom: string | null; dateTo: string | null; issues: { message: string; count: number }[]; sampleColumns: string[]; sampleRows: string[][];
}
export interface PosImportResult { batchId: number; source: string; fileName: string; rowsRead: number; rowsLoaded: number; rowsDuplicate: number; rowsFailed: number; status: string; }
export interface PosStylist { id: number; name: string; }
export interface PosMeta {
  firstAppointmentDate: string | null; lastAppointmentDate: string | null;
  firstCallDate: string | null; lastCallDate: string | null;
  appointments: number; customers: number; calls: number; serviceLines: number;
  stylists: PosStylist[];
}
export interface PosSummary {
  from: string | null; to: string | null;
  totalAppointments: number; totalCustomers: number; servicesPerformed: number;
  completed: number; cancelled: number; open: number; inProgress: number; totalCalls: number;
}
export interface PosStylistStat { stylistId: number; stylistName: string; appointments: number; completed: number; cancelled: number; servicesPerformed: number; customers: number; }
export interface PosHourStat { hour: number; appointments: number; completed: number; cancelled: number; servicesPerformed: number; }
export interface PosPeriodStat { period: string; appointments: number; completed: number; cancelled: number; customers: number; servicesPerformed: number; }
export interface PosCustomerRow { id: number; name: string; phone: string; visits: number; completedVisits: number; firstVisit: string | null; lastVisit: string | null; }
export interface PosAppointmentRow {
  id: number; date: string; startTime: string; slotCount: number; status: PosStatus;
  customerId: number; customerName: string; phone: string; stylists: string; services: string;
}
export type PosStatus = 'Close' | 'Open' | 'Progress' | 'Cancel';
export interface PosCustomerDetail { id: number; name: string; phone: string | null; totalCalls: number; appointments: PosAppointmentRow[]; }
export interface PosCallRow { calledAt: string; line: string; phone: string; callerName: string | null; knownCustomer: boolean; totalVisits: number | null; lastVisit: string | null; }
export interface PosCallSummary { totalCalls: number; distinctNumbers: number; withoutNumber: number; knownCallers: number; byHour: { hour: number; calls: number }[]; }
export interface PosServiceLineRow {
  id: number; source: string; startTime: string | null; endTime: string | null; serviceName: string; stylistName: string | null;
  customerName: string | null; phone: string | null; walkin: boolean; status: PosStatus; invoiceId: string | null; payType: string | null;
  payAmount: number | null; tipAmount: number | null; paidAt: string | null; createdAt: string | null;
}
/** Date scope + filters shared by every POS panel. Only one of date / month is ever set. */
export interface PosFilter { date?: string; month?: string; from?: string; to?: string; stylistId?: number; }
