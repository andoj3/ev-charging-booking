import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatIconModule } from '@angular/material/icon';
import { MatTableModule } from '@angular/material/table';
import { AthensTimePipe } from '../athens-time.pipe';
import { AuthService } from '../auth/auth.service';
import { BrandComponent } from '../shell/brand.component';
import { SERVICES, ServiceStatusService } from './service-status.service';

@Component({
  selector: 'app-status-page',
  imports: [AthensTimePipe, MatTableModule, MatIconModule, BrandComponent],
  templateUrl: './status-page.component.html',
  styleUrl: './status-page.component.scss',
})
export class StatusPageComponent {
  private readonly statusService = inject(ServiceStatusService);
  protected readonly auth = inject(AuthService);

  protected readonly columns = ['name', 'state', 'response', 'updated'];
  protected readonly statuses = toSignal(this.statusService.statuses$, { initialValue: [] });
  protected readonly down = computed(() => this.statuses().filter((s) => s.state === 'down'));
  protected readonly allDown = computed(() => this.down().length === SERVICES.length);
}
