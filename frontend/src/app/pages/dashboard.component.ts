import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { Dashboard, KpiValue } from '../core/models';
import { DEAL_STAGE, ORDER_STATUS } from '../core/labels';
import { BarChartComponent, HBarListComponent, LineChartComponent } from '../shared/charts';
import { SHARED_PIPES } from '../shared/pipes';
import { PreferencesService } from '../core/preferences';

@Component({
    selector: 'app-dashboard',
    imports: [RouterLink, MatIconModule, MatButtonModule, MatButtonToggleModule, MatProgressBarModule,
        BarChartComponent, LineChartComponent, HBarListComponent, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Добрый день' | t }}, {{ firstName() }}</h1>
        <mat-button-toggle-group [value]="days()" (change)="setDays($event.value)" aria-label="Период">
          <mat-button-toggle [value]="7">{{ '7 дней' | t }}</mat-button-toggle>
          <mat-button-toggle [value]="30">{{ '30 дней' | t }}</mat-button-toggle>
          <mat-button-toggle [value]="90">{{ '90 дней' | t }}</mat-button-toggle>
        </mat-button-toggle-group>
        <button mat-icon-button (click)="load()" aria-label="Обновить"><mat-icon>refresh</mat-icon></button>
      </div>
      @if (loading()) { <mat-progress-bar mode="indeterminate" /> }

      @if (data(); as d) {
        @if (d.openTasks > 0) {
          <a class="tasks-banner" routerLink="/tasks">
            <mat-icon>assignment_late</mat-icon>
            {{ 'Задач на согласовании' | t }}: {{ d.openTasks }} — {{ 'перейти' | t }}
          </a>
        }

        <div class="grid grid-4 kpis">
          @for (k of d.kpis; track k.definition.code) {
            <div class="card kpi" [class]="'kpi ' + k.status.toLowerCase()">
              <div class="kpi-name">{{ k.definition.name }}</div>
              <div class="kpi-value">{{ format(k) }}</div>
              <div class="kpi-meta">
                @if (k.changePct !== null && k.changePct !== undefined) {
                  <span [class]="trendClass(k)">
                    <mat-icon inline>{{ k.changePct >= 0 ? 'trending_up' : 'trending_down' }}</mat-icon>
                    {{ k.changePct > 0 ? '+' : '' }}{{ k.changePct }}%
                  </span>
                  <span class="muted">{{ 'к пред. периоду' | t }}</span>
                }
              </div>
              @if (k.definition.target !== null && k.definition.target !== undefined) {
                <div class="target">
                  <div class="bar"><div [style.width.%]="min100(k.targetProgressPct)"></div></div>
                  <span class="muted small">{{ 'цель' | t }}: {{ k.definition.target | num }} {{ k.definition.unit }}</span>
                </div>
              }
              <div class="muted small period">{{ k.periodLabel }}</div>
            </div>
          }
        </div>

        <div class="grid grid-2 charts">
          <div class="card">
            <h2>{{ 'Выручка по дням, ₸' | t }}</h2>
            <app-line-chart [data]="salesPoints()" />
          </div>
          <div class="card">
            <h2>{{ 'Количество заказов по дням' | t }}</h2>
            <app-bar-chart [data]="orderPoints()" color="#2e8b57" />
          </div>
          <div class="card">
            <h2>{{ 'Топ-5 товаров по выручке' | t }}</h2>
            <app-hbar-list [data]="topPoints()" suffix=" ₸" />
          </div>
          <div class="card">
            <h2>{{ 'Воронка продаж' | t }}</h2>
            <app-hbar-list [data]="funnelPoints()" color="#7b5cc4" suffix=" ₸" />
          </div>
          <div class="card">
            <h2>{{ 'Заказы по статусам' | t }}</h2>
            <app-hbar-list [data]="statusPoints()" color="#c77c00" />
          </div>
          <div class="card">
            <h2>{{ 'Товары ниже минимального остатка' | t }}</h2>
            @for (s of d.lowStock; track s.sku) {
              <div class="low">
                <span class="mono small">{{ s.sku }}</span>
                <span class="lname">{{ s.name }}</span>
                <span class="chip bad">{{ s.available | num }} / {{ s.min_stock | num }} {{ s.unit }}</span>
              </div>
            } @empty { <div class="muted">{{ 'Все остатки в норме' | t }}</div> }
          </div>
        </div>
      }
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .kpis { margin-bottom: 16px; }
    .kpi { border-left: 4px solid var(--bf-border-strong); }
    .kpi.good { border-left-color: var(--bf-good); }
    .kpi.warn { border-left-color: var(--bf-warn); }
    .kpi.bad { border-left-color: var(--bf-bad); }
    .kpi-name { color: var(--bf-muted); font-size: 13px; }
    .kpi-value { font-size: 24px; font-weight: 500; margin: 6px 0; font-variant-numeric: tabular-nums; }
    .kpi-meta { display: flex; gap: 6px; align-items: center; font-size: 12px; min-height: 18px; }
    .up { color: var(--bf-good); } .down { color: var(--bf-bad); }
    .target { margin-top: 8px; }
    .target .bar { height: 6px; background: var(--bf-subtle); border-radius: 3px; margin-bottom: 4px; }
    .target .bar div { height: 6px; background: var(--bf-primary); border-radius: 3px; }
    .period { margin-top: 4px; }
    .low { display: flex; gap: 8px; align-items: center; padding: 6px 0; border-bottom: 1px solid var(--bf-divider); }
    .lname { flex: 1; }
    .tasks-banner { display: flex; gap: 8px; align-items: center; background: var(--bf-warn-soft); color: var(--bf-warn-text); padding: 10px 14px;
      border-radius: 8px; margin-bottom: 16px; text-decoration: none; }
  `]
})
export class DashboardComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly auth = inject(AuthService);
  private readonly prefs = inject(PreferencesService);
  readonly data = signal<Dashboard | null>(null);
  readonly loading = signal(false);
  readonly days = signal(30);

  readonly firstName = computed(() => {
    const parts = (this.auth.user()?.fullName ?? '').split(' ');
    return parts.length > 1 ? parts[1] : parts[0];
  });
  readonly salesPoints = computed(() => (this.data()?.salesByDay ?? []).map(s => ({ label: this.day(s.day), value: Number(s.revenue) })));
  readonly orderPoints = computed(() => (this.data()?.salesByDay ?? []).map(s => ({ label: this.day(s.day), value: Number(s.orders) })));
  readonly topPoints = computed(() => (this.data()?.topProducts ?? []).map(p => ({ label: p.name, value: Number(p.revenue) })));
  readonly funnelPoints = computed(() => ['NEW', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'WON', 'LOST']
    .map(stage => {
      const f = (this.data()?.funnel ?? []).find(x => x.stage === stage);
      return { label: `${this.prefs.t(DEAL_STAGE[stage])} (${f?.count ?? 0})`, value: Number(f?.amount ?? 0) };
    }));
  readonly statusPoints = computed(() => (this.data()?.ordersByStatus ?? [])
    .map(s => ({ label: this.prefs.t(ORDER_STATUS[s.status] ?? s.status), value: Number(s.count) })));

  ngOnInit(): void {
    this.load();
  }

  setDays(d: number): void {
    this.days.set(d);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.get<Dashboard>('/dashboard', { days: this.days() }).subscribe({
      next: d => { this.data.set(d); this.loading.set(false); },
      error: e => { this.loading.set(false); this.api.fail(e); }
    });
  }

  format(k: KpiValue): string {
    const v = Number(k.value);
    const unit = k.definition.unit ?? '';
    const digits = unit === '%' || unit === 'ч' ? 1 : 0;
    return new Intl.NumberFormat('ru-RU', { maximumFractionDigits: digits }).format(v) + (unit ? ' ' + unit : '');
  }

  trendClass(k: KpiValue): string {
    const positive = (k.changePct ?? 0) >= 0;
    return positive === k.definition.higherIsBetter ? 'up' : 'down';
  }

  min100(v: number | null | undefined): number {
    return Math.max(0, Math.min(100, Number(v ?? 0)));
  }

  private day(iso: string): string {
    const d = new Date(iso);
    return `${String(d.getDate()).padStart(2, '0')}.${String(d.getMonth() + 1).padStart(2, '0')}`;
  }
}
