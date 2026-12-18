import { Routes } from '@angular/router';
import { guestOnly, homeRedirect, roleGuard } from './auth/auth.guards';
import { LoginComponent } from './auth/login/login.component';
import { RegisterComponent } from './auth/register/register.component';
import { NotFoundComponent } from './not-found/not-found.component';
import { RolePlaceholderComponent } from './shell/role-placeholder.component';
import { StatusPageComponent } from './status/status-page.component';

export const routes: Routes = [
  { path: '', pathMatch: 'full', canActivate: [homeRedirect], children: [] },
  { path: 'login', canActivate: [guestOnly], component: LoginComponent },
  { path: 'register', canActivate: [guestOnly], component: RegisterComponent },
  { path: 'status', component: StatusPageComponent },
  {
    path: 'map',
    canActivate: [roleGuard('DRIVER')],
    component: RolePlaceholderComponent,
    data: { title: 'Station map' },
  },
  {
    path: 'bookings',
    canActivate: [roleGuard('DRIVER')],
    component: RolePlaceholderComponent,
    data: { title: 'My bookings' },
  },
  {
    path: 'my-stations',
    canActivate: [roleGuard('STATION_ADMIN')],
    component: RolePlaceholderComponent,
    data: { title: 'My stations' },
  },
  {
    path: 'admin/accounts',
    canActivate: [roleGuard('SUPER_ADMIN')],
    component: RolePlaceholderComponent,
    data: { title: 'Admin accounts' },
  },
  { path: '**', component: NotFoundComponent },
];
