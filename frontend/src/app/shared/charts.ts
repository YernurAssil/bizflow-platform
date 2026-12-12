import { Component, computed, input, ChangeDetectionStrategy } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { TranslatePipe } from '../core/preferences';

export interface ChartPoint { label: string; value: number; }

/**
 * Лёгкие SVG-диаграммы без сторонних библиотек: столбчатая, линейная и горизонтальная.
 * Масштабируются по ширине контейнера (viewBox), подписи — с сокращением тысяч/миллионов.
 */
function compact(v: number): string {
  const a = Math.abs(v);
  // язык интерфейса задаётся атрибутом lang у <html> (см. PreferencesService)
  const kk = typeof document !== 'undefined' && document.documentElement.lang === 'kk';
  if (a >= 1e9) { return (v / 1e9).toFixed(1).replace('.0', '') + ' млрд'; }
  if (a >= 1e6) { return (v / 1e6).toFixed(1).replace('.0', '') + ' млн'; }
  if (a >= 1e3) { return (v / 1e3).toFixed(0) + (kk ? ' мың' : ' тыс'); }
  return String(Math.round(v));
}

function niceMax(v: number): number {
  if (v <= 0) { return 1; }
  const p = Math.pow(10, Math.floor(Math.log10(v)));
  const n = v / p;
  return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10) * p;
}

@Component({
  selector: 'app-bar-chart',
  standalone: true,
  template: `
    <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" class="chart" role="img" [attr.aria-label]="title()">
      @for (t of ticks(); track t) {
        <line [attr.x1]="L" [attr.x2]="W - 8" [attr.y1]="y(t)" [attr.y2]="y(t)" class="grid" />
        <text [attr.x]="L - 6" [attr.y]="y(t) + 4" class="axis" text-anchor="end">{{ fmt(t) }}</text>
      }
      @for (p of data(); track $index; let i = $index) {
        <rect [attr.x]="L + i * step() + step() * 0.15" [attr.y]="y(p.value)" [attr.width]="step() * 0.7"
              [attr.height]="Math.max(0, y(0) - y(p.value))" [attr.fill]="color()" rx="2">
          <title>{{ p.label }}: {{ fmt(p.value) }}</title>
        </rect>
        @if (showLabel(i)) {
          <text [attr.x]="L + i * step() + step() / 2" [attr.y]="H - 6" class="axis" text-anchor="middle">{{ p.label }}</text>
        }
      }
    </svg>`,
  changeDetection: ChangeDetectionStrategy.Eager,
  styles: [`.chart{width:100%;height:auto;display:block}.grid{stroke:var(--bf-grid)}.axis{font-size:10px;fill:var(--bf-muted)}`]
})
export class BarChartComponent {
  readonly data = input<ChartPoint[]>([]);
  readonly color = input('#1f5fae');
  readonly title = input('');
  readonly W = 640; readonly H = 220; readonly L = 52; readonly B = 22; readonly T = 10;
  readonly Math = Math;
  readonly max = computed(() => niceMax(Math.max(0, ...this.data().map(p => p.value))));
  readonly ticks = computed(() => [0, 0.25, 0.5, 0.75, 1].map(k => k * this.max()));
  readonly step = computed(() => (this.W - this.L - 8) / Math.max(1, this.data().length));
  y(v: number): number { return this.T + (this.H - this.T - this.B) * (1 - v / this.max()); }
  fmt(v: number): string { return compact(v); }
  showLabel(i: number): boolean { const n = this.data().length; return n <= 12 || i % Math.ceil(n / 10) === 0; }
}

