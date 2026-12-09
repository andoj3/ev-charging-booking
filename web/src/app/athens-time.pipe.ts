import { Pipe, PipeTransform } from '@angular/core';
import { APP_TIME_ZONE } from './app-time-zone';

// DatePipe ignores IANA zone names, so format with Intl.
const formatter = new Intl.DateTimeFormat('en-GB', {
  timeZone: APP_TIME_ZONE,
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hourCycle: 'h23',
});

@Pipe({ name: 'athensTime' })
export class AthensTimePipe implements PipeTransform {
  transform(value: Date | number | string | null | undefined): string {
    if (value === null || value === undefined) {
      return '';
    }
    return formatter.format(new Date(value));
  }
}
