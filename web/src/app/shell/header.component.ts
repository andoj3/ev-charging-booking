import { Component, computed, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { Role } from '../auth/roles';
import { BrandComponent } from './brand.component';

interface MenuItem {
  label: string;
  path: string;
}

const MENU: Record<Role, MenuItem[]> = {
  DRIVER: [
    { label: 'Map', path: '/map' },
    { label: 'My bookings', path: '/bookings' },
  ],
  STATION_ADMIN: [{ label: 'My stations', path: '/my-stations' }],
  SUPER_ADMIN: [{ label: 'Admin accounts', path: '/admin/accounts' }],
};

@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive, BrandComponent],
  templateUrl: './header.component.html',
  styleUrl: './header.component.scss',
})
export class HeaderComponent {
  protected readonly auth = inject(AuthService);
  protected readonly menu = computed(() => {
    const role = this.auth.role();
    return role ? MENU[role] : [];
  });

  protected logout(): void {
    this.auth.logout();
  }
}
