import { MatSnackBar } from '@angular/material/snack-bar';

export const NO_ACCESS_MESSAGE = "You don't have access to this page.";

export function showNoAccess(snackBar: MatSnackBar): void {
  snackBar.open(NO_ACCESS_MESSAGE, 'Dismiss', { duration: 6000 });
}
