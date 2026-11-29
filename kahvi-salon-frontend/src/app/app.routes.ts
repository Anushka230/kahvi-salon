import { Routes } from '@angular/router';

/**
 * CUSTOMER portal routes. The merchant/admin dashboard is a separate site built from app.routes.merchant.ts
 * (the merchant build swaps this file out), so no admin code ships to customers.
 */
export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./shared/layout/public-layout').then((m) => m.PublicLayout),
    children: [
      { path: '', pathMatch: 'full', title: 'Kahvi Beauty Salon | Bolingbrook, IL', loadComponent: () => import('./features/home/home').then((m) => m.Home) },
      { path: 'about', title: 'About Us | Kahvi Beauty Salon', loadComponent: () => import('./features/about/about').then((m) => m.About) },
      { path: 'services', title: 'Services | Kahvi Beauty Salon', loadComponent: () => import('./features/services/services').then((m) => m.Services) },
      { path: 'gallery', title: 'Gallery | Kahvi Beauty Salon', loadComponent: () => import('./features/gallery/gallery').then((m) => m.Gallery) },
      { path: 'contact', title: 'Contact Us | Kahvi Beauty Salon', loadComponent: () => import('./features/contact/contact').then((m) => m.Contact) },
      { path: 'book', title: 'Book an Appointment | Kahvi Beauty Salon', loadComponent: () => import('./features/booking/booking').then((m) => m.Booking) },
      { path: 'booking/confirmation', title: 'Booking received | Kahvi Beauty Salon', loadComponent: () => import('./features/booking/confirmation').then((m) => m.Confirmation) },
      { path: 'pay/mock', title: 'Test payment | Kahvi Beauty Salon', loadComponent: () => import('./features/booking/mock-pay').then((m) => m.MockPay) },
      { path: 'appointment/lookup', title: 'Find my appointment | Kahvi Beauty Salon', loadComponent: () => import('./features/booking/lookup').then((m) => m.Lookup) },
      { path: '**', title: 'Page not found', loadComponent: () => import('./shared/layout/not-found').then((m) => m.NotFound) },
    ],
  },
];
