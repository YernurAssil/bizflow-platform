import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatExpansionModule } from '@angular/material/expansion';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { PurchaseOrder } from '../../core/models';
import { PO_STATUS } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';

/** Приёмка товара по заказу поставщику (частичная или полная). */
@Component({
    imports: [FormsModule, MatDialogModule, MatButtonModule, ...SHARED_PIPES],
    template: `
    <h2 mat-dialog-title>Приёмка по заказу {{ data.number }}</h2>
    <mat-dialog-content class="dialog-wide">
      <p class="muted">{{ 'Укажите фактически поступившее количество. Товар будет оприходован на склад по цене закупки, себестоимость пересчитается по средневзвешенному методу.' | t }}</p>
      <table class="lines">
        <thead><tr><th>{{ 'Товар' | t }}</th><th class="num">{{ 'Заказано' | t }}</th><th class="num">{{ 'Принято ранее' | t }}</th><th>{{ 'Принять сейчас' | t }}</th></tr></thead>
        @for (i of data.items; track i.id) {
          <tr><td>{{ i.name }}</td><td class="num">{{ i.quantity | num }} {{ i.unit }}</td><td class="num">{{ i.receivedQuantity | num }}</td>
            <td><input class="cell" type="number" min="0" [max]="i.quantity - i.receivedQuantity" [(ngModel)]="qty[i.id]" /></td></tr>
        }
      </table>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" (click)="save()">{{ 'Оприходовать' | t }}</button>
    </mat-dialog-actions>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`table.lines { width: 100%; border-collapse: collapse; } td, th { padding: 6px; border-bottom: 1px solid var(--bf-divider); text-align: left; }
    .cell { width: 110px; padding: 6px; border: 1px solid var(--bf-border); border-radius: 6px; font: inherit; }`]
})
export class ReceiveDialogComponent {
  readonly data = inject<PurchaseOrder>(MAT_DIALOG_DATA);
  private readonly api = inject(ApiService);
  private readonly ref = inject(MatDialogRef<ReceiveDialogComponent>);
  readonly qty: Record<number, number> = {};

  constructor() {
    this.data.items.forEach(i => (this.qty[i.id] = Number(i.quantity) - Number(i.receivedQuantity)));
  }

  save(): void {
    const lines = Object.entries(this.qty).filter(([, q]) => Number(q) > 0).map(([id, q]) => ({ itemId: Number(id), quantity: Number(q) }));
    if (!lines.length) {
      this.api.error('Не указано количество');
      return;
    }
    this.api.post<PurchaseOrder>(`/purchase-orders/${this.data.id}/receive`, { lines }).subscribe({
      next: po => { this.api.ok('Товар оприходован'); this.ref.close(po); }, error: this.api.fail
    });
  }
}

@Component({
    selector: 'app-purchase-orders',
    imports: [DatePipe, MatButtonModule, MatIconModule, MatExpansionModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header"><h1>{{ 'Заказы поставщикам' | t }}</h1></div>
      <mat-accordion>
        @for (o of rows(); track o.id) {
          <mat-expansion-panel>
            <mat-expansion-panel-header>
              <mat-panel-title><span class="mono">{{ o.number }}</span></mat-panel-title>
              <mat-panel-description>
                <span class="desc">{{ o.supplierName }}</span>
                <b>{{ o.total | money }}</b>
                <span class="chip" [class]="'chip ' + (o.status | statusClass)">{{ o.status | label: PO_STATUS }}</span>
              </mat-panel-description>
            </mat-expansion-panel-header>
            <div class="muted small">Создан {{ o.createdAt | date: 'dd.MM.yyyy' }} ({{ o.createdBy }}), ожидается {{ o.expectedDate | date: 'dd.MM.yyyy' }}
              @if (o.receivedAt) { · принят {{ o.receivedAt | date: 'dd.MM.yyyy HH:mm' }} }</div>
            <table class="lines">
              @for (i of o.items; track i.id) {
                <tr><td class="mono">{{ i.sku }}</td><td>{{ i.name }}</td>
                  <td class="num">{{ i.receivedQuantity | num }} / {{ i.quantity | num }} {{ i.unit }}</td>
                  <td class="num">× {{ i.price | money }}</td><td class="num">{{ i.quantity * i.price | money }}</td></tr>
              }
            </table>
            <div class="row actions">
              @if ((o.status === 'ORDERED' || o.status === 'PARTIALLY_RECEIVED') && auth.has('INVENTORY_WRITE')) {
                <button mat-flat-button color="primary" (click)="receive(o)"><mat-icon>move_to_inbox</mat-icon> {{ 'Принять товар' | t }}</button>
              }
              @if (o.status === 'ORDERED' && auth.has('PURCHASE_APPROVE')) {
                <button mat-button color="warn" (click)="cancel(o)">{{ 'Отменить заказ' | t }}</button>
              }
            </div>
          </mat-expansion-panel>
        } @empty { <div class="card empty">{{ 'Заказов поставщикам нет. Сформируйте их из согласованных заявок.' | t }}</div> }
      </mat-accordion>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .desc { flex: 1; } mat-panel-description { display: flex; gap: 12px; align-items: center; }
    table.lines { width: 100%; margin: 8px 0; border-collapse: collapse; } table.lines td { padding: 4px 6px; border-bottom: 1px solid var(--bf-divider); }
    .actions { justify-content: flex-end; }
  `]
})
export class PurchaseOrdersComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly PO_STATUS = PO_STATUS;
  readonly rows = signal<PurchaseOrder[]>([]);

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<PurchaseOrder[]>('/purchase-orders').subscribe({ next: r => this.rows.set(r), error: this.api.fail });
  }

  receive(o: PurchaseOrder): void {
    this.dialog.open(ReceiveDialogComponent, { data: o }).afterClosed().subscribe(r => r && this.load());
  }

  cancel(o: PurchaseOrder): void {
    this.api.post(`/purchase-orders/${o.id}/cancel`).subscribe({ next: () => this.load(), error: this.api.fail });
  }
}
