import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ApiService } from '../../core/api.service';
import { Page, ProcessInstance } from '../../core/models';
import { INSTANCE_STATUS } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';

@Component({
    selector: 'app-instances',
    imports: [FormsModule, DatePipe, MatTableModule, MatPaginatorModule, MatFormFieldModule, MatSelectModule, MatButtonModule,
        MatIconModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Мониторинг бизнес-процессов' | t }}</h1>
        <mat-form-field class="flt">
          <mat-label>{{ 'Статус' | t }}</mat-label>
          <mat-select [(ngModel)]="status" (selectionChange)="page = 0; load()">
            <mat-option [value]="null">{{ 'Все' | t }}</mat-option>
            @for (s of statuses; track s[0]) { <mat-option [value]="s[0]">{{ s[1] }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <button mat-icon-button (click)="load()" aria-label="Обновить"><mat-icon>refresh</mat-icon></button>
      </div>
      <div class="card">
        <table mat-table [dataSource]="rows()" class="data">
          <ng-container matColumnDef="id"><th mat-header-cell *matHeaderCellDef>#</th>
            <td mat-cell *matCellDef="let i" class="mono">{{ i.id }}</td></ng-container>
          <ng-container matColumnDef="process"><th mat-header-cell *matHeaderCellDef>{{ 'Процесс' | t }}</th>
            <td mat-cell *matCellDef="let i">{{ i.definitionName }} <span class="muted small">ред. {{ i.definitionRevision }}</span></td></ng-container>
          <ng-container matColumnDef="key"><th mat-header-cell *matHeaderCellDef>{{ 'Объект' | t }}</th>
            <td mat-cell *matCellDef="let i" class="mono">{{ i.businessKey }}</td></ng-container>
          <ng-container matColumnDef="started"><th mat-header-cell *matHeaderCellDef>{{ 'Запущен' | t }}</th>
            <td mat-cell *matCellDef="let i">{{ i.startedAt | date: 'dd.MM.yyyy HH:mm:ss' }}</td></ng-container>
          <ng-container matColumnDef="duration"><th mat-header-cell *matHeaderCellDef>{{ 'Длительность' | t }}</th>
            <td mat-cell *matCellDef="let i">{{ duration(i) }}</td></ng-container>
          <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>{{ 'Статус' | t }}</th>
            <td mat-cell *matCellDef="let i"><span class="chip" [class]="'chip ' + (i.status | statusClass)">{{ i.status | label: INSTANCE_STATUS }}</span>
              @if (i.error) { <div class="small err">{{ i.error }}</div> }</td></ng-container>
          <tr mat-header-row *matHeaderRowDef="cols"></tr>
          <tr mat-row *matRowDef="let row; columns: cols" (click)="router.navigate(['/process-instances', row.id])"></tr>
        </table>
        @if (!rows().length) { <div class="empty">{{ 'Экземпляров процессов пока нет' | t }}</div> }
        <mat-paginator [length]="total()" [pageSize]="30" (page)="onPage($event)" />
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`.flt { width: 200px; } .err { color: var(--bf-bad); max-width: 380px; }`]
})
export class InstancesComponent implements OnInit {
  readonly router = inject(Router);
  private readonly api = inject(ApiService);
  readonly INSTANCE_STATUS = INSTANCE_STATUS;
  readonly statuses = Object.entries(INSTANCE_STATUS);
  readonly cols = ['id', 'process', 'key', 'started', 'duration', 'status'];
  readonly rows = signal<ProcessInstance[]>([]);
  readonly total = signal(0);
  status: string | null = null;
  page = 0;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<Page<ProcessInstance>>('/process-instances', { status: this.status, page: this.page, size: 30 })
      .subscribe({ next: p => { this.rows.set(p.content); this.total.set(p.totalElements); }, error: this.api.fail });
  }

  onPage(e: PageEvent): void {
    this.page = e.pageIndex;
    this.load();
  }

  duration(i: ProcessInstance): string {
    const end = i.finishedAt ? new Date(i.finishedAt).getTime() : Date.now();
    const sec = Math.max(0, Math.round((end - new Date(i.startedAt).getTime()) / 1000));
    if (sec < 60) { return sec + ' с'; }
    if (sec < 3600) { return Math.round(sec / 60) + ' мин'; }
    if (sec < 86400) { return (sec / 3600).toFixed(1) + ' ч'; }
    return (sec / 86400).toFixed(1) + ' дн';
  }
}
