import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Subject, debounceTime } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { OrderListItem, Page } from '../../core/models';
import { CHANNEL, ORDER_STATUS, PAYMENT_STATUS } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';

@Component({
    selector: 'app-orders',
    imports: [FormsModule, DatePipe, RouterLink, MatTableModule, MatPaginatorModule, MatFormFieldModule, MatInputModule,
        MatSelectModule, MatButtonModule, MatIconModule, MatTooltipModule, ...SHARED_PIPES],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Заказы' | t }}</h1>
        @if (auth.has('INTEGRATION_ADMIN') || auth.has('ORDER_WRITE')) {
          <button mat-stroked-button (click)="importMarketplace()" [matTooltip]="'Загрузить демонстрационный заказ с маркетплейса' | t">
            <mat-icon>storefront</mat-icon> {{ 'Заказ с маркетплейса' | t }}
          </button>
        }
        @if (auth.has('ORDER_WRITE')) {
          <button mat-flat-button color="primary" routerLink="/orders/new"><mat-icon>add</mat-icon> {{ 'Новый заказ' | t }}</button>
        }
      </div>
      <div class="card">
        <div class="filters">
          <mat-form-field>
            <mat-label>{{ 'Номер или клиент' | t }}</mat-label>
            <input matInput [(ngModel)]="q" (ngModelChange)="search$.next()" />
            <mat-icon matSuffix>search</mat-icon>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Статус' | t }}</mat-label>
            <mat-select [(ngModel)]="status" (selectionChange)="reload()">
              <mat-option [value]="null">{{ 'Все' | t }}</mat-option>
              @for (s of statuses; track s[0]) { <mat-option [value]="s[0]">{{ s[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Оплата' | t }}</mat-label>
            <mat-select [(ngModel)]="paymentStatus" (selectionChange)="reload()">
              <mat-option [value]="null">{{ 'Все' | t }}</mat-option>
              @for (s of payments; track s[0]) { <mat-option [value]="s[0]">{{ s[1] }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </div>
        <table mat-table [dataSource]="rows()" class="data">
          <ng-container matColumnDef="number">
            <th mat-header-cell *matHeaderCellDef>{{ 'Номер' | t }}</th>
            <td mat-cell *matCellDef="let o"><span class="mono">{{ o.number }}</span><div class="muted small">{{ o.createdAt | date: 'dd.MM.yyyy HH:mm' }}</div></td>
          </ng-container>
          <ng-container matColumnDef="client">
            <th mat-header-cell *matHeaderCellDef>{{ 'Клиент' | t }}</th>
            <td mat-cell *matCellDef="let o">{{ o.clientName }}<div class="muted small">{{ o.channel | label: CHANNEL }} · {{ o.createdBy }}</div></td>
          </ng-container>
          <ng-container matColumnDef="items">
            <th mat-header-cell *matHeaderCellDef class="num">{{ 'Позиций' | t }}</th>
            <td mat-cell *matCellDef="let o" class="num">{{ o.itemsCount }}</td>
          </ng-container>
          <ng-container matColumnDef="total">
            <th mat-header-cell *matHeaderCellDef class="num">{{ 'Сумма' | t }}</th>
            <td mat-cell *matCellDef="let o" class="num"><b>{{ o.total | money }}</b></td>
          </ng-container>
          <ng-container matColumnDef="status">
            <th mat-header-cell *matHeaderCellDef>{{ 'Статус' | t }}</th>
            <td mat-cell *matCellDef="let o"><span class="chip" [class]="'chip ' + (o.status | statusClass)">{{ o.status | label: ORDER_STATUS }}</span></td>
          </ng-container>
          <ng-container matColumnDef="payment">
            <th mat-header-cell *matHeaderCellDef>{{ 'Оплата' | t }}</th>
            <td mat-cell *matCellDef="let o"><span class="chip" [class]="'chip ' + (o.paymentStatus | statusClass)">{{ o.paymentStatus | label: PAYMENT_STATUS }}</span></td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols" (click)="router.navigate(['/orders', row.id])"></tr>
        </table>
        @if (!rows().length) { <div class="empty">{{ 'Заказы не найдены' | t }}</div> }
        <mat-paginator [length]="total()" [pageSize]="size" [pageSizeOptions]="[10, 20, 50]" (page)="onPage($event)" />
      </div>
    </div>`
})
export class OrdersComponent implements OnInit {
  readonly auth = inject(AuthService);
  readonly router = inject(Router);
  private readonly api = inject(ApiService);
  readonly ORDER_STATUS = ORDER_STATUS; readonly PAYMENT_STATUS = PAYMENT_STATUS; readonly CHANNEL = CHANNEL;
  readonly statuses = Object.entries(ORDER_STATUS);
  readonly payments = Object.entries(PAYMENT_STATUS);
  readonly cols = ['number', 'client', 'items', 'total', 'status', 'payment'];
  readonly rows = signal<OrderListItem[]>([]);
  readonly total = signal(0);
  readonly search$ = new Subject<void>();
  q = '';
  status: string | null = null;
  paymentStatus: string | null = null;
  page = 0;
  size = 20;

  ngOnInit(): void {
    this.search$.pipe(debounceTime(300)).subscribe(() => { this.page = 0; this.reload(); });
    this.reload();
  }

  reload(): void {
    this.api.get<Page<OrderListItem>>('/orders', { q: this.q, status: this.status, paymentStatus: this.paymentStatus,
      page: this.page, size: this.size })
      .subscribe({ next: p => { this.rows.set(p.content); this.total.set(p.totalElements); }, error: this.api.fail });
  }

  onPage(e: PageEvent): void {
    this.page = e.pageIndex;
    this.size = e.pageSize;
    this.reload();
  }

  importMarketplace(): void {
    this.api.post<{ number: string }>('/integrations/marketplace/simulate').subscribe({
      next: o => { this.api.ok(`Импортирован заказ ${o.number}`); this.reload(); },
      error: this.api.fail
    });
  }
}
