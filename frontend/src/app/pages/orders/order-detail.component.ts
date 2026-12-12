import { Component, OnInit, computed, inject, input, signal, ChangeDetectionStrategy } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatDialog } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { HistoryEntry, Invoice, Order } from '../../core/models';
import { CHANNEL, INVOICE_STATUS, ORDER_STATUS, PAYMENT_METHOD, PAYMENT_STATUS } from '../../core/labels';
import { prompt } from '../../shared/dialogs';
import { SHARED_PIPES } from '../../shared/pipes';
import { PaymentDialogComponent } from './payment-dialog.component';

interface ActionDef { status: string; label: string; icon: string; color?: 'primary' | 'warn'; needsApprove?: boolean; }

@Component({
    selector: 'app-order-detail',
    imports: [DatePipe, RouterLink, MatButtonModule, MatIconModule, MatProgressBarModule, ...SHARED_PIPES],
    template: `
    @if (order(); as o) {
      <div class="page">
        <div class="page-header">
          <button mat-icon-button routerLink="/orders" aria-label="Назад"><mat-icon>arrow_back</mat-icon></button>
          <h1>Заказ {{ o.number }}</h1>
          <span class="chip" [class]="'chip ' + (o.status | statusClass)">{{ o.status | label: ORDER_STATUS }}</span>
          <span class="chip" [class]="'chip ' + (o.paymentStatus | statusClass)">{{ o.paymentStatus | label: PAYMENT_STATUS }}</span>
        </div>
        @if (busy()) { <mat-progress-bar mode="indeterminate" /> }

        <div class="actions">
          @if (o.status === 'DRAFT' && auth.has('ORDER_WRITE')) {
            <button mat-stroked-button [routerLink]="['/orders', o.id, 'edit']"><mat-icon>edit</mat-icon> {{ 'Изменить' | t }}</button>
          }
          @for (a of actions(); track a.status) {
            <button mat-flat-button [color]="a.color ?? 'primary'" (click)="change(a)"><mat-icon>{{ a.icon }}</mat-icon> {{ a.label }}</button>
          }
          @if ((o.status === 'CONFIRMED' || o.status === 'SHIPPED') && !invoice() && (auth.has('ORDER_WRITE') || auth.has('PAYMENT_WRITE'))) {
            <button mat-stroked-button (click)="issueInvoice()"><mat-icon>request_page</mat-icon> {{ 'Выставить счёт' | t }}</button>
          }
          <span class="spacer"></span>
          @if (invoice()) {
            <button mat-stroked-button (click)="api.download('/reports/invoice/' + invoice()!.id)"><mat-icon>print</mat-icon> {{ 'Счёт на оплату' | t }}</button>
          }
          @if (o.status === 'CONFIRMED' || o.status === 'SHIPPED' || o.status === 'COMPLETED') {
            <button mat-stroked-button (click)="api.download('/reports/waybill/' + o.id)"><mat-icon>local_shipping</mat-icon> {{ 'Накладная З-2' | t }}</button>
          }
        </div>

        @if (o.status === 'PENDING_APPROVAL') {
          <div class="warn-box">{{ 'Заказ ожидает согласования ответственным менеджером (бизнес-процесс «Согласование крупных заказов»). Решение принимается в разделе «Мои задачи».' | t }}</div>
        }
        @if (o.cancelReason) { <div class="error-box">Причина отмены: {{ o.cancelReason }}</div> }

        <div class="grid grid-2">
          <div class="card">
            <h2>{{ 'Сведения' | t }}</h2>
            <dl>
              <dt>{{ 'Клиент' | t }}</dt><dd><a [routerLink]="['/clients', o.clientId]">{{ o.clientName }}</a></dd>
              <dt>{{ 'Канал' | t }}</dt><dd>{{ o.channel | label: CHANNEL }} @if (o.externalRef) { <span class="mono small">({{ o.externalRef }})</span> }</dd>
              <dt>{{ 'Создан' | t }}</dt><dd>{{ o.createdAt | date: 'dd.MM.yyyy HH:mm' }}, {{ o.createdBy }}</dd>
              @if (o.approvedBy) { <dt>{{ 'Согласовал' | t }}</dt><dd>{{ o.approvedBy }}</dd> }
              @if (o.shippedAt) { <dt>{{ 'Отгружен' | t }}</dt><dd>{{ o.shippedAt | date: 'dd.MM.yyyy HH:mm' }}</dd> }
              @if (o.comment) { <dt>{{ 'Комментарий' | t }}</dt><dd>{{ o.comment }}</dd> }
            </dl>
          </div>
          <div class="card">
            <h2>{{ 'Счёт и оплаты' | t }}</h2>
            @if (invoice(); as inv) {
              <div class="row">
                <span class="mono">{{ inv.number }}</span>
                <span class="chip" [class]="'chip ' + (inv.status | statusClass)">{{ inv.status | label: INVOICE_STATUS }}</span>
                @if (inv.overdue) { <span class="chip bad">{{ 'просрочен' | t }}</span> }
                <span class="spacer"></span>
                @if (inv.outstanding > 0 && auth.has('PAYMENT_WRITE')) {
                  <button mat-flat-button color="primary" (click)="pay(inv)"><mat-icon>payments</mat-icon> {{ 'Оплата' | t }}</button>
                }
              </div>
              <p>Сумма {{ inv.amount | money }}, оплачено {{ inv.paidAmount | money }}, к оплате <b>{{ inv.outstanding | money }}</b>. Срок: {{ inv.dueDate | date: 'dd.MM.yyyy' }}</p>
              @for (p of inv.payments; track p.id) {
                <div class="pay"><span>{{ p.paidAt | date: 'dd.MM.yyyy HH:mm' }}</span><span>{{ p.method | label: PAYMENT_METHOD }}</span>
                  <span class="num"><b>{{ p.amount | money }}</b></span><span class="muted small">{{ p.reference }}</span></div>
              }
            } @else { <div class="muted">{{ 'Счёт ещё не выставлен' | t }}</div> }
          </div>
        </div>

        <div class="card items">
          <h2>{{ 'Позиции' | t }}</h2>
          <table class="lines">
            <thead><tr><th>{{ 'Артикул' | t }}</th><th>{{ 'Наименование' | t }}</th><th class="num">{{ 'Кол-во' | t }}</th><th class="num">{{ 'Цена' | t }}</th><th class="num">{{ 'Скидка' | t }}</th><th class="num">{{ 'НДС' | t }}</th><th class="num">{{ 'Сумма' | t }}</th></tr></thead>
            <tbody>
              @for (i of o.items; track i.id) {
                <tr><td class="mono">{{ i.sku }}</td><td>{{ i.name }}</td><td class="num">{{ i.quantity | num }} {{ i.unit }}</td>
                  <td class="num">{{ i.price | money }}</td><td class="num">{{ i.discountPercent | num }}%</td>
                  <td class="num">{{ i.vatAmount | money }}</td><td class="num"><b>{{ i.lineTotal | money }}</b></td></tr>
              }
            </tbody>
          </table>
          <div class="totals">
            <div>Без скидки: {{ o.subtotal | money }} · Скидка: {{ o.discountTotal | money }} · в т.ч. НДС {{ o.vatRate | num }}%: {{ o.vatTotal | money }}</div>
            <div class="grand">Итого: {{ o.total | money }}</div>
          </div>
        </div>

        <div class="card">
          <h2>{{ 'История статусов' | t }}</h2>
          @for (h of history(); track $index) {
            <div class="hist">
              <span class="muted small">{{ h.changedAt | date: 'dd.MM.yyyy HH:mm:ss' }}</span>
              <span>{{ h.fromStatus ? (h.fromStatus | label: ORDER_STATUS) + ' → ' : '' }}<b>{{ h.toStatus | label: ORDER_STATUS }}</b></span>
              <span class="muted">{{ h.changedBy }}</span>
              @if (h.comment) { <span class="small">— {{ h.comment }}</span> }
            </div>
          }
        </div>
      </div>
    }`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .actions { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 16px; }
    dl { display: grid; grid-template-columns: 120px 1fr; gap: 6px 12px; margin: 0; } dt { color: var(--bf-muted); } dd { margin: 0; }
    .items, .card + .card { margin-top: 16px; }
    table.lines { width: 100%; border-collapse: collapse; }
    table.lines th { text-align: left; font-weight: 500; color: var(--bf-muted); font-size: 13px; padding: 6px; border-bottom: 1px solid var(--bf-border); }
    table.lines td { padding: 6px; border-bottom: 1px solid var(--bf-divider); }
    .totals { display: flex; flex-direction: column; align-items: flex-end; margin-top: 12px; gap: 4px; }
    .grand { font-size: 20px; font-weight: 500; }
    .pay { display: grid; grid-template-columns: 140px 160px 120px 1fr; gap: 8px; padding: 4px 0; }
    .hist { display: flex; gap: 12px; padding: 6px 0; border-bottom: 1px solid var(--bf-divider); flex-wrap: wrap; }
  `]
})
export class OrderDetailComponent implements OnInit {
  readonly id = input.required<string>();
  readonly auth = inject(AuthService);
  readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly ORDER_STATUS = ORDER_STATUS; readonly PAYMENT_STATUS = PAYMENT_STATUS; readonly CHANNEL = CHANNEL;
  readonly INVOICE_STATUS = INVOICE_STATUS; readonly PAYMENT_METHOD = PAYMENT_METHOD;
  readonly order = signal<Order | null>(null);
  readonly invoice = signal<Invoice | null>(null);
  readonly history = signal<HistoryEntry[]>([]);
  readonly busy = signal(false);

  private readonly defs: ActionDef[] = [
    { status: 'PENDING_APPROVAL', label: 'На согласование', icon: 'how_to_reg' },
    { status: 'CONFIRMED', label: 'Подтвердить и зарезервировать', icon: 'task_alt', needsApprove: true },
    { status: 'SHIPPED', label: 'Отгрузить', icon: 'local_shipping' },
    { status: 'COMPLETED', label: 'Завершить', icon: 'done_all' },
    { status: 'CANCELLED', label: 'Отменить', icon: 'cancel', color: 'warn' }
  ];

  readonly actions = computed(() => {
    const o = this.order();
    if (!o || !this.auth.has('ORDER_WRITE')) {
      return [];
    }
    return this.defs.filter(d => o.allowedTransitions.includes(d.status))
      .filter(d => !(o.status === 'PENDING_APPROVAL' && (d.status === 'CONFIRMED' || d.status === 'CANCELLED'))
        || this.auth.has('ORDER_APPROVE'))
      .filter(d => d.status !== 'COMPLETED' || o.paymentStatus === 'PAID')
      .filter(d => d.status !== 'DRAFT');
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<Order>(`/orders/${this.id()}`).subscribe({ next: o => this.order.set(o), error: this.api.fail });
    this.api.get<HistoryEntry[]>(`/orders/${this.id()}/history`).subscribe(h => this.history.set(h));
    this.api.get<Invoice>(`/orders/${this.id()}/invoice`).subscribe({ next: i => this.invoice.set(i), error: () => this.invoice.set(null) });
  }

  change(a: ActionDef): void {
    const run = (comment?: string) => {
      this.busy.set(true);
      const path = a.status === 'CANCELLED' ? `/orders/${this.id()}/cancel` : `/orders/${this.id()}/status`;
      const body = a.status === 'CANCELLED' ? { reason: comment } : { status: a.status, comment };
      this.api.post<Order>(path, body).subscribe({
        next: () => { this.busy.set(false); this.api.ok('Статус заказа изменён'); this.load(); },
        error: e => { this.busy.set(false); this.api.fail(e); }
      });
    };
    if (a.status === 'CANCELLED') {
      prompt(this.dialog, { title: 'Отмена заказа', label: 'Причина отмены', required: true, confirmText: 'Отменить заказ' })
        .subscribe(r => r && run(r));
    } else {
      run();
    }
  }

  issueInvoice(): void {
    this.api.post<Invoice>(`/orders/${this.id()}/invoice`).subscribe({
      next: i => { this.invoice.set(i); this.api.ok(`Выставлен счёт ${i.number}`); },
      error: this.api.fail
    });
  }

  pay(inv: Invoice): void {
    this.dialog.open(PaymentDialogComponent, { data: inv, width: '560px' }).afterClosed()
      .subscribe(r => r && this.load());
  }
}
