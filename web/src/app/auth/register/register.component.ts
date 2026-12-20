import { Component, ElementRef, Injector, afterNextRender, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { fieldMessages, statusOf } from '../api-error';
import { AuthService } from '../auth.service';
import { AuthLayoutComponent } from '../layout/auth-layout.component';
import { ROLE_HOME } from '../roles';

type Field = 'email' | 'displayName' | 'password';

const FIELDS: Field[] = ['email', 'displayName', 'password'];

const REQUIRED: Record<Field, string> = {
  email: 'Enter your email.',
  displayName: 'Enter your display name.',
  password: 'Enter a password.',
};

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink, AuthLayoutComponent],
  templateUrl: './register.component.html',
  styleUrl: './register.component.scss',
})
export class RegisterComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', Validators.required],
    displayName: ['', Validators.required],
    password: ['', Validators.required],
  });
  protected readonly pending = signal(false);
  protected readonly errors = signal<Partial<Record<Field, string>>>({});
  protected readonly formError = signal<string | null>(null);
  protected readonly emailTaken = signal(false);
  protected readonly showPassword = signal(false);

  protected submit(): void {
    if (this.pending()) {
      return;
    }
    this.formError.set(null);
    this.emailTaken.set(false);
    const missing = FIELDS.filter((field) => this.form.controls[field].invalid);
    if (missing.length > 0) {
      this.errors.set(Object.fromEntries(missing.map((field) => [field, REQUIRED[field]])));
      this.focus(`#${missing[0]}`);
      return;
    }
    this.errors.set({});
    const { email, displayName, password } = this.form.getRawValue();
    this.pending.set(true);
    this.auth.register(email, displayName, password).subscribe({
      next: (role) => {
        this.pending.set(false);
        if (role !== null) {
          void this.router.navigateByUrl(ROLE_HOME[role]);
        }
      },
      error: (error: unknown) => {
        this.pending.set(false);
        this.fail(error);
      },
    });
  }

  private fail(error: unknown): void {
    const status = statusOf(error);
    if (status === 409) {
      this.emailTaken.set(true);
      this.errors.set({ email: 'An account with this email already exists' });
      this.focus('#email');
    } else if (status === 400) {
      const messages = fieldMessages(error);
      const known = FIELDS.filter((field) => messages[field] !== undefined);
      if (known.length > 0) {
        this.errors.set(Object.fromEntries(known.map((field) => [field, messages[field]])));
        this.focus(`#${known[0]}`);
      } else {
        this.showFormError('Please check the details and try again.');
      }
    } else if (status === 503 || status === 0) {
      this.showFormError('Sign-up is unavailable right now. Please try again later.');
    } else {
      this.showFormError('Something went wrong. Please try again.');
    }
  }

  private showFormError(text: string): void {
    this.formError.set(text);
    this.focus('#form-error');
  }

  private focus(selector: string): void {
    afterNextRender(() => this.host.nativeElement.querySelector<HTMLElement>(selector)?.focus(), {
      injector: this.injector,
    });
  }
}
