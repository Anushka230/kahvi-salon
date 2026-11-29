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
  template: '@if (clientId()) { <div class="google-wrap"><div #host></div><p class="muted center" style="margin:.8rem 0 0;font-size:.85rem">or use your email below</p></div> }',
  styles: [':host { display: block; } .google-wrap { margin-bottom: 1.2rem; text-align: center; } .google-wrap > div { display: flex; justify-content: center; }'],
})
export class GoogleButton {
  private readonly store = inject(SalonStore);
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
