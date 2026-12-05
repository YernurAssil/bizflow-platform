import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [ReactiveFormsModule, MatCardModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule,
    MatProgressBarModule],
  template: `
    <div class="wrap">
      <div class="hero">
        <img src="favicon.svg" width="56" height="56" alt="" />
        <h1>BizFlow</h1>
        <p>Информационная система поддержки и оптимизации бизнес-процессов малых и средних предприятий</p>
        <ul>
          <li><mat-icon>groups</mat-icon> CRM и воронка продаж</li>
          <li><mat-icon>receipt_long</mat-icon> Заказы, счета, оплаты</li>
          <li><mat-icon>warehouse</mat-icon> Складской учёт и закупки</li>
          <li><mat-icon>account_tree</mat-icon> Конструктор бизнес-процессов</li>
          <li><mat-icon>insights</mat-icon> Отчётность и KPI</li>
        </ul>
      </div>
      <mat-card class="box">
        @if (loading()) { <mat-progress-bar mode="indeterminate" /> }
        <mat-card-content>
          <h2>Вход в систему</h2>
          <form [formGroup]="form" (ngSubmit)="submit()">
            <mat-form-field class="full">
              <mat-label>Логин</mat-label>
              <input matInput formControlName="username" autocomplete="username" autofocus />
            </mat-form-field>
            <mat-form-field class="full">
              <mat-label>Пароль</mat-label>
              <input matInput [type]="show() ? 'text' : 'password'" formControlName="password" autocomplete="current-password" />
              <button mat-icon-button matSuffix type="button" (click)="show.set(!show())" [attr.aria-label]="'Показать пароль'">
                <mat-icon>{{ show() ? 'visibility_off' : 'visibility' }}</mat-icon>
              </button>
            </mat-form-field>
            @if (error()) { <div class="error-box">{{ error() }}</div> }
            <button mat-flat-button color="primary" class="full" [disabled]="form.invalid || loading()">Войти</button>
          </form>
          <div class="demo small muted">
            Демо-учётные записи: <b>admin</b> / Admin123!, <b>manager</b> / Manager123!,
            <b>accountant</b> / Accountant123!, <b>employee</b> / Employee123!
          </div>
        </mat-card-content>
      </mat-card>
    </div>`,
  styles: [`
    .wrap { min-height: 100vh; display: grid; grid-template-columns: 1fr 420px; align-items: center; gap: 40px;
      padding: 40px; box-sizing: border-box; background: linear-gradient(135deg, #1f5fae 0%, #163f73 100%); }
    .hero { color: #fff; max-width: 520px; justify-self: end; }
    .hero h1 { font-size: 40px; margin: 12px 0 8px; }
    .hero p { font-size: 16px; opacity: .9; line-height: 1.5; }
    .hero ul { list-style: none; padding: 0; margin-top: 24px; }
    .hero li { display: flex; gap: 10px; align-items: center; margin: 10px 0; opacity: .95; }
    .box { padding: 8px 8px 16px; }
    h2 { margin: 8px 0 20px; font-weight: 500; }
    .demo { margin-top: 18px; line-height: 1.6; }
    @media (max-width: 900px) { .wrap { grid-template-columns: 1fr; } .hero { display: none; } }
  `]
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  readonly form = inject(FormBuilder).nonNullable.group({
    username: ['', [Validators.required, Validators.maxLength(50)]],
    password: ['', [Validators.required, Validators.maxLength(100)]]
  });
  readonly loading = signal(false);
  readonly error = signal('');
  readonly show = signal(false);

  submit(): void {
    if (this.form.invalid) {
      return;
    }
    this.loading.set(true);
    this.error.set('');
    const { username, password } = this.form.getRawValue();
    this.auth.login(username, password).subscribe({
      next: () => this.router.navigate(['/dashboard']),
      error: (e: HttpErrorResponse) => {
        this.loading.set(false);
        this.error.set(e.error?.message ?? (e.status === 0 ? 'Сервер недоступен' : 'Ошибка входа'));
      }
    });
  }
}
