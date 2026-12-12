import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { PERMISSION, ROLE } from '../../core/labels';
import { TranslatePipe } from '../../core/preferences';

@Component({
    selector: 'app-profile',
    imports: [TranslatePipe, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
    template: `
    <div class="page">
      <div class="page-header"><h1>{{ 'Профиль' | t }}</h1></div>
      <div class="grid grid-2">
        <div class="card">
          @if (auth.user(); as u) {
            <h2>{{ u.fullName }}</h2>
            <p class="muted">{{ u.username }} · {{ u.position }} · {{ u.email }}</p>
            <p>Роли: @for (r of u.roles; track r) { <span class="chip info">{{ role(r) }}</span> }</p>
            <p class="small muted">{{ 'Разрешения:' | t }}</p>
            <div class="perms">@for (p of u.permissions; track p) { <span class="chip">{{ perm(p) }}</span> }</div>
          }
        </div>
        <div class="card">
          <h2>{{ 'Смена пароля' | t }}</h2>
          <form [formGroup]="form" (ngSubmit)="change()">
            <mat-form-field class="full"><mat-label>{{ 'Текущий пароль' | t }}</mat-label><input matInput type="password" formControlName="currentPassword" autocomplete="current-password" /></mat-form-field>
            <mat-form-field class="full"><mat-label>{{ 'Новый пароль' | t }}</mat-label><input matInput type="password" formControlName="newPassword" autocomplete="new-password" />
              <mat-hint>{{ 'Не менее 8 символов: заглавные и строчные буквы, цифры' | t }}</mat-hint></mat-form-field>
            <button mat-flat-button color="primary" [disabled]="form.invalid">{{ 'Изменить пароль' | t }}</button>
          </form>
        </div>
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`.perms { display: flex; flex-wrap: wrap; gap: 4px; } form button { margin-top: 12px; }`]
})
export class ProfileComponent {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  readonly form = inject(FormBuilder).nonNullable.group({
    currentPassword: ['', Validators.required],
    newPassword: ['', [Validators.required, Validators.minLength(8)]]
  });

  role(r: string): string { return ROLE[r] ?? r; }
  perm(p: string): string { return PERMISSION[p] ?? p; }

  change(): void {
    this.api.post('/auth/change-password', this.form.getRawValue()).subscribe({
      next: () => { this.api.ok('Пароль изменён'); this.form.reset(); }, error: this.api.fail
    });
  }
}
