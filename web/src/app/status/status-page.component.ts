import { DatePipe } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { MatTableModule } from '@angular/material/table';
import { APP_TIME_ZONE } from '../app-time-zone';
import { SERVICES, ServiceStatusService } from './service-status.service';

@Component({
  selector: 'app-status-page',
  imports: [DatePipe, MatTableModule, MatIconModule],
  templateUrl: './status-page.component.html',
  styleUrl: './status-page.component.scss',
})
export class StatusPageComponent {
  private readonly statusService = inject(ServiceStatusService);

  protected readonly timeZone = APP_TIME_ZONE;
  protected readonly columns = ['name', 'state', 'response', 'updated'];
  protected readonly statuses = toSignal(this.statusService.statuses$, { initialValue: [] });
  protected readonly down = computed(() => this.statuses().filter((s) => s.state === 'down'));
  protected readonly allDown = computed(() => this.down().length === SERVICES.length);
}
