import { Routes } from '@angular/router';

import { adminGuard, loginPageGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  {
    path: 'admin/login',
    canActivate: [loginPageGuard],
    title: 'Admin sign in | Kahvi Hair Salon',
    loadComponent: () => import('./features/admin/login/admin-login').then((m) => m.AdminLogin),
  },
  {
    path: 'admin',
    canActivate: [adminGuard],
    canActivateChild: [adminGuard],
    loadComponent: () => import('./features/admin/layout/admin-layout').then((m) => m.AdminLayout),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'dashboard', title: 'Dashboard | Admin', loadComponent: () => import('./features/admin/dashboard/admin-dashboard').then((m) => m.AdminDashboard) },
      { path: 'appointments', title: 'Appointments | Admin', loadComponent: () => import('./features/admin/appointments/admin-appointments').then((m) => m.AdminAppointments) },
      { path: 'customers', title: 'Customers | Admin', loadComponent: () => import('./features/admin/customers/admin-customers').then((m) => m.AdminCustomers) },
      { path: 'services', title: 'Services | Admin', loadComponent: () => import('./features/admin/services/admin-services').then((m) => m.AdminServices) },
      { path: 'staff', title: 'Staff | Admin', loadComponent: () => import('./features/admin/staff/admin-staff').then((m) => m.AdminStaff) },
      { path: 'gallery', title: 'Gallery | Admin', loadComponent: () => import('./features/admin/gallery/admin-gallery').then((m) => m.AdminGallery) },
      { path: 'reviews', title: 'Reviews | Admin', loadComponent: () => import('./features/admin/reviews/admin-reviews').then((m) => m.AdminReviews) },
      { path: 'settings', title: 'Settings | Admin', loadComponent: () => import('./features/admin/settings/admin-settings').then((m) => m.AdminSettings) },
      { path: 'inbox', title: 'Messages & SMS | Admin', loadComponent: () => import('./features/admin/inbox/admin-inbox').then((m) => m.AdminInbox) },
    ],
  },
  {
    path: '',
    loadComponent: () => import('./shared/layout/public-layout').then((m) => m.PublicLayout),
    children: [
      { path: '', pathMatch: 'full', title: 'Kahvi Hair Salon | Bolingbrook, IL', loadComponent: () => import('./features/home/home').then((m) => m.Home) },
      { path: 'about', title: 'About Us | Kahvi Hair Salon', loadComponent: () => import('./features/about/about').then((m) => m.About) },
      { path: 'services', title: 'Services | Kahvi Hair Salon', loadComponent: () => import('./features/services/services').then((m) => m.Services) },
      { path: 'gallery', title: 'Gallery | Kahvi Hair Salon', loadComponent: () => import('./features/gallery/gallery').then((m) => m.Gallery) },
      { path: 'contact', title: 'Contact Us | Kahvi Hair Salon', loadComponent: () => import('./features/contact/contact').then((m) => m.Contact) },
      { path: 'book', title: 'Book an Appointment | Kahvi Hair Salon', loadComponent: () => import('./features/booking/booking').then((m) => m.Booking) },
      { path: 'booking/confirmation', title: 'Booking received | Kahvi Hair Salon', loadComponent: () => import('./features/booking/confirmation').then((m) => m.Confirmation) },
      { path: 'pay/mock', title: 'Test payment | Kahvi Hair Salon', loadComponent: () => import('./features/booking/mock-pay').then((m) => m.MockPay) },
      { path: 'appointment/lookup', title: 'Find my appointment | Kahvi Hair Salon', loadComponent: () => import('./features/booking/lookup').then((m) => m.Lookup) },
      { path: '**', title: 'Page not found', loadComponent: () => import('./shared/layout/not-found').then((m) => m.NotFound) },
    ],
  },
];
