import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-brand',
  imports: [RouterLink],
  template: `<a class="brand" routerLink="/" aria-label="ChargeAhead EV, home">ChargeAhead<span class="badge" aria-hidden="true">EV</span></a>`,
  styles: `
    .brand {
      display: inline-flex;
      flex: none;
      align-items: center;
      gap: 8px;
      font-family: var(--ev-font-heading);
      font-weight: 700;
      font-size: 20px;
      letter-spacing: -0.02em;
      color: var(--ev-ink);
      text-decoration: none;
    }
    .badge {
      padding: 1px 5px;
      border: 1px solid var(--ev-accent);
      border-radius: 4px;
      color: var(--ev-accent);
      font-family: var(--ev-font-ui);
      font-size: 11px;
      font-weight: 700;
      letter-spacing: 0.04em;
      line-height: 1.5;
    }
  `,
})
export class BrandComponent {}
