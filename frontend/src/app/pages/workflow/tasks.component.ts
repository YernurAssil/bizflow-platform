import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDialog } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { ProcessInstance, ProcessTask } from '../../core/models';
import { ROLE, TASK_STATUS } from '../../core/labels';
import { prompt } from '../../shared/dialogs';
import { SHARED_PIPES } from '../../shared/pipes';

/** «Мои задачи»: согласования и поручения, созданные бизнес-процессами для ролей пользователя. */
@Component({
    selector: 'app-tasks',
    imports: [DatePipe, RouterLink, MatButtonModule, MatIconModule, MatButtonToggleModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Мои задачи' | t }}</h1>
        <mat-button-toggle-group [value]="status()" (change)="setStatus($event.value)">
          <mat-button-toggle value="OPEN">{{ 'Открытые' | t }}</mat-button-toggle>
          <mat-button-toggle value="APPROVED">{{ 'Согласованные' | t }}</mat-button-toggle>
          <mat-button-toggle value="REJECTED">{{ 'Отклонённые' | t }}</mat-button-toggle>
        </mat-button-toggle-group>
      </div>
      @for (t of tasks(); track t.id) {
        <div class="card task" [class.overdue]="t.overdue">
          <div class="row">
            <mat-icon class="ic">{{ t.type === 'APPROVAL' ? 'how_to_reg' : 'assignment_ind' }}</mat-icon>
            <div class="grow">
              <b>{{ t.title }}</b>
              @if (t.description) { <div>{{ t.description }}</div> }
              <div class="muted small">
                {{ 'Для роли' | t }} «{{ t.assigneeRole | label: ROLE }}» · {{ 'создана' | t }} {{ t.createdAt | date: 'dd.MM.yyyy HH:mm' }}
                @if (t.dueAt) { · {{ 'срок' | t }} {{ t.dueAt | date: 'dd.MM.yyyy HH:mm' }} }
                @if (t.overdue) { <span class="chip bad">{{ 'просрочена' | t }}</span> }
                · <a [routerLink]="['/process-instances', t.instanceId]">{{ 'процесс' | t }} #{{ t.instanceId }}</a>
              </div>
              @if (t.decidedBy) { <div class="small">{{ t.status | label: TASK_STATUS }}: {{ t.decidedBy }} {{ t.decidedAt | date: 'dd.MM HH:mm' }} {{ t.decisionComment }}</div> }
            </div>
            @if (t.status === 'OPEN') {
              @if (t.type === 'APPROVAL') {
                <button mat-flat-button color="primary" (click)="decide(t, 'APPROVED')"><mat-icon>check</mat-icon> {{ 'Согласовать' | t }}</button>
                <button mat-stroked-button color="warn" (click)="decide(t, 'REJECTED')"><mat-icon>close</mat-icon> {{ 'Отклонить' | t }}</button>
              } @else {
                <button mat-flat-button color="primary" (click)="decide(t, 'DONE')"><mat-icon>done</mat-icon> {{ 'Выполнено' | t }}</button>
              }
            }
          </div>
        </div>
      } @empty { <div class="card empty"><mat-icon>task_alt</mat-icon><div>{{ 'Задач нет' | t }}</div></div> }
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .task { margin-bottom: 10px; } .task.overdue { border-left: 4px solid var(--bf-bad); }
    .ic { color: var(--bf-primary); } .grow { flex: 1; }
    .task button { margin-left: 4px; }
  `]
})
export class TasksComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly ROLE = ROLE;
  readonly TASK_STATUS = TASK_STATUS;
  readonly tasks = signal<ProcessTask[]>([]);
  readonly status = signal('OPEN');

  ngOnInit(): void {
    this.load();
  }

  setStatus(s: string): void {
    this.status.set(s);
    this.load();
  }

  load(): void {
    this.api.get<ProcessTask[]>('/tasks', { status: this.status() }).subscribe({ next: t => this.tasks.set(t), error: this.api.fail });
  }

  decide(t: ProcessTask, decision: string): void {
    const reject = decision === 'REJECTED';
    prompt(this.dialog, {
      title: reject ? 'Отклонить' : decision === 'APPROVED' ? 'Согласовать' : 'Отметить выполненной',
      message: t.title, label: reject ? 'Причина отклонения' : 'Комментарий (необязательно)', required: reject,
      confirmText: reject ? 'Отклонить' : 'Подтвердить'
    }).subscribe(comment => {
      if (comment === undefined) {
        return;
      }
      this.api.post<ProcessInstance>(`/tasks/${t.id}/complete`, { decision, comment }).subscribe({
        next: inst => {
          if (inst.status === 'FAILED') {
            this.api.error('Решение принято, но процесс завершился ошибкой: ' + (inst.error ?? ''));
          } else {
            this.api.ok('Решение принято');
          }
          this.load();
        },
        error: this.api.fail
      });
    });
  }
}
