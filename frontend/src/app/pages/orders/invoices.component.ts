import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatTableModule } from '@angular/material/table';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDialog } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Invoice } from '../../core/models';
import { INVOICE_STATUS } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';
import { PaymentDialogComponent } from './payment-dialog.component';

@Component({
    selector: 'app-invoices',
    imports: [FormsModule, DatePipe, RouterLink, MatTableModule, MatButtonModule, MatIconModule, MatButtonToggleModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Счета и оплаты' | t }}</h1>
        <mat-button-toggle-group [(ngModel)]="filter" aria-label="Фильтр">
          <mat-button-toggle value="all">{{ 'Все' | t }}</mat-button-toggle>
          <mat-button-toggle value="open">{{ 'Неоплаченные' | t }}</mat-button-toggle>
          <mat-button-toggle value="overdue">{{ 'Просроченные' | t }}</mat-button-toggle>
        </mat-button-toggle-group>
        @if (auth.has('REPORT_READ')) {
          <button mat-stroked-button (click)="api.download('/reports/receivables', { format: 'xlsx' })"><mat-icon>download</mat-icon> {{ 'Дебиторка (Excel)' | t }}</button>
        }
      </div>
      <div class="grid grid-3 sums">
        <div class="card"><div class="muted">{{ 'Выставлено' | t }}</div><div class="big">{{ totals().amount | money }}</div></div>
        <div class="card"><div class="muted">{{ 'Получено' | t }}</div><div class="big good">{{ totals().paid | money }}</div></div>
        <div class="card"><div class="muted">{{ 'Дебиторская задолженность' | t }}</div><div class="big bad">{{ totals().outstanding | money }}</div></div>
      </div>
      <div class="card">
        <table mat-table [dataSource]="visible()" class="data">
          <ng-container matColumnDef="number">
            <th mat-header-cell *matHeaderCellDef>{{ 'Счёт' | t }}</th>
            <td mat-cell *matCellDef="let i"><span class="mono">{{ i.number }}</span><div class="muted small">{{ i.issueDate | date: 'dd.MM.yyyy' }}</div></td>
          </ng-container>
          <ng-container matColumnDef="order">
            <th mat-header-cell *matHeaderCellDef>{{ 'Заказ / клиент' | t }}</th>
            <td mat-cell *matCellDef="let i"><a [routerLink]="['/orders', i.orderId]" class="mono">{{ i.orderNumber }}</a><div>{{ i.clientName }}</div></td>
          </ng-container>
          <ng-container matColumnDef="amount">
            <th mat-header-cell *matHeaderCellDef class="num">{{ 'Сумма' | t }}</th>
            <td mat-cell *matCellDef="let i" class="num">{{ i.amount | money }}</td>
          </ng-container>
          <ng-container matColumnDef="outstanding">
            <th mat-header-cell *matHeaderCellDef class="num">{{ 'К оплате' | t }}</th>
            <td mat-cell *matCellDef="let i" class="num"><b>{{ i.outstanding | money }}</b></td>
          </ng-container>
          <ng-container matColumnDef="due">
            <th mat-header-cell *matHeaderCellDef>{{ 'Срок' | t }}</th>
            <td mat-cell *matCellDef="let i">{{ i.dueDate | date: 'dd.MM.yyyy' }} @if (i.overdue) { <span class="chip bad">{{ 'просрочен' | t }}</span> }</td>
          </ng-container>
          <ng-container matColumnDef="status">
            <th mat-header-cell *matHeaderCellDef>{{ 'Статус' | t }}</th>
            <td mat-cell *matCellDef="let i"><span class="chip" [class]="'chip ' + (i.status | statusClass)">{{ i.status | label: INVOICE_STATUS }}</span></td>
          </ng-container>
          <ng-container matColumnDef="actions">
            <th mat-header-cell *matHeaderCellDef></th>
            <td mat-cell *matCellDef="let i" class="right">
              <button mat-icon-button (click)="api.download('/reports/invoice/' + i.id)" aria-label="Печать"><mat-icon>print</mat-icon></button>
              @if (i.outstanding > 0 && auth.has('PAYMENT_WRITE')) {
                <button mat-stroked-button (click)="pay(i)">{{ 'Оплата' | t }}</button>
              }
            </td>
          </ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols"></tr>
        </table>
        @if (!visible().length) { <div class="empty">{{ 'Счетов нет' | t }}</div> }
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`.sums { margin-bottom: 16px; } .big { font-size: 22px; font-weight: 500; margin-top: 4px; } .good { color: var(--bf-good); } .bad { color: var(--bf-bad); }`]
})
export class InvoicesComponent implements OnInit {
  readonly auth = inject(AuthService);
  readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly INVOICE_STATUS = INVOICE_STATUS;
  readonly cols = ['number', 'order', 'amount', 'outstanding', 'due', 'status', 'actions'];
  readonly invoices = signal<Invoice[]>([]);
  private readonly filterSig = signal<'all' | 'open' | 'overdue'>('all');
  get filter() { return this.filterSig(); }
  set filter(v: 'all' | 'open' | 'overdue') { this.filterSig.set(v); }
  readonly visible = computed(() => this.invoices().filter(i => this.filterSig() === 'all'
    || (this.filterSig() === 'open' && i.outstanding > 0) || (this.filterSig() === 'overdue' && i.overdue)));
  readonly totals = computed(() => this.invoices().reduce((a, i) => ({
    amount: a.amount + Number(i.amount), paid: a.paid + Number(i.paidAmount), outstanding: a.outstanding + Number(i.outstanding)
  }), { amount: 0, paid: 0, outstanding: 0 }));

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<Invoice[]>('/invoices').subscribe({ next: i => this.invoices.set(i), error: this.api.fail });
  }

  pay(i: Invoice): void {
    this.dialog.open(PaymentDialogComponent, { data: i, width: '560px' }).afterClosed().subscribe(r => r && this.load());
  }
}
