import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Movement, Page, Product, Warehouse } from '../../core/models';
import { MOVEMENT_TYPE } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';
import { TranslatePipe } from '../../core/preferences';

@Component({
    imports: [TranslatePipe, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>{{ 'Складская операция' | t }}</h2>
    <mat-dialog-content>
      <form [formGroup]="form" class="form-grid">
        <mat-form-field>
          <mat-label>{{ 'Тип операции' | t }}</mat-label>
          <mat-select formControlName="type">
            <mat-option value="RECEIPT">{{ 'Приход' | t }}</mat-option>
            <mat-option value="RETURN">{{ 'Возврат от покупателя' | t }}</mat-option>
            <mat-option value="WRITE_OFF">{{ 'Списание (брак, порча)' | t }}</mat-option>
            <mat-option value="ISSUE">{{ 'Расход на собственные нужды' | t }}</mat-option>
            <mat-option value="TRANSFER">{{ 'Перемещение между складами' | t }}</mat-option>
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Товар' | t }}</mat-label>
          <mat-select formControlName="productId">
            @for (p of products(); track p.id) { <mat-option [value]="p.id">{{ p.sku }} · {{ p.name }}</mat-option> }
          </mat-select>
        </mat-form-field>
        @if (needsFrom()) {
          <mat-form-field>
            <mat-label>{{ 'Склад-отправитель' | t }}</mat-label>
            <mat-select formControlName="warehouseFromId">
              @for (w of warehouses(); track w.id) { <mat-option [value]="w.id">{{ w.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
        }
        @if (needsTo()) {
          <mat-form-field>
            <mat-label>{{ 'Склад-получатель' | t }}</mat-label>
            <mat-select formControlName="warehouseToId">
              @for (w of warehouses(); track w.id) { <mat-option [value]="w.id">{{ w.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
        }
        <mat-form-field><mat-label>{{ 'Количество' | t }}</mat-label><input matInput type="number" formControlName="quantity" /></mat-form-field>
        @if (form.value.type === 'RECEIPT') {
          <mat-form-field><mat-label>{{ 'Цена закупки за ед., ₸' | t }}</mat-label><input matInput type="number" formControlName="unitCost" /></mat-form-field>
        }
        <mat-form-field><mat-label>{{ 'Документ-основание' | t }}</mat-label><input matInput formControlName="documentRef" /></mat-form-field>
        <mat-form-field style="grid-column: 1 / -1"><mat-label>{{ 'Комментарий' | t }}</mat-label><input matInput formControlName="comment" /></mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid" (click)="save()">{{ 'Провести' | t }}</button>
    </mat-dialog-actions>`
})
export class MovementDialogComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly ref = inject(MatDialogRef<MovementDialogComponent>);
  readonly products = signal<Product[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly form = inject(FormBuilder).group({
    type: ['RECEIPT', Validators.required],
    productId: [null as number | null, Validators.required],
    warehouseFromId: [null as number | null],
    warehouseToId: [1 as number | null],
    quantity: [1, [Validators.required, Validators.min(0.001)]],
    unitCost: [null as number | null],
    documentRef: [''],
    comment: ['']
  });

  ngOnInit(): void {
    this.api.get<Page<Product>>('/products', { size: 200, active: true }).subscribe(p => this.products.set(p.content));
    this.api.get<Warehouse[]>('/warehouses').subscribe(w => this.warehouses.set(w));
  }

  needsFrom(): boolean { return ['WRITE_OFF', 'ISSUE', 'TRANSFER'].includes(this.form.value.type ?? ''); }
  needsTo(): boolean { return ['RECEIPT', 'RETURN', 'TRANSFER'].includes(this.form.value.type ?? ''); }

  save(): void {
    const v = this.form.getRawValue();
    const body = { ...v, warehouseFromId: this.needsFrom() ? v.warehouseFromId : null, warehouseToId: this.needsTo() ? v.warehouseToId : null };
    this.api.post<Movement>('/movements', body).subscribe({
      next: m => { this.api.ok('Операция проведена'); this.ref.close(m); }, error: this.api.fail
    });
  }
}

@Component({
    selector: 'app-movements',
    imports: [FormsModule, DatePipe, MatTableModule, MatPaginatorModule, MatFormFieldModule, MatSelectModule, MatButtonModule,
        MatIconModule, ...SHARED_PIPES],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Журнал движения товаров' | t }}</h1>
        @if (auth.has('INVENTORY_WRITE')) {
          <button mat-flat-button color="primary" (click)="create()"><mat-icon>add</mat-icon> {{ 'Операция' | t }}</button>
        }
      </div>
      <div class="card">
        <div class="filters">
          <mat-form-field>
            <mat-label>{{ 'Тип' | t }}</mat-label>
            <mat-select [(ngModel)]="type" (selectionChange)="page = 0; load()">
              <mat-option [value]="null">{{ 'Все' | t }}</mat-option>
              @for (t of types; track t[0]) { <mat-option [value]="t[0]">{{ t[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </div>
        <table mat-table [dataSource]="rows()" class="data">
          <ng-container matColumnDef="date"><th mat-header-cell *matHeaderCellDef>{{ 'Дата' | t }}</th>
            <td mat-cell *matCellDef="let m">{{ m.createdAt | date: 'dd.MM.yyyy HH:mm' }}<div class="muted small">{{ m.createdBy }}</div></td></ng-container>
          <ng-container matColumnDef="type"><th mat-header-cell *matHeaderCellDef>{{ 'Операция' | t }}</th>
            <td mat-cell *matCellDef="let m"><span class="chip" [class.good]="m.warehouseToId && !m.warehouseFromId" [class.bad]="m.warehouseFromId && !m.warehouseToId">{{ m.type | label: MOVEMENT_TYPE }}</span></td></ng-container>
          <ng-container matColumnDef="product"><th mat-header-cell *matHeaderCellDef>{{ 'Товар' | t }}</th>
            <td mat-cell *matCellDef="let m"><span class="mono small">{{ m.sku }}</span> {{ m.productName }}</td></ng-container>
          <ng-container matColumnDef="qty"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Количество' | t }}</th>
            <td mat-cell *matCellDef="let m" class="num">{{ m.warehouseFromId && !m.warehouseToId ? '−' : '+' }}{{ m.quantity | num }}</td></ng-container>
          <ng-container matColumnDef="cost"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Цена ед.' | t }}</th>
            <td mat-cell *matCellDef="let m" class="num">{{ m.unitCost | money }}</td></ng-container>
          <ng-container matColumnDef="doc"><th mat-header-cell *matHeaderCellDef>{{ 'Документ' | t }}</th>
            <td mat-cell *matCellDef="let m"><span class="mono small">{{ m.documentRef }}</span><div class="muted small">{{ m.comment }}</div></td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols"></tr>
        </table>
        <mat-paginator [length]="total()" [pageSize]="50" (page)="onPage($event)" />
      </div>
    </div>`
})
export class MovementsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly MOVEMENT_TYPE = MOVEMENT_TYPE;
  readonly types = Object.entries(MOVEMENT_TYPE);
  readonly cols = ['date', 'type', 'product', 'qty', 'cost', 'doc'];
  readonly rows = signal<Movement[]>([]);
  readonly total = signal(0);
  type: string | null = null;
  page = 0;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<Page<Movement>>('/movements', { type: this.type, page: this.page, size: 50 })
      .subscribe({ next: p => { this.rows.set(p.content); this.total.set(p.totalElements); }, error: this.api.fail });
  }

  onPage(e: PageEvent): void {
    this.page = e.pageIndex;
    this.load();
  }

  create(): void {
    this.dialog.open(MovementDialogComponent, { width: '640px' }).afterClosed().subscribe(r => r && this.load());
  }
}
