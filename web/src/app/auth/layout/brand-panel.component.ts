import { Component } from '@angular/core';

interface Slot {
  time: string;
  free: boolean;
}

@Component({
  selector: 'app-brand-panel',
  templateUrl: './brand-panel.component.html',
  styleUrl: './brand-panel.component.scss',
})
export class BrandPanelComponent {
  protected readonly slots: Slot[] = [
    { time: '17:00', free: false },
    { time: '17:30', free: false },
    { time: '18:00', free: true },
    { time: '18:30', free: true },
    { time: '19:00', free: true },
    { time: '19:30', free: false },
  ];
}
