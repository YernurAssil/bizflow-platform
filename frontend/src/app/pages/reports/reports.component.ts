import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { ReportInfo, Warehouse } from '../../core/models';
import { TranslatePipe } from '../../core/preferences';

interface TemplateInfo { code: string; name: string; custom: boolean; uploadedBy?: string; uploadedAt?: string; }

/**
 * Каталог отчётов. Аналитические отчёты формируются в PDF или Excel за выбранный период;
 * печатные формы (счёт, накладная) настраиваются загрузкой собственных шаблонов JasperReports.
 */
@Component({
    selector: 'app-reports',
    imports: [TranslatePipe, FormsModule, DatePipe, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatSelectModule],
    template: `
    <div class="page">
      <div class="page-header"><h1>{{ 'Отчёты' | t }}</h1></div>
      <div class="card params">
        <mat-form-field><mat-label>{{ 'Период с' | t }}</mat-label><input matInput type="date" [(ngModel)]="from" /></mat-form-field>
        <mat-form-field><mat-label>{{ 'по' | t }}</mat-label><input matInput type="date" [(ngModel)]="to" /></mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Склад' | t }}</mat-label>
          <mat-select [(ngModel)]="warehouseId">
            <mat-option [value]="null">{{ 'Все склады' | t }}</mat-option>
            @for (w of warehouses(); track w.id) { <mat-option [value]="w.id">{{ w.name }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <div class="quick">
          <button mat-button (click)="preset('month')">{{ 'Текущий месяц' | t }}</button>
          <button mat-button (click)="preset('prev')">{{ 'Прошлый месяц' | t }}</button>
          <button mat-button (click)="preset('quarter')">{{ 'Квартал' | t }}</button>
          <button mat-button (click)="preset('year')">{{ 'Год' | t }}</button>
        </div>
      </div>

      <div class="grid grid-3">
        @for (r of analytic(); track r.code) {
          <div class="card rep">
            <mat-icon class="ic">{{ icon(r.code) }}</mat-icon>
            <b>{{ r.name }}</b>
            <p class="muted small">{{ r.description }}</p>
            <div class="row">
              <span class="muted small">{{ paramsText(r) }}</span>
              <span class="spacer"></span>
              @for (f of r.formats; track f) {
                <button mat-stroked-button (click)="run(r, f)"><mat-icon>{{ f === 'pdf' ? 'picture_as_pdf' : 'table_view' }}</mat-icon> {{ f.toUpperCase() }}</button>
              }
            </div>
          </div>
        }
      </div>

      @if (auth.has('REPORT_ADMIN')) {
        <div class="card tpl">
          <h2>{{ 'Шаблоны печатных форм (JasperReports)' | t }}</h2>
          <p class="muted small">{{ 'Скачайте шаблон .jrxml, измените оформление в Jaspersoft Studio (логотип, реквизиты, порядок колонок) и загрузите обратно. Шаблон проверяется компиляцией перед сохранением.' | t }}</p>
          @for (t of templates(); track t.code) {
            <div class="row line">
              <b class="grow">{{ t.name }}</b>
              @if (t.custom) {
                <span class="chip info">пользовательский · {{ t.uploadedBy }} {{ t.uploadedAt | date: 'dd.MM.yyyy' }}</span>
                <button mat-button (click)="reset(t.code)">{{ 'Вернуть стандартный' | t }}</button>
              } @else { <span class="chip">{{ 'стандартный' | t }}</span> }
              <button mat-stroked-button (click)="api.download('/reports/templates/' + t.code + '/download')"><mat-icon>download</mat-icon> {{ 'Скачать' | t }}</button>
              <label class="upload mat-mdc-button">
                <input type="file" accept=".jrxml" hidden (change)="upload(t.code, $event)" />
                <mat-icon>upload</mat-icon> {{ 'Загрузить' | t }}
              </label>
            </div>
          }
        </div>
      }
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .params { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; margin-bottom: 16px; }
    .quick { display: flex; gap: 4px; flex-wrap: wrap; }
    .rep { display: flex; flex-direction: column; gap: 6px; }
    .rep .ic { color: var(--bf-primary); }
    .tpl { margin-top: 16px; }
    .line { padding: 8px 0; border-bottom: 1px solid var(--bf-divider); } .grow { flex: 1; }
    .upload { display: inline-flex; align-items: center; gap: 4px; cursor: pointer; padding: 6px 12px; border: 1px solid var(--bf-border); border-radius: 18px; }
  `]
})
export class ReportsComponent implements OnInit {
  readonly api = inject(ApiService);
  readonly auth = inject(AuthService);
  readonly analytic = signal<ReportInfo[]>([]);
  readonly warehouses = signal<Warehouse[]>([]);
  readonly templates = signal<TemplateInfo[]>([]);
  from = '';
  to = '';
  warehouseId: number | null = null;

  ngOnInit(): void {
    this.preset('month');
    this.api.get<ReportInfo[]>('/reports').subscribe(r => this.analytic.set(r.filter(x => x.code !== 'invoice' && x.code !== 'waybill')));
    this.api.get<Warehouse[]>('/warehouses').subscribe(w => this.warehouses.set(w));
    if (this.auth.has('REPORT_ADMIN')) {
      this.loadTemplates();
    }
  }

  loadTemplates(): void {
    this.api.get<TemplateInfo[]>('/reports/templates').subscribe(t => this.templates.set(t));
  }

  preset(kind: 'month' | 'prev' | 'quarter' | 'year'): void {
    const now = new Date();
    let start: Date;
    let end = now;
    switch (kind) {
      case 'month': start = new Date(now.getFullYear(), now.getMonth(), 1); break;
      case 'prev': start = new Date(now.getFullYear(), now.getMonth() - 1, 1); end = new Date(now.getFullYear(), now.getMonth(), 0); break;
      case 'quarter': start = new Date(now.getFullYear(), Math.floor(now.getMonth() / 3) * 3, 1); break;
      default: start = new Date(now.getFullYear(), 0, 1);
    }
    this.from = this.iso(start);
    this.to = this.iso(end);
  }

  icon(code: string): string {
    return ({ 'stock-balance': 'inventory', 'stock-turnover': 'sync_alt', 'sales-by-product': 'trending_up',
      'orders-register': 'list_alt', receivables: 'account_balance_wallet', pnl: 'query_stats' } as Record<string, string>)[code] ?? 'summarize';
  }

  paramsText(r: ReportInfo): string {
    if (r.params.includes('from')) { return `${this.from} — ${this.to}`; }
    return r.params.includes('warehouseId') ? 'на текущую дату' : 'текущее состояние';
  }

  run(r: ReportInfo, format: string): void {
    this.api.download('/reports/' + r.code, { from: this.from, to: this.to, warehouseId: this.warehouseId, format });
  }

  upload(code: string, ev: Event): void {
    const file = (ev.target as HTMLInputElement).files?.[0];
    if (file) {
      this.api.upload<TemplateInfo[]>(`/reports/templates/${code}`, file).subscribe({
        next: t => { this.templates.set(t); this.api.ok('Шаблон загружен и проверен'); }, error: this.api.fail
      });
    }
    (ev.target as HTMLInputElement).value = '';
  }

  reset(code: string): void {
    this.api.delete<TemplateInfo[]>(`/reports/templates/${code}`).subscribe(t => this.templates.set(t));
  }

  private iso(d: Date): string {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  }
}
