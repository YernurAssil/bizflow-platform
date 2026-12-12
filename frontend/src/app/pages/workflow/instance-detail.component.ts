import { Component, OnInit, computed, inject, input, signal, ChangeDetectionStrategy } from '@angular/core';
import { DatePipe, JsonPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { InstanceDetails } from '../../core/models';
import { INSTANCE_STATUS, TASK_STATUS } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';
import { ProcessCanvasComponent } from './process-canvas.component';

/** Трассировка экземпляра процесса: пройденный путь на схеме, журнал шагов, задачи, переменные контекста. */
@Component({
    selector: 'app-instance-detail',
    imports: [DatePipe, JsonPipe, RouterLink, MatButtonModule, MatIconModule, ProcessCanvasComponent, ...SHARED_PIPES],
    template: `
    @if (data(); as d) {
      <div class="page">
        <div class="page-header">
          <button mat-icon-button routerLink="/process-instances" aria-label="Назад"><mat-icon>arrow_back</mat-icon></button>
          <h1>{{ d.instance.definitionName }} #{{ d.instance.id }}</h1>
          <span class="chip" [class]="'chip ' + (d.instance.status | statusClass)">{{ d.instance.status | label: INSTANCE_STATUS }}</span>
          @if ((d.instance.status === 'WAITING' || d.instance.status === 'RUNNING') && auth.has('WORKFLOW_ADMIN')) {
            <button mat-stroked-button color="warn" (click)="cancel()">{{ 'Прервать процесс' | t }}</button>
          }
        </div>
        @if (d.instance.error) { <div class="error-box">{{ d.instance.error }}</div> }
        <div class="card canvas-card">
          <app-process-canvas [graph]="d.definition" [highlight]="visited()" [current]="d.instance.status === 'WAITING' ? (d.instance.currentNodeId ?? null) : null" />
        </div>
        <div class="grid grid-2">
          <div class="card">
            <h2>{{ 'Журнал исполнения' | t }}</h2>
            @for (l of d.log; track l.id) {
              <div class="log" [class]="'log ' + l.level.toLowerCase()">
                <span class="muted small">{{ l.createdAt | date: 'HH:mm:ss' }}</span>
                <span>{{ l.message }}</span>
              </div>
            }
          </div>
          <div class="card">
            <h2>{{ 'Задачи' | t }}</h2>
            @for (t of d.tasks; track t.id) {
              <div class="task">
                <b>{{ t.title }}</b>
                <span class="chip" [class]="'chip ' + (t.status | statusClass)">{{ t.status | label: TASK_STATUS }}</span>
                <div class="muted small">{{ 'роль' | t }} {{ t.assigneeRole }} · {{ 'создана' | t }} {{ t.createdAt | date: 'dd.MM HH:mm' }}
                  @if (t.decidedBy) { · {{ t.decidedBy }} {{ t.decidedAt | date: 'dd.MM HH:mm' }} } </div>
                @if (t.decisionComment) { <div class="small">«{{ t.decisionComment }}»</div> }
              </div>
            } @empty { <div class="muted">{{ 'Задач нет — процесс выполнен автоматически' | t }}</div> }
            <h2 class="ctx">{{ 'Переменные процесса' | t }}</h2>
            <pre>{{ d.instance.context | json }}</pre>
          </div>
        </div>
      </div>
    }`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .canvas-card { height: 420px; padding: 0; margin-bottom: 16px; overflow: hidden; }
    .canvas-card app-process-canvas { height: 100%; }
    .log { display: flex; gap: 10px; padding: 5px 0; border-bottom: 1px solid var(--bf-divider); font-size: 13px; }
    .log.error { color: var(--bf-bad); } .log.warn { color: var(--bf-warn-text); }
    .task { padding: 8px 0; border-bottom: 1px solid var(--bf-divider); }
    .ctx { margin-top: 16px; }
    pre { background: var(--bf-subtle); padding: 10px; border-radius: 8px; font-size: 12px; max-height: 260px; overflow: auto; }
  `]
})
export class InstanceDetailComponent implements OnInit {
  readonly id = input.required<string>();
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  readonly INSTANCE_STATUS = INSTANCE_STATUS;
  readonly TASK_STATUS = TASK_STATUS;
  readonly data = signal<InstanceDetails | null>(null);
  readonly visited = computed(() => new Set((this.data()?.log ?? []).map(l => l.nodeId).filter((x): x is string => !!x)));

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<InstanceDetails>(`/process-instances/${this.id()}`).subscribe({ next: d => this.data.set(d), error: this.api.fail });
  }

  cancel(): void {
    this.api.post(`/process-instances/${this.id()}/cancel`).subscribe({ next: () => this.load(), error: this.api.fail });
  }
}
