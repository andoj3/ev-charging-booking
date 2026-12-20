import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

@Component({
  selector: 'app-role-placeholder',
  template: `
    <main class="placeholder">
      <h1>{{ title }}</h1>
      <p>This page is a placeholder. It is built in a later sprint.</p>
    </main>
  `,
  styles: `.placeholder { max-width: 48rem; margin: 0 auto; padding: 1rem; }`,
})
export class RolePlaceholderComponent {
  protected readonly title: string = inject(ActivatedRoute).snapshot.data['title'];
}
