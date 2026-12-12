import { Component, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { ApiService } from '../../core/api.service';
import { Invoice } from '../../core/models';
import { PAYMENT_METHOD } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';

/** Регистрация оплаты по счёту (частичная или полная). Оплата наличными/картой/Kaspi QR фискализируется онлайн-кассой. */
@Component({
    imports: [ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, ...SHARED_PIPES],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>Оплата по счёту {{ data.number }}</h2>
    <mat-dialog-content>
      <p>{{ 'К оплате:' | t }} <b>{{ data.outstanding | money }}</b> из {{ data.amount | money }}</p>
      <form [formGroup]="form" class="form-grid">
        <mat-form-field>
          <mat-label>{{ 'Сумма, ₸' | t }}</mat-label>
          <input matInput type="number" formControlName="amount" [max]="data.outstanding" />
          @if (form.controls.amount.invalid) { <mat-error>От 0,01 до {{ data.outstanding }}</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Способ оплаты' | t }}</mat-label>
          <mat-select formControlName="method">
            @for (m of methods; track m[0]) { <mat-option [value]="m[0]">{{ m[1] }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field style="grid-column: 1 / -1">
          <mat-label>{{ 'Номер платёжного документа / транзакции' | t }}</mat-label>
          <input matInput formControlName="reference" maxlength="100" />
        </mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid || saving" (click)="save()">{{ 'Провести оплату' | t }}</button>
    </mat-dialog-actions>`
})
export class PaymentDialogComponent {
  readonly data = inject<Invoice>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<PaymentDialogComponent>);
  private readonly api = inject(ApiService);
  readonly methods = Object.entries(PAYMENT_METHOD);
  saving = false;
  readonly form = inject(FormBuilder).nonNullable.group({
    amount: [Number(this.data.outstanding), [Validators.required, Validators.min(0.01), Validators.max(Number(this.data.outstanding))]],
    method: ['BANK_TRANSFER', Validators.required],
    reference: ['']
  });

  save(): void {
    this.saving = true;
    this.api.post<Invoice>(`/invoices/${this.data.id}/payments`, this.form.getRawValue()).subscribe({
      next: inv => { this.api.ok('Оплата зарегистрирована'); this.ref.close(inv); },
      error: e => { this.saving = false; this.api.fail(e); }
    });
  }
}
