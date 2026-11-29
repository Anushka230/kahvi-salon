import { Route } from '@angular/router';

import { routes as customerRoutes } from './app.routes';
import { routes as merchantRoutes } from './app.routes.merchant';

function allPaths(routes: Route[], prefix = ''): string[] {
  return routes.flatMap((r) => {
    const here = [prefix + (r.path ?? '')];
    return r.children ? [...here, ...allPaths(r.children, prefix + (r.path ? r.path + '/' : ''))] : here;
  });
}

describe('Two portals: customer and merchant route sets', () => {
  it('the customer portal exposes the public pages and booking', () => {
    const paths = allPaths(customerRoutes);
    for (const p of ['about', 'services', 'gallery', 'contact', 'book', 'booking/confirmation', 'appointment/lookup']) {
      expect(paths).toContain(p);
    }
  });

  it('the customer portal contains NO admin routes (admin code is not shipped to customers)', () => {
    expect(allPaths(customerRoutes).filter((p) => p.includes('admin'))).toEqual([]);
  });

  it('the merchant portal exposes the whole business dashboard behind the admin guard', () => {
    const paths = allPaths(merchantRoutes);
    for (const p of ['admin/login', 'admin/dashboard', 'admin/appointments', 'admin/customers', 'admin/services', 'admin/staff', 'admin/gallery', 'admin/reviews', 'admin/settings', 'admin/inbox']) {
      expect(paths).toContain(p);
    }
    const admin = merchantRoutes.find((r) => r.path === 'admin')!;
    expect(admin.canActivate?.length).toBeGreaterThan(0);
  });

  it('the merchant portal contains NO customer pages and sends the root to the dashboard', () => {
    const paths = allPaths(merchantRoutes);
    for (const p of ['book', 'services', 'gallery', 'contact', 'about', 'appointment/lookup', 'pay/mock']) expect(paths).not.toContain(p);
    expect(merchantRoutes.find((r) => r.path === '' )?.redirectTo).toBe('admin/dashboard');
  });
});
