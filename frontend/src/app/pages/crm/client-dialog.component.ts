import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { ApiService } from '../../core/api.service';
import { Client } from '../../core/models';
import { SEGMENT, SOURCE } from '../../core/labels';

/** Создание и редактирование клиента. ИИН/БИН и телефон хранятся на сервере в зашифрованном виде. */
@Component({
  standalone: true,
  imports: [ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>{{ data ? 'Клиент: ' + data.name : 'Новый клиент' }}</h2>
    <mat-dialog-content>
      <form [formGroup]="form" class="form-grid">
        <mat-form-field>
          <mat-label>Тип</mat-label>
          <mat-select formControlName="type">
            <mat-option value="COMPANY">Юридическое лицо / ИП</mat-option>
            <mat-option value="PERSON">Физическое лицо</mat-option>
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Наименование / ФИО</mat-label>
          <input matInput formControlName="name" required />
        </mat-form-field>
        <mat-form-field>
          <mat-label>{{ form.value.type === 'PERSON' ? 'ИИН' : 'БИН / ИИН' }}</mat-label>
          <input matInput formControlName="iinBin" maxlength="12" />
          @if (form.controls.iinBin.invalid) { <mat-error>12 цифр</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Телефон</mat-label>
          <input matInput formControlName="phone" placeholder="+7 7xx xxx xx xx" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>E-mail</mat-label>
          <input matInput formControlName="email" type="email" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>Адрес</mat-label>
          <input matInput formControlName="address" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>Сегмент</mat-label>
          <mat-select formControlName="segment">
            @for (s of segments; track s[0]) { <mat-option [value]="s[0]">{{ s[1] }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Источник</mat-label>
          <mat-select formControlName="source">
            @for (s of sources; track s[0]) { <mat-option [value]="s[0]">{{ s[1] }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Статус</mat-label>
          <mat-select formControlName="status">
            <mat-option value="ACTIVE">Активный</mat-option>
            <mat-option value="INACTIVE">Неактивный</mat-option>
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Ответственный менеджер (логин)</mat-label>
          <input matInput formControlName="managerUsername" />
        </mat-form-field>
        <mat-form-field style="grid-column: 1 / -1">
          <mat-label>Примечание</mat-label>
          <textarea matInput rows="2" formControlName="notes"></textarea>
        </mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Отмена</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid || saving" (click)="save()">Сохранить</button>
    </mat-dialog-actions>`
})
export class ClientDialogComponent {
  readonly data = inject<Client | null>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<ClientDialogComponent>);
  private readonly api = inject(ApiService);
  readonly segments = Object.entries(SEGMENT);
  readonly sources = Object.entries(SOURCE);
  saving = false;

  readonly form = inject(FormBuilder).nonNullable.group({
    type: [this.data?.type ?? 'COMPANY', Validators.required],
    name: [this.data?.name ?? '', [Validators.required, Validators.maxLength(200)]],
    iinBin: [this.data?.iinBin ?? '', Validators.pattern(/^(\d{12})?$/)],
    phone: [this.data?.phone ?? ''],
    email: [this.data?.email ?? '', Validators.email],
    address: [this.data?.address ?? ''],
    segment: [this.data?.segment ?? 'RETAIL'],
    source: [this.data?.source ?? 'OTHER'],
    status: [this.data?.status ?? 'ACTIVE'],
    managerUsername: [this.data?.managerUsername ?? ''],
    notes: [this.data?.notes ?? '']
  });

  save(): void {
    this.saving = true;
    const body = this.form.getRawValue();
    const req = this.data ? this.api.put<Client>(`/clients/${this.data.id}`, body) : this.api.post<Client>('/clients', body);
    req.subscribe({
      next: c => { this.api.ok('Клиент сохранён'); this.ref.close(c); },
      error: e => { this.saving = false; this.api.fail(e); }
    });
  }
}