@Component({
  selector: 'app-line-chart',
  standalone: true,
  template: `
    <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" class="chart" role="img">
      @for (t of ticks(); track t) {
        <line [attr.x1]="L" [attr.x2]="W - 8" [attr.y1]="y(t)" [attr.y2]="y(t)" class="grid" />
        <text [attr.x]="L - 6" [attr.y]="y(t) + 4" class="axis" text-anchor="end">{{ fmt(t) }}</text>
      }
      @if (zeroVisible()) {
        <line [attr.x1]="L" [attr.x2]="W - 8" [attr.y1]="y(0)" [attr.y2]="y(0)" class="zero" />
      }
      <path [attr.d]="area()" [attr.fill]="color()" fill-opacity="0.12" />
      <path [attr.d]="line()" [attr.stroke]="color()" fill="none" stroke-width="2" />
      @for (p of data(); track $index; let i = $index) {
        <circle [attr.cx]="x(i)" [attr.cy]="y(p.value)" r="2.5" [attr.fill]="color()"><title>{{ p.label }}: {{ fmt(p.value) }}</title></circle>
        @if (showLabel(i)) {
          <text [attr.x]="x(i)" [attr.y]="H - 6" class="axis" text-anchor="middle">{{ p.label }}</text>
        }
      }
    </svg>`,
  changeDetection: ChangeDetectionStrategy.Eager,
  styles: [`.chart{width:100%;height:auto;display:block}.grid{stroke:var(--bf-grid)}.zero{stroke:var(--bf-axis);stroke-dasharray:4 3}.axis{font-size:10px;fill:var(--bf-muted)}`]
})
export class LineChartComponent {
  readonly data = input<ChartPoint[]>([]);
  readonly color = input('#1f5fae');
  readonly W = 640; readonly H = 220; readonly L = 56; readonly B = 22; readonly T = 10;
  readonly min = computed(() => Math.min(0, ...this.data().map(p => p.value)));
  readonly max = computed(() => niceMax(Math.max(1, ...this.data().map(p => p.value))));
  readonly ticks = computed(() => {
    const lo = this.min(), hi = this.max();
    return [0, 0.25, 0.5, 0.75, 1].map(k => lo + k * (hi - lo));
  });
  readonly zeroVisible = computed(() => this.min() < 0);
  x(i: number): number { return this.L + (this.W - this.L - 14) * (this.data().length <= 1 ? 0.5 : i / (this.data().length - 1)); }
  y(v: number): number { return this.T + (this.H - this.T - this.B) * (1 - (v - this.min()) / (this.max() - this.min() || 1)); }
  line(): string { return this.data().map((p, i) => (i ? 'L' : 'M') + this.x(i) + ',' + this.y(p.value)).join(' '); }
  area(): string {
    const d = this.data();
    if (!d.length) { return ''; }
    const base = this.y(Math.max(0, this.min()));
    return this.line() + ` L${this.x(d.length - 1)},${base} L${this.x(0)},${base} Z`;
  }
  fmt(v: number): string { return compact(v); }
  showLabel(i: number): boolean { const n = this.data().length; return n <= 12 || i % Math.ceil(n / 8) === 0 || i === n - 1; }
}

@Component({
    selector: 'app-hbar-list',
    imports: [TranslatePipe, DecimalPipe],
    template: `
    @for (p of data(); track p.label) {
      <div class="row-h">
        <div class="lbl" [title]="p.label">{{ p.label }}</div>
        <div class="bar-wrap"><div class="bar" [style.width.%]="pct(p.value)" [style.background]="color()"></div></div>
        <div class="val">{{ p.value | number: '1.0-0' }}{{ suffix() }}</div>
      </div>
    } @empty { <div class="muted small">{{ 'Нет данных' | t }}</div> }`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`.row-h{display:grid;grid-template-columns:minmax(120px,40%) 1fr auto;gap:8px;align-items:center;margin:6px 0;font-size:13px}
    .lbl{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.bar-wrap{background:var(--bf-subtle);border-radius:4px;height:10px}
    .bar{height:10px;border-radius:4px}.val{font-variant-numeric:tabular-nums;color:var(--bf-text-2);min-width:80px;text-align:right}`]
})
export class HBarListComponent {
  readonly data = input<ChartPoint[]>([]);
  readonly color = input('#1f5fae');
  readonly suffix = input('');
  pct(v: number): number { const m = Math.max(1, ...this.data().map(p => p.value)); return Math.max(2, v / m * 100); }
}
