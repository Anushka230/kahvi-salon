import { Component, ElementRef, effect, inject, output, viewChild } from '@angular/core';

import { SalonStore } from '../../core/services/salon-store.service';

interface GoogleId {
  initialize(cfg: { client_id: string; callback: (r: { credential: string }) => void }): void;
  renderButton(el: HTMLElement, opts: Record<string, unknown>): void;
}

let scriptPromise: Promise<void> | null = null;
function loadGsi(): Promise<void> {
  if ((window as unknown as { google?: unknown }).google) return Promise.resolve();
  scriptPromise ??= new Promise<void>((resolve, reject) => {
    const el = document.createElement('script');
    el.src = 'https://accounts.google.com/gsi/client';
    el.async = true;
    el.onload = () => resolve();
    el.onerror = () => { scriptPromise = null; reject(new Error('Could not load Google sign-in.')); };
    document.head.appendChild(el);
  });
  return scriptPromise;
}

/** "Continue with Google" (Google Identity Services). Hidden until the owner sets GOOGLE_CLIENT_ID on the backend. */
@Component({
  selector: 'app-google-button',
  template: `@if (store.settings()) {
    <div class="google-wrap">
      @if (clientId()) { <div #host></div> } @else {
        <button type="button" class="google-fallback" (click)="notice = true">
          <svg width="18" height="18" viewBox="0 0 48 48" aria-hidden="true"><path fill="#EA4335" d="M24 9.5c3.5 0 6.6 1.2 9.1 3.6l6.8-6.8C35.8 2.4 30.3 0 24 0 14.6 0 6.5 5.4 2.6 13.2l7.9 6.1C12.4 13.6 17.7 9.5 24 9.5z"/><path fill="#4285F4" d="M46.5 24.5c0-1.6-.1-3.1-.4-4.5H24v9h12.7c-.6 3-2.3 5.5-4.8 7.2l7.5 5.8c4.4-4.1 7.1-10.1 7.1-17.5z"/><path fill="#FBBC05" d="M10.5 28.7a14.5 14.5 0 0 1 0-9.4l-7.9-6.1a24 24 0 0 0 0 21.6l7.9-6.1z"/><path fill="#34A853" d="M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.5-5.8c-2.1 1.4-4.9 2.3-8.4 2.3-6.3 0-11.6-4.1-13.5-9.8l-7.9 6.1C6.5 42.6 14.6 48 24 48z"/></svg>
          Continue with Google
        </button>
        @if (notice) { <p class="muted" role="status" style="margin:.6rem 0 0;font-size:.85rem">Google sign-in isn't switched on yet. Please use your email below.</p> }
      }
      <p class="muted" style="margin:.8rem 0 0;font-size:.85rem">or use your email below</p>
    </div>
  }`,
  styles: [':host { display: block; } .google-wrap { margin-bottom: 1.2rem; text-align: center; } .google-wrap > div { display: flex; justify-content: center; } .google-fallback { display: inline-flex; align-items: center; gap: .6rem; padding: .6rem 1.4rem; border: 1px solid #dadce0; border-radius: 999px; background: #fff; font: inherit; font-weight: 500; cursor: pointer; } .google-fallback:hover { background: #f7f8f8; }'],
})
export class GoogleButton {
  protected readonly store = inject(SalonStore);
  protected notice = false;
  private readonly host = viewChild<ElementRef<HTMLElement>>('host');
  readonly credential = output<string>();

  protected readonly clientId = () => this.store.settings()?.googleClientId || '';

  constructor() {
    this.store.load();
    effect(() => {
      const id = this.clientId();
      const el = this.host()?.nativeElement;
      if (!id || !el) return;
      loadGsi().then(() => {
        const g = (window as unknown as { google: { accounts: { id: GoogleId } } }).google.accounts.id;
        g.initialize({ client_id: id, callback: (r) => this.credential.emit(r.credential) });
        g.renderButton(el, { theme: 'outline', size: 'large', text: 'continue_with', shape: 'pill', width: 320 });
      }).catch(() => { /* the email form still works */ });
    });
  }
}
