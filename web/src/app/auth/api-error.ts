import { HttpErrorResponse } from '@angular/common/http';

// 0 means the server did not answer; -1 means the error did not come from HTTP.
export function statusOf(error: unknown): number {
  return error instanceof HttpErrorResponse ? error.status : -1;
}

export function fieldMessages(error: unknown): Record<string, string> {
  const messages: Record<string, string> = {};
  if (!(error instanceof HttpErrorResponse)) {
    return messages;
  }
  const errors: unknown = (error.error as { errors?: unknown } | null)?.errors;
  if (!Array.isArray(errors)) {
    return messages;
  }
  for (const entry of errors) {
    const { field, message } = (entry ?? {}) as Record<string, unknown>;
    if (typeof field === 'string' && typeof message === 'string' && !(field in messages)) {
      messages[field] = message;
    }
  }
  return messages;
}
