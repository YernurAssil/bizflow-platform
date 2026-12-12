import { Component, OnInit, computed, inject, input, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { Subject, debounceTime, switchMap } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { Client, Order, Page, Product, Warehouse } from '../../core/models';
import { SHARED_PIPES } from '../../shared/pipes';

interface Line { productId: number; sku: string; name: string; unit: string; quantity: number; price: number; discountPercent: number; available: number; }

/** Оформление заказа: выбор клиента, подбор товаров с автодополнением, расчёт итогов с НДС. */
@Component({
    selector: 'app-order-form',
    imports: [FormsModule, RouterLink, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatSelectModule,
        MatAutocompleteModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <button mat-icon-button routerLink="/orders" aria-label="Назад"><mat-icon>arrow_back</mat-icon></button>
        <h1>{{ id() ? 'Редактирование заказа ' + (number() ?? '') : 'Новый заказ' }}</h1>
      </div>
      <div class="card">
        <div class="form-grid">
          <mat-form-field>
            <mat-label>{{ 'Клиент' | t }}</mat-label>
            <mat-select [(ngModel)]="clientId" required>
              @for (c of clients(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Склад отгрузки' | t }}</mat-label>
            <mat-select [(ngModel)]="warehouseId">
              @for (w of warehouses(); track w.id) { <mat-option [value]="w.id">{{ w.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Канал продаж' | t }}</mat-label>
            <mat-select [(ngModel)]="channel">
              <mat-option value="OFFICE">{{ 'Офис' | t }}</mat-option>
              <mat-option value="PHONE">{{ 'Телефон' | t }}</mat-option>
              <mat-option value="WEBSITE">{{ 'Сайт' | t }}</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-form-field>
            <mat-label>{{ 'Комментарий' | t }}</mat-label>
            <input matInput [(ngModel)]="comment" maxlength="1000" />
          </mat-form-field>
        </div>

        <h2>{{ 'Товары' | t }}</h2>
        <mat-form-field class="full">
          <mat-label>{{ 'Добавить товар (артикул, наименование, штрихкод)' | t }}</mat-label>
          <input matInput [(ngModel)]="search" (ngModelChange)="search$.next($event)" [matAutocomplete]="auto" />
          <mat-icon matSuffix>add_shopping_cart</mat-icon>
          <mat-autocomplete #auto (optionSelected)="add($event.option.value)">
            @for (p of found(); track p.id) {
              <mat-option [value]="p">
                <span class="mono">{{ p.sku }}</span> · {{ p.name }} — {{ p.salePrice | money }}
                <span class="muted small">(доступно {{ p.available | num }} {{ p.unit }})</span>
              </mat-option>
            }
          </mat-autocomplete>
        </mat-form-field>

        <table class="lines">
          <thead><tr><th>{{ 'Товар' | t }}</th><th class="num">{{ 'Доступно' | t }}</th><th>{{ 'Кол-во' | t }}</th><th>{{ 'Цена, ₸' | t }}</th><th>{{ 'Скидка, %' | t }}</th><th class="num">{{ 'Сумма' | t }}</th><th></th></tr></thead>
          <tbody>
            @for (l of lines(); track l.productId; let i = $index) {
              <tr [class.short]="l.quantity > l.available">
                <td><span class="mono small">{{ l.sku }}</span><div>{{ l.name }}</div></td>
                <td class="num">{{ l.available | num }} {{ l.unit }}</td>
                <td><input class="cell" type="number" min="0.001" step="1" [(ngModel)]="l.quantity" (ngModelChange)="touch()" /></td>
                <td><input class="cell" type="number" min="0" [(ngModel)]="l.price" (ngModelChange)="touch()" /></td>
                <td><input class="cell small-cell" type="number" min="0" max="100" [(ngModel)]="l.discountPercent" (ngModelChange)="touch()" /></td>
                <td class="num">{{ lineTotal(l) | money }}</td>
                <td><button mat-icon-button (click)="remove(i)" aria-label="Удалить"><mat-icon>delete</mat-icon></button></td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="empty">{{ 'Добавьте товары через поиск выше' | t }}</td></tr>
            }
          </tbody>
        </table>
        @if (shortage()) { <div class="warn-box">{{ 'Количество по некоторым позициям превышает доступный остаток — подтверждение заказа будет невозможно до пополнения склада.' | t }}</div> }

        <div class="totals">
          <div>{{ 'Сумма без скидки:' | t }} <b>{{ subtotal() | money }}</b></div>
          <div>{{ 'Скидка:' | t }} <b>{{ subtotal() - total() | money }}</b></div>
          <div>в т.ч. НДС {{ vatRate }}%: <b>{{ vat() | money }}</b></div>
          <div class="grand">Итого: {{ total() | money }}</div>
        </div>
        <div class="row">
          <span class="spacer"></span>
          <button mat-button routerLink="/orders">{{ 'Отмена' | t }}</button>
          <button mat-flat-button color="primary" [disabled]="!clientId || !lines().length || saving()" (click)="save()">
            {{ 'Сохранить заказ' | t }}
          </button>
        </div>
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    h2 { font-size: 16px; font-weight: 500; margin: 8px 0; }
    table.lines { width: 100%; border-collapse: collapse; }
    table.lines th { text-align: left; font-weight: 500; color: var(--bf-muted); font-size: 13px; padding: 6px; border-bottom: 1px solid var(--bf-border); }
    table.lines td { padding: 6px; border-bottom: 1px solid var(--bf-divider); }
    tr.short { background: var(--bf-warn-soft); }
    .cell { width: 100px; padding: 6px; border: 1px solid var(--bf-border); border-radius: 6px; font: inherit; }
    .small-cell { width: 64px; }
    .totals { display: flex; flex-direction: column; align-items: flex-end; gap: 4px; margin: 16px 0; }
    .grand { font-size: 20px; font-weight: 500; }
  `]
})
export class OrderFormComponent implements OnInit {
  readonly id = input<string>();
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly clients = signal<Client[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly found = signal<Product[]>([]);
  readonly lines = signal<Line[]>([]);
  readonly number = signal<string | null>(null);
  readonly saving = signal(false);
  private readonly version = signal(0);
  readonly search$ = new Subject<string>();
  readonly vatRate = 16;
  clientId: number | null = null;
  warehouseId: number | null = 1;
  channel = 'OFFICE';
  comment = '';
  search = '';

  readonly subtotal = computed(() => { this.version(); return this.lines().reduce((a, l) => a + l.price * l.quantity, 0); });
  readonly total = computed(() => { this.version(); return this.lines().reduce((a, l) => a + this.lineTotal(l), 0); });
  readonly vat = computed(() => Math.round(this.total() * this.vatRate / (100 + this.vatRate) * 100) / 100);
  readonly shortage = computed(() => { this.version(); return this.lines().some(l => l.quantity > l.available); });

  ngOnInit(): void {
    this.api.get<Page<Client>>('/clients', { size: 100, sort: 'name,asc', status: 'ACTIVE' }).subscribe(p => this.clients.set(p.content));
    this.api.get<Warehouse[]>('/warehouses').subscribe(w => this.warehouses.set(w));
    this.search$.pipe(debounceTime(250), switchMap(q => this.api.get<Page<Product>>('/products',
      { q: typeof q === 'string' ? q : '', active: true, size: 15 })))
      .subscribe(p => this.found.set(p.content));
    const clientParam = this.route.snapshot.queryParamMap.get('clientId');
    if (clientParam) {
      this.clientId = Number(clientParam);
    }
    if (this.id()) {
      this.api.get<Order>(`/orders/${this.id()}`).subscribe(o => {
        this.number.set(o.number);
        this.clientId = o.clientId;
        this.warehouseId = o.warehouseId;
        this.channel = o.channel;
        this.comment = o.comment ?? '';
        this.lines.set(o.items.map(i => ({ productId: i.productId, sku: i.sku, name: i.name, unit: i.unit,
          quantity: Number(i.quantity), price: Number(i.price), discountPercent: Number(i.discountPercent), available: Infinity })));
      });
    }
  }

  add(p: Product): void {
    this.search = '';
    const existing = this.lines().find(l => l.productId === p.id);
    if (existing) {
      existing.quantity += 1;
      this.touch();
      return;
    }
    this.lines.update(ls => [...ls, { productId: p.id, sku: p.sku, name: p.name, unit: p.unit, quantity: 1,
      price: Number(p.salePrice), discountPercent: 0, available: Number(p.available) }]);
  }

  remove(i: number): void {
    this.lines.update(ls => ls.filter((_, idx) => idx !== i));
  }

  touch(): void {
    this.version.update(v => v + 1);
  }

  lineTotal(l: Line): number {
    return Math.round(l.price * l.quantity * (1 - (l.discountPercent || 0) / 100) * 100) / 100;
  }

  save(): void {
    this.saving.set(true);
    const body = {
      clientId: this.clientId, warehouseId: this.warehouseId, channel: this.channel, comment: this.comment,
      items: this.lines().map(l => ({ productId: l.productId, quantity: l.quantity, price: l.price, discountPercent: l.discountPercent || 0 }))
    };
    const req = this.id() ? this.api.put<Order>(`/orders/${this.id()}`, body) : this.api.post<Order>('/orders', body);
    req.subscribe({
      next: o => { this.api.ok(`Заказ ${o.number} сохранён`); this.router.navigate(['/orders', o.id]); },
      error: e => { this.saving.set(false); this.api.fail(e); }
    });
  }
}
