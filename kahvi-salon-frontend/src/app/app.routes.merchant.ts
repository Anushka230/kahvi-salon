import { Routes } from '@angular/router';

import { adminGuard, loginPageGuard, staffGuard } from './core/guards/auth.guard';

/**
 * MERCHANT portal routes (the salon owner's business dashboard). Built into its own site: the merchant build replaces
 * app.routes.ts with this file, so none of the customer pages are included. Same backend + database as the customer
 * portal, which is what keeps the two in sync.
 */
export const routes: Routes = [
  {
    path: 'admin/login',
    canActivate: [loginPageGuard],
    title: 'Sign in | Kahvi Merchant Portal',
    loadComponent: () => import('./features/admin/login/admin-login').then((m) => m.AdminLogin),
  },
  { path: 'sso', title: 'Signing in | Kahvi', loadComponent: () => import('./features/staff/sso').then((m) => m.Sso) },
  { path: 'staff', canActivate: [staffGuard], title: 'Staff | Kahvi', loadComponent: () => import('./features/staff/staff-dashboard').then((m) => m.StaffDashboard) },
  {
    path: 'admin',
    canActivate: [adminGuard],
    canActivateChild: [adminGuard],
    loadComponent: () => import('./features/admin/layout/admin-layout').then((m) => m.AdminLayout),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'dashboard', title: 'Dashboard | Merchant', loadComponent: () => import('./features/admin/dashboard/admin-dashboard').then((m) => m.AdminDashboard) },
      { path: 'appointments', title: 'Appointments | Merchant', loadComponent: () => import('./features/admin/appointments/admin-appointments').then((m) => m.AdminAppointments) },
      { path: 'customers', title: 'Customers | Merchant', loadComponent: () => import('./features/admin/customers/admin-customers').then((m) => m.AdminCustomers) },
      { path: 'services', title: 'Services | Merchant', loadComponent: () => import('./features/admin/services/admin-services').then((m) => m.AdminServices) },
      { path: 'staff', title: 'Staff | Merchant', loadComponent: () => import('./features/admin/staff/admin-staff').then((m) => m.AdminStaff) },
      { path: 'gallery', title: 'Gallery | Merchant', loadComponent: () => import('./features/admin/gallery/admin-gallery').then((m) => m.AdminGallery) },
      { path: 'reviews', title: 'Reviews | Merchant', loadComponent: () => import('./features/admin/reviews/admin-reviews').then((m) => m.AdminReviews) },
      { path: 'settings', title: 'Settings | Merchant', loadComponent: () => import('./features/admin/settings/admin-settings').then((m) => m.AdminSettings) },
      { path: 'import', title: 'Excel Data Import | Merchant', loadComponent: () => import('./features/admin/import/excel-import').then((m) => m.ExcelImport) },
      { path: 'activity', title: 'Activity & imports | Merchant', loadComponent: () => import('./features/admin/activity/admin-activity').then((m) => m.AdminActivity) },
      { path: 'inbox', title: 'Messages & SMS | Merchant', loadComponent: () => import('./features/admin/inbox/admin-inbox').then((m) => m.AdminInbox) },
    ],
  },
  { path: '', pathMatch: 'full', redirectTo: 'admin/dashboard' },
  { path: '**', redirectTo: 'admin/dashboard' },
];
