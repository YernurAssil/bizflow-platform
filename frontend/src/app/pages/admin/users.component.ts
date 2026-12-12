import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatTabsModule } from '@angular/material/tabs';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { Page, Role, User } from '../../core/models';
import { PERMISSION, ROLE } from '../../core/labels';
import { prompt } from '../../shared/dialogs';
import { TranslatePipe } from '../../core/preferences';

@Component({
    imports: [TranslatePipe, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatSlideToggleModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>{{ data.user ? data.user.fullName : 'Новый пользователь' }}</h2>
    <mat-dialog-content>
      <form [formGroup]="form" class="form-grid">
        <mat-form-field><mat-label>{{ 'Логин' | t }}</mat-label><input matInput formControlName="username" [readonly]="!!data.user" /></mat-form-field>
        @if (!data.user) {
          <mat-form-field><mat-label>{{ 'Пароль' | t }}</mat-label><input matInput type="password" formControlName="password" autocomplete="new-password" />
            <mat-hint>{{ '≥ 8 символов, заглавные и строчные буквы, цифры' | t }}</mat-hint></mat-form-field>
        }
        <mat-form-field><mat-label>{{ 'ФИО' | t }}</mat-label><input matInput formControlName="fullName" /></mat-form-field>
        <mat-form-field><mat-label>E-mail</mat-label><input matInput formControlName="email" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Должность' | t }}</mat-label><input matInput formControlName="position" /></mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Роли' | t }}</mat-label>
          <mat-select formControlName="roles" multiple>
            @for (r of data.roles; track r.code) { <mat-option [value]="r.code">{{ r.name }}</mat-option> }
          </mat-select>
        </mat-form-field>
        @if (data.user) { <mat-slide-toggle formControlName="active">{{ 'Учётная запись активна' | t }}</mat-slide-toggle> }
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid" (click)="save()">{{ 'Сохранить' | t }}</button>
    </mat-dialog-actions>`
})
export class UserDialogComponent {
  readonly data = inject<{ user: User | null; roles: Role[] }>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<UserDialogComponent>);
  private readonly api = inject(ApiService);
  readonly form = inject(FormBuilder).nonNullable.group({
    username: [this.data.user?.username ?? '', [Validators.required, Validators.pattern(/^[a-zA-Z0-9._-]{3,50}$/)]],
    password: ['', this.data.user ? [] : [Validators.required, Validators.minLength(8)]],
    fullName: [this.data.user?.fullName ?? '', Validators.required],
    email: [this.data.user?.email ?? '', Validators.email],
    position: [this.data.user?.position ?? ''],
    roles: [this.data.user?.roles ?? ['EMPLOYEE'], Validators.required],
    active: [this.data.user?.active ?? true]
  });

  save(): void {
    const v = this.form.getRawValue();
    const req = this.data.user
      ? this.api.put<User>(`/users/${this.data.user.id}`, { fullName: v.fullName, email: v.email || null, position: v.position, roles: v.roles, active: v.active })
      : this.api.post<User>('/users', { username: v.username, password: v.password, fullName: v.fullName, email: v.email || null, position: v.position, roles: v.roles });
    req.subscribe({ next: u => { this.api.ok('Пользователь сохранён'); this.ref.close(u); }, error: this.api.fail });
  }
}

/** Администрирование: пользователи, роли и матрица разрешений (RBAC), журнал входов. */
@Component({
    selector: 'app-users',
    imports: [TranslatePipe, FormsModule, DatePipe, MatTableModule, MatButtonModule, MatIconModule, MatCheckboxModule, MatTabsModule],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Пользователи и роли' | t }}</h1>
        <button mat-flat-button color="primary" (click)="edit(null)"><mat-icon>person_add</mat-icon> {{ 'Пользователь' | t }}</button>
      </div>
      <mat-tab-group>
        <mat-tab label="Пользователи">
          <div class="card tb">
            <table mat-table [dataSource]="users()" class="data">
              <ng-container matColumnDef="user"><th mat-header-cell *matHeaderCellDef>{{ 'Пользователь' | t }}</th>
                <td mat-cell *matCellDef="let u"><b>{{ u.fullName }}</b><div class="muted small">{{ u.username }} · {{ u.position }}</div></td></ng-container>
              <ng-container matColumnDef="roles"><th mat-header-cell *matHeaderCellDef>{{ 'Роли' | t }}</th>
                <td mat-cell *matCellDef="let u">@for (r of u.roles; track r) { <span class="chip info">{{ roleName(r) }}</span> }</td></ng-container>
              <ng-container matColumnDef="state"><th mat-header-cell *matHeaderCellDef>{{ 'Состояние' | t }}</th>
                <td mat-cell *matCellDef="let u">
                  @if (!u.active) { <span class="chip bad">{{ 'отключён' | t }}</span> } @else if (u.locked) { <span class="chip warn">{{ 'заблокирован' | t }}</span> } @else { <span class="chip good">{{ 'активен' | t }}</span> }
                  <div class="muted small">вход: {{ u.lastLoginAt ? (u.lastLoginAt | date: 'dd.MM.yyyy HH:mm') : 'не входил' }}</div></td></ng-container>
              <ng-container matColumnDef="actions"><th mat-header-cell *matHeaderCellDef></th>
                <td mat-cell *matCellDef="let u" class="right">
                  <button mat-icon-button (click)="edit(u)" aria-label="Изменить"><mat-icon>edit</mat-icon></button>
                  <button mat-icon-button (click)="resetPassword(u)" aria-label="Сбросить пароль"><mat-icon>lock_reset</mat-icon></button>
                  @if (u.locked) { <button mat-icon-button (click)="unlock(u)" aria-label="Разблокировать"><mat-icon>lock_open</mat-icon></button> }
                </td></ng-container>
              <tr mat-header-row *matHeaderRowDef="cols"></tr>
              <tr mat-row *matRowDef="let row; columns: cols"></tr>
            </table>
          </div>
        </mat-tab>
        <mat-tab label="Матрица разрешений">
          <div class="card tb matrix">
            <table>
              <thead><tr><th>{{ 'Разрешение' | t }}</th>@for (r of roles(); track r.id) { <th>{{ r.name }}</th> }</tr></thead>
              <tbody>
                @for (p of permissions(); track p) {
                  <tr><td>{{ permName(p) }} <span class="mono muted small">{{ p }}</span></td>
                    @for (r of roles(); track r.id) {
                      <td class="c"><mat-checkbox [checked]="r.permissions.includes(p)" (change)="togglePerm(r, p, $event.checked)" /></td>
                    }
                  </tr>
                }
              </tbody>
            </table>
            <div class="row"><span class="spacer"></span>
              @for (r of roles(); track r.id) { <button mat-stroked-button (click)="saveRole(r)">Сохранить «{{ r.name }}»</button> }
            </div>
          </div>
        </mat-tab>
        <mat-tab label="Журнал входов">
          <div class="card tb">
            @for (a of audit(); track a.id) {
              <div class="audit"><span class="muted small">{{ a.createdAt | date: 'dd.MM.yyyy HH:mm:ss' }}</span>
                <b>{{ a.username }}</b><span [class]="'chip ' + (a.event === 'LOGIN_SUCCESS' ? 'good' : a.event === 'LOCKED' || a.event === 'LOGIN_FAILED' ? 'bad' : '')">{{ a.event }}</span>
                <span class="muted small">{{ a.ipAddress }} {{ a.details }}</span></div>
            }
          </div>
        </mat-tab>
      </mat-tab-group>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .tb { margin-top: 16px; }
    .matrix table { width: 100%; border-collapse: collapse; margin-bottom: 12px; }
    .matrix th, .matrix td { padding: 4px 8px; border-bottom: 1px solid var(--bf-divider); text-align: left; }
    .matrix td.c { text-align: center; }
    .audit { display: flex; gap: 12px; align-items: center; padding: 6px 0; border-bottom: 1px solid var(--bf-divider); }
  `]
})
export class UsersComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly cols = ['user', 'roles', 'state', 'actions'];
  readonly users = signal<User[]>([]);
  readonly roles = signal<Role[]>([]);
  readonly permissions = signal<string[]>([]);
  readonly audit = signal<{ id: number; username: string; event: string; ipAddress?: string; details?: string; createdAt: string }[]>([]);

  ngOnInit(): void {
    this.load();
    this.api.get<Role[]>('/roles').subscribe(r => this.roles.set(r));
    this.api.get<string[]>('/roles/permissions').subscribe(p => this.permissions.set(p));
    this.api.get<Page<any>>('/users/audit', { size: 100 }).subscribe(p => this.audit.set(p.content));
  }

  load(): void {
    this.api.get<Page<User>>('/users', { size: 100 }).subscribe({ next: p => this.users.set(p.content), error: this.api.fail });
  }

  roleName(r: string): string { return ROLE[r] ?? r; }
  permName(p: string): string { return PERMISSION[p] ?? p; }

  edit(u: User | null): void {
    this.dialog.open(UserDialogComponent, { data: { user: u, roles: this.roles() } }).afterClosed().subscribe(r => r && this.load());
  }

  resetPassword(u: User): void {
    prompt(this.dialog, { title: 'Новый пароль для ' + u.username, label: 'Пароль', required: true }).subscribe(pw => {
      if (pw) {
        this.api.post(`/users/${u.id}/reset-password`, { newPassword: pw }).subscribe({ next: () => this.api.ok('Пароль изменён'), error: this.api.fail });
      }
    });
  }

  unlock(u: User): void {
    this.api.post(`/users/${u.id}/unlock`).subscribe({ next: () => this.load(), error: this.api.fail });
  }

  togglePerm(r: Role, p: string, on: boolean): void {
    r.permissions = on ? [...r.permissions, p] : r.permissions.filter(x => x !== p);
  }

  saveRole(r: Role): void {
    this.api.put<Role>(`/roles/${r.id}/permissions`, { permissions: r.permissions }).subscribe({
      next: () => this.api.ok(`Разрешения роли «${r.name}» сохранены. Применятся при следующем обновлении сессии.`), error: this.api.fail
    });
  }
}
