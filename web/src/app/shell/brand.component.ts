import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-brand',
  imports: [RouterLink],
  template: `<a class="brand" routerLink="/" aria-label="ChargeAhead EV, home">ChargeAhead<span class="badge" aria-hidden="true">EV</span></a>`,
  styles: `
    .brand {
      display: inline-flex;
      align-items: center;
      gap: 0.5rem;
      font-family: var(--ev-font-heading);
      font-weight: 800;
      font-size: 1.25rem;
      letter-spacing: -0.02em;
      color: var(--ev-ink);
      text-decoration: none;
    }
    .badge {
      padding: 0 0.375rem;
      border: 1px solid var(--ev-accent);
      border-radius: var(--ev-radius);
      color: var(--ev-accent);
      font-size: 0.6875rem;
      font-weight: 700;
      letter-spacing: 0.04em;
      line-height: 1.25rem;
    }
  `,
})
export class BrandComponent {}
