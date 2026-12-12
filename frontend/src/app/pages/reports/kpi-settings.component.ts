import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { ApiService } from '../../core/api.service';
import { KpiDefinition } from '../../core/models';
import { TranslatePipe } from '../../core/preferences';

interface Metric { code: string; name: string; snapshot: boolean; }

/**
 * Адаптивная система KPI: пользователь выбирает метрики из библиотеки, задаёт период, цель
 * и направление «лучше/хуже», формируя дашборд под свою бизнес-модель.
 */
@Component({
    selector: 'app-kpi-settings',
    imports: [TranslatePipe, FormsModule, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatSlideToggleModule],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Настройка KPI' | t }}</h1>
        <button mat-flat-button color="primary" (click)="add()"><mat-icon>add</mat-icon> {{ 'Показатель' | t }}</button>
      </div>
      @for (k of items(); track $index) {
        <div class="card kpi">
          <mat-form-field class="name"><mat-label>{{ 'Название' | t }}</mat-label><input matInput [(ngModel)]="k.name" /></mat-form-field>
          <mat-form-field class="code"><mat-label>{{ 'Код' | t }}</mat-label><input matInput [(ngModel)]="k.code" /></mat-form-field>
          <mat-form-field class="metric">
            <mat-label>{{ 'Метрика' | t }}</mat-label>
            <mat-select [(ngModel)]="k.metric">
              @for (m of metrics(); track m.code) { <mat-option [value]="m.code">{{ m.name }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <mat-form-field class="period">
            <mat-label>{{ 'Период' | t }}</mat-label>
            <mat-select [(ngModel)]="k.period">
              <mat-option value="DAY">{{ 'День' | t }}</mat-option><mat-option value="WEEK">{{ 'Неделя' | t }}</mat-option>
              <mat-option value="MONTH">{{ 'Месяц' | t }}</mat-option><mat-option value="QUARTER">{{ 'Квартал' | t }}</mat-option><mat-option value="YEAR">{{ 'Год' | t }}</mat-option>
            </mat-select>
          </mat-form-field>
          <mat-form-field class="target"><mat-label>{{ 'Цель' | t }}</mat-label><input matInput type="number" [(ngModel)]="k.target" /></mat-form-field>
          <mat-form-field class="unit"><mat-label>{{ 'Ед.' | t }}</mat-label><input matInput [(ngModel)]="k.unit" /></mat-form-field>
          <mat-form-field class="order"><mat-label>{{ 'Порядок' | t }}</mat-label><input matInput type="number" [(ngModel)]="k.sortOrder" /></mat-form-field>
          <mat-slide-toggle [(ngModel)]="k.higherIsBetter">{{ 'Больше — лучше' | t }}</mat-slide-toggle>
          <mat-slide-toggle [(ngModel)]="k.active">{{ 'На дашборде' | t }}</mat-slide-toggle>
          <span class="spacer"></span>
          <button mat-icon-button (click)="save(k)" aria-label="Сохранить"><mat-icon>save</mat-icon></button>
          @if (k.id) { <button mat-icon-button color="warn" (click)="remove(k)" aria-label="Удалить"><mat-icon>delete</mat-icon></button> }
        </div>
      }
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .kpi { display: flex; flex-wrap: wrap; gap: 0 10px; align-items: center; margin-bottom: 10px; padding-bottom: 4px; }
    .name { width: 260px; } .code { width: 150px; } .metric { width: 280px; } .period { width: 120px; }
    .target { width: 140px; } .unit { width: 70px; } .order { width: 90px; }
  `]
})
export class KpiSettingsComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly items = signal<KpiDefinition[]>([]);
  readonly metrics = signal<Metric[]>([]);

  ngOnInit(): void {
    this.api.get<Metric[]>('/kpi/metrics').subscribe(m => this.metrics.set(m));
    this.load();
  }

  load(): void {
    this.api.get<KpiDefinition[]>('/kpi').subscribe({ next: k => this.items.set(k), error: this.api.fail });
  }

  add(): void {
    this.items.update(list => [...list, { code: 'KPI_' + (list.length + 1), name: 'Новый показатель', metric: 'REVENUE',
      period: 'MONTH', target: null, unit: '₸', higherIsBetter: true, active: true, sortOrder: list.length + 1 }]);
  }

  save(k: KpiDefinition): void {
    const req = k.id ? this.api.put<KpiDefinition>(`/kpi/${k.id}`, k) : this.api.post<KpiDefinition>('/kpi', k);
    req.subscribe({ next: () => { this.api.ok('Показатель сохранён'); this.load(); }, error: this.api.fail });
  }

  remove(k: KpiDefinition): void {
    this.api.delete(`/kpi/${k.id}`).subscribe({ next: () => this.load(), error: this.api.fail });
  }
}
