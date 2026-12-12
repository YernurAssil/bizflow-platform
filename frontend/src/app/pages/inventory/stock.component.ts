import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatTableModule } from '@angular/material/table';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { Subject, debounceTime } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { StockRow, Warehouse } from '../../core/models';
import { SHARED_PIPES } from '../../shared/pipes';

@Component({
    selector: 'app-stock',
    imports: [FormsModule, MatTableModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule,
        MatIconModule, MatSlideToggleModule, ...SHARED_PIPES],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Остатки на складах' | t }}</h1>
        <span class="muted">{{ 'Стоимость запасов:' | t }} <b>{{ value() | money }}</b></span>
        @if (auth.has('REPORT_READ') || auth.has('INVENTORY_READ')) {
          <button mat-stroked-button (click)="api.download('/reports/stock-balance', { warehouseId: warehouseId, format: 'xlsx' })"><mat-icon>table_view</mat-icon> Excel</button>
          <button mat-stroked-button (click)="api.download('/reports/stock-balance', { warehouseId: warehouseId, format: 'pdf' })"><mat-icon>picture_as_pdf</mat-icon> PDF</button>
        }
      </div>
      <div class="card">
        <div class="filters">
          <mat-form-field>
            <mat-label>{{ 'Склад' | t }}</mat-label>
            <mat-select [(ngModel)]="warehouseId" (selectionChange)="load()">
              <mat-option [value]="null">{{ 'Все склады' | t }}</mat-option>
              @for (w of warehouses(); track w.id) { <mat-option [value]="w.id">{{ w.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Товар' | t }}</mat-label>
            <input matInput [(ngModel)]="q" (ngModelChange)="search$.next()" />
          </mat-form-field>
          <mat-slide-toggle [(ngModel)]="onlyLow" (change)="load()">{{ 'Только ниже минимума' | t }}</mat-slide-toggle>
        </div>
        <table mat-table [dataSource]="rows()" class="data">
          <ng-container matColumnDef="product"><th mat-header-cell *matHeaderCellDef>{{ 'Товар' | t }}</th>
            <td mat-cell *matCellDef="let s"><span class="mono small">{{ s.sku }}</span><div>{{ s.productName }}</div></td></ng-container>
          <ng-container matColumnDef="warehouse"><th mat-header-cell *matHeaderCellDef>{{ 'Склад' | t }}</th>
            <td mat-cell *matCellDef="let s">{{ s.warehouseName }}</td></ng-container>
          <ng-container matColumnDef="quantity"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Остаток' | t }}</th>
            <td mat-cell *matCellDef="let s" class="num">{{ s.quantity | num }} {{ s.unit }}</td></ng-container>
          <ng-container matColumnDef="reserved"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Резерв' | t }}</th>
            <td mat-cell *matCellDef="let s" class="num">{{ s.reserved | num }}</td></ng-container>
          <ng-container matColumnDef="available"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Доступно' | t }}</th>
            <td mat-cell *matCellDef="let s" class="num"><span [class]="s.available <= s.minStock && s.minStock > 0 ? 'chip bad' : 'chip good'">{{ s.available | num }}</span></td></ng-container>
          <ng-container matColumnDef="value"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Стоимость' | t }}</th>
            <td mat-cell *matCellDef="let s" class="num">{{ s.stockValue | money }}</td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols"></tr>
        </table>
        @if (!rows().length) { <div class="empty">{{ 'Нет данных' | t }}</div> }
      </div>
    </div>`
})
export class StockComponent implements OnInit {
  readonly auth = inject(AuthService);
  readonly api = inject(ApiService);
  readonly cols = ['product', 'warehouse', 'quantity', 'reserved', 'available', 'value'];
  readonly rows = signal<StockRow[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly value = computed(() => this.rows().reduce((a, r) => a + Number(r.stockValue), 0));
  readonly search$ = new Subject<void>();
  warehouseId: number | null = null;
  q = '';
  onlyLow = false;

  ngOnInit(): void {
    this.api.get<Warehouse[]>('/warehouses').subscribe(w => this.warehouses.set(w));
    this.search$.pipe(debounceTime(300)).subscribe(() => this.load());
    this.load();
  }

  load(): void {
    this.api.get<StockRow[]>('/stock', { warehouseId: this.warehouseId, q: this.q, onlyLow: this.onlyLow })
      .subscribe({ next: r => this.rows.set(r), error: this.api.fail });
  }
}
