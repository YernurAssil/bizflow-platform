import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ApiService } from '../../core/api.service';
import { RoiInput, RoiResult } from '../../core/models';
import { LineChartComponent } from '../../shared/charts';
import { SHARED_PIPES } from '../../shared/pipes';

interface Field { key: keyof RoiInput; label: string; hint?: string; }

/** Модель оценки экономической эффективности внедрения системы: ROI, срок окупаемости, NPV. */
@Component({
    selector: 'app-roi',
    imports: [FormsModule, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, LineChartComponent, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Калькулятор эффективности внедрения (ROI)' | t }}</h1>
        <button mat-stroked-button (click)="loadBaseline()"><mat-icon>cloud_download</mat-icon> {{ 'Данные из системы' | t }}</button>
        <button mat-flat-button color="primary" (click)="calc()"><mat-icon>calculate</mat-icon> {{ 'Рассчитать' | t }}</button>
      </div>
      <div class="grid grid-2">
        <div class="card">
          @for (g of groups; track g.title) {
            <h2>{{ g.title | t }}</h2>
            <div class="form-grid">
              @for (f of g.fields; track f.key) {
                <mat-form-field>
                  <mat-label>{{ f.label | t }}</mat-label>
                  <input matInput type="number" min="0" [(ngModel)]="input[f.key]" />
                  @if (f.hint) { <mat-hint>{{ f.hint | t }}</mat-hint> }
                </mat-form-field>
              }
            </div>
          }
        </div>
        <div>
          @if (result(); as r) {
            <div class="grid grid-2 big">
              <div class="card"><div class="muted">{{ 'ROI за {n} мес.' | t: input.horizonMonths }}</div><div class="v" [class.neg]="(r.roiPct ?? 0) < 0">{{ r.roiPct ?? '—' }}%</div></div>
              <div class="card"><div class="muted">{{ 'Срок окупаемости' | t }}</div><div class="v">{{ r.paybackMonths !== null ? ('{n} мес.' | t: r.paybackMonths) : ('не окупается' | t) }}</div></div>
              <div class="card"><div class="muted">{{ 'NPV (ставка {n}%)' | t: input.discountRateAnnual }}</div><div class="v" [class.neg]="r.npv < 0">{{ r.npv | money }}</div></div>
              <div class="card"><div class="muted">{{ 'Чистый эффект' | t }}</div><div class="v" [class.neg]="r.netGain < 0">{{ r.netGain | money }}</div></div>
            </div>
            <div class="card res">
              <h2>{{ 'Ежемесячный эффект' | t }}</h2>
              <div class="line"><span>{{ 'Экономия рабочего времени' | t }}</span><b>{{ r.laborSavings | money }}</b></div>
              <div class="line"><span>{{ 'Снижение потерь от учётных ошибок' | t }}</span><b>{{ r.errorSavings | money }}</b></div>
              <div class="line"><span>{{ 'Снижение затрат на хранение запасов' | t }}</span><b>{{ r.inventorySavings | money }}</b></div>
              <div class="line total"><span>{{ 'Итого эффект в месяц' | t }}</span><b>{{ r.monthlyBenefit | money }}</b></div>
              <div class="line"><span>{{ 'Чистый эффект в месяц (за вычетом поддержки)' | t }}</span><b>{{ r.monthlyNetBenefit | money }}</b></div>
              <div class="line"><span>{{ 'Совокупные затраты / эффект за период' | t }}</span><b>{{ r.totalCost | money }} / {{ r.totalBenefit | money }}</b></div>
            </div>
            <div class="card res">
              <h2>{{ 'Накопленный денежный поток, ₸' | t }}</h2>
              <app-line-chart [data]="flow()" color="#2e7d32" />
            </div>
          } @else {
            <div class="card empty">{{ 'Заполните параметры и нажмите «Рассчитать»' | t }}</div>
          }
          <div class="card res formula small muted">
            <b>{{ 'Модель:' | t }}</b> Эффект = N·ΔT·Cч + R·L·k + Z·r·h/12; ROI = (ΣЭффект − ΣЗатраты)/ΣЗатраты·100%;
            окупаемость = I/(Э − S); NPV = −I + Σ(Э − S)/(1 + i/12)^t.
          </div>
        </div>
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    h2 { margin-top: 8px; }
    .big .v { font-size: 24px; font-weight: 500; margin-top: 4px; color: var(--bf-good); } .big .v.neg { color: var(--bf-bad); }
    .res { margin-top: 16px; }
    .line { display: flex; justify-content: space-between; padding: 6px 0; border-bottom: 1px solid var(--bf-divider); }
    .line.total { font-size: 16px; }
    .formula { line-height: 1.5; }
  `]
})
export class RoiComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly result = signal<RoiResult | null>(null);
  readonly flow = computed(() => (this.result()?.cashFlow ?? []).map(p => ({ label: String(p.month), value: Number(p.cumulativeCashFlow) })));

  input: RoiInput = {
    implementationCost: 1_500_000, monthlyCost: 50_000, employees: 5, hoursSavedPerEmployee: 20, hourlyCost: 2_500,
    monthlyRevenue: 10_000_000, errorLossPct: 2, errorReductionPct: 50, inventoryValue: 12_000_000, inventoryReductionPct: 15,
    holdingCostPctAnnual: 20, horizonMonths: 24, discountRateAnnual: 14
  };

  readonly groups: { title: string; fields: Field[] }[] = [
    { title: 'Затраты на систему', fields: [
      { key: 'implementationCost', label: 'Единовременные затраты, ₸', hint: 'внедрение, настройка, обучение' },
      { key: 'monthlyCost', label: 'Ежемесячные затраты, ₸', hint: 'хостинг, поддержка, подписка' }] },
    { title: 'Экономия рабочего времени', fields: [
      { key: 'employees', label: 'Число сотрудников' },
      { key: 'hoursSavedPerEmployee', label: 'Сэкономлено часов в месяц на сотрудника' },
      { key: 'hourlyCost', label: 'Стоимость часа работы, ₸', hint: 'ФОТ с налогами / рабочие часы' }] },
    { title: 'Качество учёта', fields: [
      { key: 'monthlyRevenue', label: 'Выручка в месяц, ₸' },
      { key: 'errorLossPct', label: 'Потери от учётных ошибок, % выручки' },
      { key: 'errorReductionPct', label: 'Снижение ошибок после внедрения, %' }] },
    { title: 'Управление запасами', fields: [
      { key: 'inventoryValue', label: 'Стоимость запасов, ₸' },
      { key: 'inventoryReductionPct', label: 'Сокращение запасов, %' },
      { key: 'holdingCostPctAnnual', label: 'Затраты на хранение, % годовых' }] },
    { title: 'Параметры расчёта', fields: [
      { key: 'horizonMonths', label: 'Горизонт, месяцев' },
      { key: 'discountRateAnnual', label: 'Ставка дисконтирования, % годовых' }] }
  ];

  ngOnInit(): void {
    this.calc();
  }

  loadBaseline(): void {
    this.api.get<{ monthlyRevenue: number; inventoryValue: number; employees: number }>('/roi/baseline').subscribe({
      next: b => {
        this.input = { ...this.input, monthlyRevenue: Math.round(Number(b.monthlyRevenue)) || this.input.monthlyRevenue,
          inventoryValue: Math.round(Number(b.inventoryValue)) || this.input.inventoryValue, employees: Number(b.employees) || this.input.employees };
        this.api.ok('Подставлены фактические данные за последние 30 дней');
        this.calc();
      },
      error: this.api.fail
    });
  }

  calc(): void {
    this.api.post<RoiResult>('/roi/calculate', this.input).subscribe({ next: r => this.result.set(r), error: this.api.fail });
  }
}
