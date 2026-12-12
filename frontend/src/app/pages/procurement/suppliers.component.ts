import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Supplier } from '../../core/models';
import { TranslatePipe } from '../../core/preferences';

@Component({
    imports: [TranslatePipe, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatSlideToggleModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>{{ data ? data.name : 'Новый поставщик' }}</h2>
    <mat-dialog-content>
      <form [formGroup]="form" class="form-grid">
        <mat-form-field style="grid-column: 1 / -1"><mat-label>{{ 'Наименование' | t }}</mat-label><input matInput formControlName="name" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'БИН' | t }}</mat-label><input matInput formControlName="bin" maxlength="12" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Контактное лицо' | t }}</mat-label><input matInput formControlName="contactPerson" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Телефон' | t }}</mat-label><input matInput formControlName="phone" /></mat-form-field>
        <mat-form-field><mat-label>E-mail</mat-label><input matInput formControlName="email" /></mat-form-field>
        <mat-form-field style="grid-column: 1 / -1"><mat-label>{{ 'Адрес' | t }}</mat-label><input matInput formControlName="address" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Отсрочка платежа, дней' | t }}</mat-label><input matInput type="number" formControlName="paymentTermsDays" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Срок поставки, дней' | t }}</mat-label><input matInput type="number" formControlName="leadTimeDays" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'Рейтинг (1–5)' | t }}</mat-label><input matInput type="number" min="1" max="5" formControlName="rating" /></mat-form-field>
        <mat-slide-toggle formControlName="active">{{ 'Активен' | t }}</mat-slide-toggle>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid" (click)="save()">{{ 'Сохранить' | t }}</button>
    </mat-dialog-actions>`
})
export class SupplierDialogComponent {
  readonly data = inject<Supplier | null>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<SupplierDialogComponent>);
  private readonly api = inject(ApiService);
  readonly form = inject(FormBuilder).nonNullable.group({
    name: [this.data?.name ?? '', Validators.required],
    bin: [this.data?.bin ?? '', Validators.pattern(/^(\d{12})?$/)],
    contactPerson: [this.data?.contactPerson ?? ''],
    phone: [this.data?.phone ?? ''],
    email: [this.data?.email ?? '', Validators.email],
    address: [this.data?.address ?? ''],
    paymentTermsDays: [this.data?.paymentTermsDays ?? 0, Validators.min(0)],
    leadTimeDays: [this.data?.leadTimeDays ?? 3, Validators.min(0)],
    rating: [this.data?.rating ?? 3, [Validators.min(1), Validators.max(5)]],
    active: [this.data?.active ?? true]
  });

  save(): void {
    const body = this.form.getRawValue();
    const req = this.data ? this.api.put<Supplier>(`/suppliers/${this.data.id}`, body) : this.api.post<Supplier>('/suppliers', body);
    req.subscribe({ next: s => { this.api.ok('Поставщик сохранён'); this.ref.close(s); }, error: this.api.fail });
  }
}

@Component({
    selector: 'app-suppliers',
    imports: [TranslatePipe, MatTableModule, MatButtonModule, MatIconModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Поставщики' | t }}</h1>
        @if (auth.has('PURCHASE_WRITE')) {
          <button mat-flat-button color="primary" (click)="edit(null)"><mat-icon>add</mat-icon> {{ 'Поставщик' | t }}</button>
        }
      </div>
      <div class="card">
        <table mat-table [dataSource]="rows()" class="data">
          <ng-container matColumnDef="name"><th mat-header-cell *matHeaderCellDef>{{ 'Поставщик' | t }}</th>
            <td mat-cell *matCellDef="let s"><b>{{ s.name }}</b> @if (!s.active) { <span class="chip">{{ 'неактивен' | t }}</span> }<div class="muted small mono">БИН {{ s.bin || '—' }}</div></td></ng-container>
          <ng-container matColumnDef="contact"><th mat-header-cell *matHeaderCellDef>{{ 'Контакт' | t }}</th>
            <td mat-cell *matCellDef="let s">{{ s.contactPerson }}<div class="muted small">{{ s.phone }} {{ s.email }}</div></td></ng-container>
          <ng-container matColumnDef="terms"><th mat-header-cell *matHeaderCellDef>{{ 'Условия' | t }}</th>
            <td mat-cell *matCellDef="let s">отсрочка {{ s.paymentTermsDays }} дн., поставка {{ s.leadTimeDays }} дн.</td></ng-container>
          <ng-container matColumnDef="rating"><th mat-header-cell *matHeaderCellDef>{{ 'Рейтинг' | t }}</th>
            <td mat-cell *matCellDef="let s">{{ stars(s.rating) }}</td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols" (click)="auth.has('PURCHASE_WRITE') && edit(row)"></tr>
        </table>
      </div>
    </div>`
})
export class SuppliersComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly cols = ['name', 'contact', 'terms', 'rating'];
  readonly rows = signal<Supplier[]>([]);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<Supplier[]>('/suppliers').subscribe({ next: r => this.rows.set(r), error: this.api.fail });
  }

  stars(n: number): string {
    return '★'.repeat(n) + '☆'.repeat(5 - n);
  }

  edit(s: Supplier | null): void {
    this.dialog.open(SupplierDialogComponent, { data: s }).afterClosed().subscribe(r => r && this.load());
  }
}
