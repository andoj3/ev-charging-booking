import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-not-found',
  imports: [RouterLink],
  template: `
    <main class="not-found">
      <h1>Page not found</h1>
      <a routerLink="/">Go to home</a>
    </main>
  `,
  styles: `.not-found { max-width: 48rem; margin: 0 auto; padding: 1rem; }`,
})
export class NotFoundComponent {}
