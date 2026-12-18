import { Component, ElementRef, Injector, afterNextRender, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { statusOf } from '../api-error';
import { AuthService } from '../auth.service';
import { AuthLayoutComponent } from '../layout/auth-layout.component';
import { ROLE_HOME } from '../roles';

const NOTICES: Record<string, string> = {
  expired: 'Your session has expired. Please log in again.',
  registered: 'Account created. Please log in.',
};

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink, AuthLayoutComponent],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly injector = inject(Injector);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', Validators.required],
    password: ['', Validators.required],
  });
  protected readonly pending = signal(false);
  protected readonly formError = signal<string | null>(null);
  protected readonly showPassword = signal(false);
  protected readonly showResetNote = signal(false);
  protected readonly submitted = signal(false);
  protected readonly notice = computed(() => NOTICES[this.reason] ?? null);

  private readonly reason: string;

  constructor() {
    this.reason = inject(ActivatedRoute).snapshot.queryParamMap.get('reason') ?? '';
    const state = (this.router.getCurrentNavigation()?.extras.state ?? history.state) as { email?: unknown } | null;
    if (typeof state?.email === 'string') {
      this.form.controls.email.setValue(state.email);
    }
  }

  protected showEmailError(): boolean {
    return this.submitted() && this.form.controls.email.invalid;
  }

  protected showPasswordError(): boolean {
    return this.submitted() && this.form.controls.password.invalid;
  }

  protected submit(): void {
    if (this.pending()) {
      return;
    }
    this.submitted.set(true);
    this.formError.set(null);
    if (this.form.invalid) {
      this.focus(this.form.controls.email.invalid ? '#email' : '#password');
      return;
    }
    const { email, password } = this.form.getRawValue();
    this.submitted.set(false);
    this.pending.set(true);
    this.auth.login(email, password).subscribe({
      next: (role) => {
        this.pending.set(false);
        void this.router.navigateByUrl(ROLE_HOME[role]);
      },
      error: (error: unknown) => {
        this.pending.set(false);
        this.fail(statusOf(error));
      },
    });
  }

  private fail(status: number): void {
    if (status === 401 || status === 403) {
      this.form.controls.password.reset('');
    }
    this.formError.set(messageFor(status));
    this.focus('#form-error');
  }

  private focus(selector: string): void {
    afterNextRender(() => this.host.nativeElement.querySelector<HTMLElement>(selector)?.focus(), {
      injector: this.injector,
    });
  }
}

function messageFor(status: number): string {
  switch (status) {
    case 401:
      return 'Email or password is incorrect';
    case 403:
      return 'This account is disabled. Contact the platform operator.';
    case 503:
    case 0:
      return 'Login is unavailable right now. Please try again later.';
    case 400:
      return 'Please enter your email and password.';
    default:
      return 'Something went wrong. Please try again.';
  }
}
