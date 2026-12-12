import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { ProcessDefinition, WorkflowCatalog } from '../../core/models';
import { INSTANCE_STATUS } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';

@Component({
    selector: 'app-workflows',
    imports: [DatePipe, RouterLink, MatButtonModule, MatIconModule, MatSlideToggleModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header">
        <h1>{{ 'Конструктор бизнес-процессов' | t }}</h1>
        <a mat-stroked-button routerLink="/process-instances"><mat-icon>monitor_heart</mat-icon> {{ 'Мониторинг' | t }}</a>
        @if (auth.has('WORKFLOW_ADMIN')) {
          <a mat-flat-button color="primary" routerLink="/workflows/new"><mat-icon>add</mat-icon> {{ 'Новый процесс' | t }}</a>
        }
      </div>
      <div class="stats">
        @for (s of statsList(); track s[0]) {
          <span class="chip" [class]="'chip ' + (s[0] | statusClass)">{{ s[0] | label: INSTANCE_STATUS }}: {{ s[1] }}</span>
        }
      </div>
      <div class="grid grid-3">
        @for (d of rows(); track d.id) {
          <div class="card proc" [routerLink]="['/workflows', d.id]">
            <div class="row">
              <mat-icon class="ic">account_tree</mat-icon>
              <b class="grow">{{ d.name }}</b>
              @if (auth.has('WORKFLOW_ADMIN')) {
                <mat-slide-toggle [checked]="d.active" (click)="$event.stopPropagation()" (change)="toggle(d, $event.checked)" />
              } @else {
                <span class="chip" [class.good]="d.active">{{ d.active ? 'активен' : 'выключен' }}</span>
              }
            </div>
            <p class="muted desc">{{ d.description }}</p>
            <div class="row small">
              <span class="chip info">⚡ {{ triggerName(d.triggerEvent) }}</span>
              <span class="muted">{{ d.definition.nodes.length }} узлов · ред. {{ d.revision }}</span>
            </div>
            <div class="muted small">{{ d.code }} · изменён {{ d.updatedAt | date: 'dd.MM.yyyy HH:mm' }} {{ d.updatedBy }}</div>
          </div>
        } @empty { <div class="card empty">{{ 'Процессов нет' | t }}</div> }
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .stats { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 16px; }
    .proc { cursor: pointer; transition: box-shadow .15s; } .proc:hover { box-shadow: 0 2px 10px var(--bf-shadow); }
    .ic { color: var(--bf-primary); } .grow { flex: 1; }
    .desc { min-height: 40px; font-size: 13px; line-height: 1.4; }
  `]
})
export class WorkflowsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  readonly INSTANCE_STATUS = INSTANCE_STATUS;
  readonly rows = signal<ProcessDefinition[]>([]);
  readonly catalog = signal<WorkflowCatalog | null>(null);
  readonly statsList = signal<[string, number][]>([]);

  ngOnInit(): void {
    this.api.get<WorkflowCatalog>('/workflows/catalog').subscribe(c => this.catalog.set(c));
    this.api.get<Record<string, number>>('/process-instances/stats').subscribe(s => this.statsList.set(Object.entries(s)));
    this.load();
  }

  load(): void {
    this.api.get<ProcessDefinition[]>('/workflows').subscribe({ next: r => this.rows.set(r), error: this.api.fail });
  }

  triggerName(code: string): string {
    return this.catalog()?.triggers.find(t => t.code === code)?.name ?? code;
  }

  toggle(d: ProcessDefinition, active: boolean): void {
    this.api.post<ProcessDefinition>(`/workflows/${d.id}/${active ? 'activate' : 'deactivate'}`).subscribe({
      next: u => { this.rows.update(list => list.map(x => x.id === u.id ? u : x)); this.api.ok(active ? 'Процесс активирован' : 'Процесс выключен'); },
      error: e => { this.api.fail(e); this.load(); }
    });
  }
}
