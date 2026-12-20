import { Component } from '@angular/core';

interface Slot {
  label: string;
  taken: boolean;
}

@Component({
  selector: 'app-brand-panel',
  templateUrl: './brand-panel.component.html',
  styleUrl: './brand-panel.component.scss',
})
export class BrandPanelComponent {
  protected readonly hours = ['14:00', '', '15:00', '', '16:00', '', '17:00', ''];
  protected readonly slots: Slot[] = [false, false, true, true, false, true, false, false].map((taken) => ({
    taken,
    label: taken ? 'Taken' : 'Free',
  }));
}
