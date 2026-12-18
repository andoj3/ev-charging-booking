import { Routes } from '@angular/router';
import { homeRedirect, roleGuard } from './auth/auth.guards';
import { NotFoundComponent } from './not-found/not-found.component';
import { RolePlaceholderComponent } from './shell/role-placeholder.component';
import { StatusPageComponent } from './status/status-page.component';

export const routes: Routes = [
  { path: '', pathMatch: 'full', canActivate: [homeRedirect], children: [] },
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
