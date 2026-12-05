import { Routes } from '@angular/router';
import { NotFoundComponent } from './not-found/not-found.component';
import { StatusPageComponent } from './status/status-page.component';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'status' },
  { path: 'status', component: StatusPageComponent },
  { path: '**', component: NotFoundComponent },
];
