import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatDialog, MatDialogModule, MatDialogRef, MAT_DIALOG_DATA } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, Product, PurchaseOrder, PurchaseRequest, Supplier, Warehouse } from '../../core/models';
import { PR_STATUS } from '../../core/labels';
import { prompt } from '../../shared/dialogs';
import { SHARED_PIPES } from '../../shared/pipes';
import { TranslatePipe } from '../../core/preferences';

@Component({
    imports: [TranslatePipe, FormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule],
    template: `
    <h2 mat-dialog-title>{{ 'Заявка на закупку' | t }}</h2>
    <mat-dialog-content class="dialog-wide">
      <mat-form-field class="full"><mat-label>{{ 'Основание' | t }}</mat-label><input matInput [(ngModel)]="reason" maxlength="500" /></mat-form-field>
      @for (l of lines; track $index; let i = $index) {
        <div class="row">
          <mat-form-field class="grow">
            <mat-label>{{ 'Товар' | t }}</mat-label>
            <mat-select [(ngModel)]="l.productId">
              @for (p of products(); track p.id) { <mat-option [value]="p.id">{{ p.sku }} · {{ p.name }} (ост. {{ p.available }})</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field class="qty"><mat-label>{{ 'Кол-во' | t }}</mat-label><input matInput type="number" min="0.001" [(ngModel)]="l.quantity" /></mat-form-field>
          <button mat-icon-button (click)="lines.splice(i, 1)" aria-label="Удалить"><mat-icon>delete</mat-icon></button>
        </div>
      }
      <button mat-button (click)="lines.push({ productId: null, quantity: 1 })"><mat-icon>add</mat-icon> {{ 'Позиция' | t }}</button>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-stroked-button [disabled]="!valid()" (click)="save(false)">{{ 'Сохранить черновик' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="!valid()" (click)="save(true)">{{ 'Отправить на согласование' | t }}</button>
    </mat-dialog-actions>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`.grow { flex: 1; } .qty { width: 120px; }`]
})
export class RequestDialogComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly ref = inject(MatDialogRef<RequestDialogComponent>);
  readonly products = signal<Product[]>([]);
  reason = '';
  lines: { productId: number | null; quantity: number }[] = [{ productId: null, quantity: 1 }];

  ngOnInit(): void {
    this.api.get<Page<Product>>('/products', { size: 200, active: true }).subscribe(p => this.products.set(p.content));
  }

  valid(): boolean {
    return this.lines.length > 0 && this.lines.every(l => l.productId && l.quantity > 0);
  }

  save(submit: boolean): void {
    this.api.post<PurchaseRequest>('/purchase-requests', { reason: this.reason, items: this.lines }, { submit })
      .subscribe({ next: r => this.ref.close(r), error: this.api.fail });
  }
}

@Component({
    imports: [TranslatePipe, FormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>Заказ поставщику по заявке {{ data.number }}</h2>
    <mat-dialog-content>
      <mat-form-field class="full">
        <mat-label>{{ 'Поставщик' | t }}</mat-label>
        <mat-select [(ngModel)]="supplierId">
          @for (s of suppliers(); track s.id) { <mat-option [value]="s.id">{{ s.name }} (поставка {{ s.leadTimeDays }} дн.)</mat-option> }
        </mat-select>
      </mat-form-field>
      <mat-form-field class="full">
        <mat-label>{{ 'Склад приёмки' | t }}</mat-label>
        <mat-select [(ngModel)]="warehouseId">
          @for (w of warehouses(); track w.id) { <mat-option [value]="w.id">{{ w.name }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <mat-form-field class="full"><mat-label>{{ 'Ожидаемая дата' | t }}</mat-label><input matInput type="date" [(ngModel)]="expectedDate" /></mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="!supplierId" (click)="save()">{{ 'Создать заказ' | t }}</button>
    </mat-dialog-actions>`
})
export class CreatePoDialogComponent implements OnInit {
  readonly data = inject<PurchaseRequest>(MAT_DIALOG_DATA);
  private readonly api = inject(ApiService);
  private readonly ref = inject(MatDialogRef<CreatePoDialogComponent>);
  readonly suppliers = signal<Supplier[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  supplierId: number | null = null;
  warehouseId: number | null = 1;
  expectedDate = '';

  ngOnInit(): void {
    this.api.get<Supplier[]>('/suppliers').subscribe(s => this.suppliers.set(s.filter(x => x.active)));
    this.api.get<Warehouse[]>('/warehouses').subscribe(w => this.warehouses.set(w));
  }

  save(): void {
    this.api.post<PurchaseOrder>(`/purchase-requests/${this.data.id}/order`,
      { supplierId: this.supplierId, warehouseId: this.warehouseId, expectedDate: this.expectedDate || null })
      .subscribe({ next: po => this.ref.close(po), error: this.api.fail });
  }
}

@Component({
    selector: 'app-purchase-requests',
    imports: [FormsModule, DatePipe, MatButtonModule, MatIconModule, MatFormFieldModule, MatSelectModule, MatExpansionModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Заявки на закупку' | t }}</h1>
        <mat-form-field class="flt">
          <mat-label>{{ 'Статус' | t }}</mat-label>
          <mat-select [(ngModel)]="status" (selectionChange)="load()">
            <mat-option [value]="null">{{ 'Все' | t }}</mat-option>
            @for (s of statuses; track s[0]) { <mat-option [value]="s[0]">{{ s[1] }}</mat-option> }
          </mat-select>
        </mat-form-field>
        @if (auth.has('PURCHASE_WRITE')) {
          <button mat-flat-button color="primary" (click)="create()"><mat-icon>add</mat-icon> {{ 'Заявка' | t }}</button>
        }
      </div>
      <mat-accordion>
        @for (r of rows(); track r.id) {
          <mat-expansion-panel>
            <mat-expansion-panel-header>
              <mat-panel-title><span class="mono">{{ r.number }}</span>
                @if (r.source === 'AUTO_LOW_STOCK') { <span class="chip info auto">{{ 'авто' | t }}</span> }</mat-panel-title>
              <mat-panel-description>
                <span class="desc">{{ r.reason }}</span>
                <b>{{ r.estimatedTotal | money }}</b>
                <span class="chip" [class]="'chip ' + (r.status | statusClass)">{{ r.status | label: PR_STATUS }}</span>
              </mat-panel-description>
            </mat-expansion-panel-header>
            <div class="muted small">Создана {{ r.createdAt | date: 'dd.MM.yyyy HH:mm' }}, {{ r.createdBy }}
              @if (r.decidedBy) { · решение: {{ r.decidedBy }} {{ r.decidedAt | date: 'dd.MM.yyyy HH:mm' }} {{ r.decisionComment }} }</div>
            <table class="lines">
              @for (i of r.items; track i.id) {
                <tr><td class="mono">{{ i.sku }}</td><td>{{ i.name }}</td><td class="num">{{ i.quantity | num }} {{ i.unit }}</td>
                  <td class="num">× {{ i.estimatedPrice | money }}</td><td class="num">{{ i.quantity * i.estimatedPrice | money }}</td></tr>
              }
            </table>
            <div class="row actions">
              @if (r.status === 'DRAFT' && auth.has('PURCHASE_WRITE')) {
                <button mat-stroked-button (click)="act(r, 'submit')">{{ 'Отправить на согласование' | t }}</button>
              }
              @if (r.status === 'SUBMITTED' && auth.has('PURCHASE_APPROVE')) {
                <button mat-flat-button color="primary" (click)="decide(r, true)">{{ 'Согласовать' | t }}</button>
                <button mat-stroked-button color="warn" (click)="decide(r, false)">{{ 'Отклонить' | t }}</button>
              }
              @if (r.status === 'APPROVED' && auth.has('PURCHASE_WRITE')) {
                <button mat-flat-button color="primary" (click)="order(r)"><mat-icon>shopping_cart</mat-icon> {{ 'Сформировать заказ поставщику' | t }}</button>
              }
            </div>
          </mat-expansion-panel>
        } @empty { <div class="card empty">{{ 'Заявок нет' | t }}</div> }
      </mat-accordion>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .flt { width: 200px; }
    .desc { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; margin-right: 12px; }
    mat-panel-description { display: flex; gap: 12px; align-items: center; }
    .auto { margin-left: 8px; }
    table.lines { width: 100%; margin: 8px 0; border-collapse: collapse; }
    table.lines td { padding: 4px 6px; border-bottom: 1px solid var(--bf-divider); }
    .actions { justify-content: flex-end; }
  `]
})
export class PurchaseRequestsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);
  readonly PR_STATUS = PR_STATUS;
  readonly statuses = Object.entries(PR_STATUS);
  readonly rows = signal<PurchaseRequest[]>([]);
  status: string | null = null;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<PurchaseRequest[]>('/purchase-requests', { status: this.status })
      .subscribe({ next: r => this.rows.set(r), error: this.api.fail });
  }

  create(): void {
    this.dialog.open(RequestDialogComponent).afterClosed().subscribe(r => r && this.load());
  }

  act(r: PurchaseRequest, action: string): void {
    this.api.post(`/purchase-requests/${r.id}/${action}`).subscribe({ next: () => this.load(), error: this.api.fail });
  }

  decide(r: PurchaseRequest, approved: boolean): void {
    prompt(this.dialog, { title: approved ? 'Согласовать заявку' : 'Отклонить заявку', label: 'Комментарий',
      required: !approved, confirmText: approved ? 'Согласовать' : 'Отклонить' }).subscribe(comment => {
      if (comment !== undefined) {
        this.api.post(`/purchase-requests/${r.id}/decision`, { approved, comment })
          .subscribe({ next: () => this.load(), error: this.api.fail });
      }
    });
  }

  order(r: PurchaseRequest): void {
    this.dialog.open(CreatePoDialogComponent, { data: r, width: '520px' }).afterClosed().subscribe(po => {
      if (po) {
        this.api.ok(`Создан заказ поставщику ${po.number}`);
        this.router.navigate(['/purchase-orders']);
      }
    });
  }
}
