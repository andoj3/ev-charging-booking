import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { BrandComponent } from '../../shell/brand.component';
import { BrandPanelComponent } from './brand-panel.component';

@Component({
  selector: 'app-auth-layout',
  imports: [BrandComponent, BrandPanelComponent, RouterLink],
  template: `
    <div class="split">
      <div class="form-column">
        <app-brand />
        <main class="form-area">
          <ng-content />
        </main>
        <a class="status-link" routerLink="/status">Service status</a>
      </div>
      <app-brand-panel class="panel" />
    </div>
  `,
  styleUrl: './auth-layout.component.scss',
})
export class AuthLayoutComponent {}
