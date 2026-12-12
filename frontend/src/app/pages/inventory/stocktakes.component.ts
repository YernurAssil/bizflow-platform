import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MatInputModule } from '@angular/material/input';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Stocktake, Warehouse } from '../../core/models';
import { SHARED_PIPES } from '../../shared/pipes';

/** Инвентаризация: создание документа (фиксация учётных остатков), ввод факта, проведение корректировок. */
@Component({
    selector: 'app-stocktakes',
    imports: [FormsModule, DatePipe, MatButtonModule, MatIconModule, MatFormFieldModule, MatSelectModule, MatInputModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Инвентаризация' | t }}</h1>
        @if (auth.has('INVENTORY_WRITE')) {
          <mat-form-field class="wh">
            <mat-label>{{ 'Склад' | t }}</mat-label>
            <mat-select [(ngModel)]="warehouseId">
              @for (w of warehouses(); track w.id) { <mat-option [value]="w.id">{{ w.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <button mat-flat-button color="primary" [disabled]="!warehouseId" (click)="create()"><mat-icon>add</mat-icon> {{ 'Начать инвентаризацию' | t }}</button>
        }
      </div>
      <div class="layout">
        <div class="card list">
          @for (s of list(); track s.id) {
            <div class="item" [class.sel]="current()?.id === s.id" (click)="open(s.id)">
              <div class="mono">{{ s.number }}</div>
              <div class="small">{{ s.warehouseName }}</div>
              <div class="row small"><span class="muted">{{ s.createdAt | date: 'dd.MM.yyyy' }}</span>
                <span class="chip" [class]="'chip ' + (s.status === 'COMPLETED' ? 'good' : s.status === 'DRAFT' ? 'warn' : 'bad')">
                  {{ s.status === 'DRAFT' ? 'Черновик' : s.status === 'COMPLETED' ? 'Проведена' : 'Отменена' }}</span></div>
            </div>
          } @empty { <div class="empty">{{ 'Документов нет' | t }}</div> }
        </div>
        <div class="card">
          @if (current(); as st) {
            <div class="row">
              <h2>{{ st.number }} — {{ st.warehouseName }}</h2>
              <span class="spacer"></span>
              @if (st.status === 'DRAFT' && auth.has('INVENTORY_WRITE')) {
                <button mat-stroked-button (click)="saveCounts()"><mat-icon>save</mat-icon> {{ 'Сохранить факт' | t }}</button>
                <button mat-flat-button color="primary" (click)="complete()"><mat-icon>task_alt</mat-icon> {{ 'Провести' | t }}</button>
                <button mat-button color="warn" (click)="cancel()">{{ 'Отменить' | t }}</button>
              }
            </div>
            <p class="muted small">{{ 'Пустое поле «Факт» означает совпадение с учётом. При проведении расхождения оформляются корректировками (излишек/недостача).' | t }}</p>
            <table class="lines">
              <thead><tr><th>{{ 'Артикул' | t }}</th><th>{{ 'Товар' | t }}</th><th class="num">{{ 'Учёт' | t }}</th><th>{{ 'Факт' | t }}</th><th class="num">{{ 'Расхождение' | t }}</th></tr></thead>
              <tbody>
                @for (l of st.lines; track l.id) {
                  <tr>
                    <td class="mono">{{ l.sku }}</td><td>{{ l.name }}</td>
                    <td class="num">{{ l.expectedQty | num }} {{ l.unit }}</td>
                    <td>
                      @if (st.status === 'DRAFT') {
                        <input class="cell" type="number" min="0" [(ngModel)]="counts[l.id]" [placeholder]="'' + l.expectedQty" />
                      } @else { {{ l.actualQty ?? '—' }} }
                    </td>
                    <td class="num">
                      @if (diff(l.id, l.expectedQty, l.actualQty); as d) {
                        <span [class]="d > 0 ? 'chip good' : 'chip bad'">{{ d > 0 ? '+' : '' }}{{ d | num }}</span>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          } @else { <div class="empty">{{ 'Выберите документ или начните новую инвентаризацию' | t }}</div> }
        </div>
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .wh { width: 220px; }
    .layout { display: grid; grid-template-columns: 280px 1fr; gap: 16px; }
    .item { padding: 10px; border-radius: 8px; cursor: pointer; border-bottom: 1px solid var(--bf-divider); }
    .item.sel { background: var(--bf-primary-soft); }
    table.lines { width: 100%; border-collapse: collapse; }
    table.lines th { text-align: left; font-weight: 500; color: var(--bf-muted); font-size: 13px; padding: 6px; border-bottom: 1px solid var(--bf-border); }
    table.lines td { padding: 4px 6px; border-bottom: 1px solid var(--bf-divider); }
    .cell { width: 100px; padding: 6px; border: 1px solid var(--bf-border); border-radius: 6px; font: inherit; }
    h2 { margin: 0; }
    @media (max-width: 900px) { .layout { grid-template-columns: 1fr; } }
  `]
})
export class StocktakesComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  readonly list = signal<Stocktake[]>([]);
  readonly current = signal<Stocktake | null>(null);
  readonly warehouses = signal<Warehouse[]>([]);
  warehouseId: number | null = null;
  counts: Record<number, number | null> = {};

  ngOnInit(): void {
    this.api.get<Warehouse[]>('/warehouses').subscribe(w => { this.warehouses.set(w); this.warehouseId = w[0]?.id ?? null; });
    this.loadList();
  }

  loadList(): void {
    this.api.get<Stocktake[]>('/stocktakes').subscribe(l => this.list.set(l));
  }

  open(id: number): void {
    this.api.get<Stocktake>(`/stocktakes/${id}`).subscribe(s => this.show(s));
  }

  private show(s: Stocktake): void {
    this.current.set(s);
    this.counts = {};
    s.lines.forEach(l => (this.counts[l.id] = l.actualQty ?? null));
  }

  diff(lineId: number, expected: number, actual?: number): number | null {
    const a = this.current()?.status === 'DRAFT' ? this.counts[lineId] : actual;
    if (a === null || a === undefined || (a as unknown) === '') {
      return null;
    }
    const d = Number(a) - Number(expected);
    return d === 0 ? null : d;
  }

  create(): void {
    this.api.post<Stocktake>('/stocktakes', { warehouseId: this.warehouseId }).subscribe({
      next: s => { this.show(s); this.loadList(); }, error: this.api.fail
    });
  }

  saveCounts(then?: () => void): void {
    const st = this.current()!;
    const lines = Object.entries(this.counts)
      .filter(([, v]) => v !== null && v !== undefined && (v as unknown) !== '')
      .map(([k, v]) => ({ lineId: Number(k), actualQty: Number(v) }));
    if (!lines.length) {
      then ? then() : this.api.ok('Нет введённых значений');
      return;
    }
    this.api.put<Stocktake>(`/stocktakes/${st.id}/count`, { lines }).subscribe({
      next: s => { this.show(s); then ? then() : this.api.ok('Фактические остатки сохранены'); }, error: this.api.fail
    });
  }

  complete(): void {
    this.saveCounts(() => this.api.post<Stocktake>(`/stocktakes/${this.current()!.id}/complete`).subscribe({
      next: s => { this.show(s); this.loadList(); this.api.ok('Инвентаризация проведена'); }, error: this.api.fail
    }));
  }

  cancel(): void {
    this.api.post<Stocktake>(`/stocktakes/${this.current()!.id}/cancel`).subscribe({
      next: () => { this.current.set(null); this.loadList(); }, error: this.api.fail
    });
  }
}
