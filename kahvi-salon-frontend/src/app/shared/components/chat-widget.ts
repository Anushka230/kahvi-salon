import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';

import { ChatSuggestion } from '../../core/models/api.models';
import { PublicApi } from '../../core/services/public-api.service';

interface Msg { role: 'user' | 'assistant'; text: string; suggestions?: ChatSuggestion[] }

/** Floating salon assistant. Answers come from the backend, which only uses the salon's real data. */
@Component({
  selector: 'app-chat-widget',
  imports: [FormsModule],
  template: `
    @if (open()) {
      <section class="chat" role="dialog" aria-label="Salon assistant">
        <header class="chat__head">
          <div><strong>Kahvi Assistant</strong><span>Ask about services, booking or hours</span></div>
          <button type="button" class="chat__close" aria-label="Close chat" (click)="open.set(false)">&times;</button>
        </header>
        <div class="chat__body" #body aria-live="polite">
          @for (m of messages(); track $index) {
            <div class="chat__msg chat__msg--{{ m.role }}">{{ m.text }}</div>
            @if (m.suggestions?.length) {
              <div class="chat__chips">
                @for (s of m.suggestions; track s.link) { <button type="button" class="chat__chip" (click)="go(s.link)">{{ s.label }}</button> }
              </div>
            }
          }
          @if (busy()) { <div class="chat__msg chat__msg--assistant chat__typing" aria-label="Assistant is typing">&hellip;</div> }
          @if (messages().length === 1) {
            <div class="chat__chips">
              @for (q of quick; track q) { <button type="button" class="chat__chip" (click)="send(q)">{{ q }}</button> }
            </div>
          }
        </div>
        <form class="chat__form" (ngSubmit)="send(draft)">
          <input name="draft" [(ngModel)]="draft" maxlength="500" placeholder="Type your question…" aria-label="Your message" autocomplete="off" />
          <button type="submit" class="btn btn--primary" [disabled]="busy() || !draft.trim()">Send</button>
        </form>
      </section>
    }
    <button type="button" class="chat-fab" [attr.aria-expanded]="open()" aria-label="Open chat assistant" (click)="toggle()">
      @if (open()) { &times; } @else { <span aria-hidden="true">&#128172;</span> }
    </button>
  `,
})
export class ChatWidget {
  private readonly api = inject(PublicApi);
  private readonly router = inject(Router);
  private readonly body = viewChild<ElementRef<HTMLElement>>('body');

  protected readonly open = signal(false);
  protected readonly busy = signal(false);
  protected readonly messages = signal<Msg[]>([
    { role: 'assistant', text: 'Hello! I can answer questions about our services, booking and how to reach the salon. How can I help?' },
  ]);
  protected draft = '';
  protected readonly quick = ['What services do you offer?', 'How do I book?', 'Where are you located?', 'What are your opening hours?'];

  protected toggle(): void { this.open.update((v) => !v); this.scroll(); }

  protected go(link: string): void {
    this.open.set(false);
    void this.router.navigateByUrl(link);
  }

  protected send(text: string): void {
    const message = text.trim();
    if (!message || this.busy()) return;
    const history = this.messages().slice(1).slice(-8).map((m) => ({ role: m.role, text: m.text }));
    this.messages.update((m) => [...m, { role: 'user', text: message }]);
    this.draft = '';
    this.busy.set(true);
    this.scroll();
    this.api.chat(message, history).subscribe({
      next: (r) => { this.messages.update((m) => [...m, { role: 'assistant', text: r.reply, suggestions: r.suggestions }]); this.busy.set(false); this.scroll(); },
      error: (e) => {
        const text = e?.status === 429 ? 'You are sending messages quickly. Please wait a moment and try again.' : 'Sorry, I could not answer just now. Please call the salon or use the Contact page.';
        this.messages.update((m) => [...m, { role: 'assistant', text }]);
        this.busy.set(false);
        this.scroll();
      },
    });
  }

  private scroll(): void {
    setTimeout(() => { const el = this.body()?.nativeElement; if (el) el.scrollTop = el.scrollHeight; });
  }
}
