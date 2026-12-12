import { Component, HostListener, OnInit, ViewChild, computed, inject, input, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NgTemplateOutlet } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatDividerModule } from '@angular/material/divider';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { GraphEdge, GraphNode, NodeType, ProcessDefinition, ProcessGraph, SimulationStep, ValidationResult,
  WorkflowCatalog } from '../../core/models';
import { NODE_TYPE, ROLE } from '../../core/labels';
import { NODE_STYLE, ProcessCanvasComponent } from './process-canvas.component';
import { PreferencesService, TranslatePipe } from '../../core/preferences';

const DEFAULTS: Record<NodeType, () => Record<string, any>> = {
  TRIGGER: () => ({}),
  CONDITION: () => ({ logic: 'AND', conditions: [{ field: 'total', operator: 'GT', value: '' }] }),
  ACTION: () => ({ action: 'SET_ORDER_STATUS', status: 'CONFIRMED', comment: '' }),
  NOTIFY: () => ({ channel: 'EMAIL', to: '', subject: '', message: '' }),
  APPROVAL: () => ({ role: 'MANAGER', title: '', description: '', dueHours: 24 }),
  TASK: () => ({ role: 'EMPLOYEE', title: '', description: '', dueHours: 24 }),
  DELAY: () => ({ minutes: 60 }),
  END: () => ({})
};

/** Пример значений переменных для пробного прогона. */
const SAMPLE: Record<string, any> = {
  orderId: 1, orderNumber: 'ORD-2026-000001', clientId: 1, clientName: 'ТОО «Пример»', clientSegment: 'WHOLESALE',
  clientEmail: 'client@example.kz', total: 1500000, status: 'DRAFT', paymentStatus: 'UNPAID', channel: 'OFFICE',
  itemsCount: 3, warehouseId: 1, createdBy: 'employee', fromStatus: 'DRAFT', toStatus: 'CONFIRMED', invoiceNumber: 'INV-2026-000001',
  amount: 1500000, method: 'KASPI_QR', fullyPaid: true, segment: 'RETAIL', source: 'WEBSITE', email: 'new@example.kz',
  manager: 'manager', productId: 1, sku: 'FOD-001', productName: 'Рис длиннозёрный 5 кг', available: 12, minStock: 30,
  suggestedQuantity: 48, unit: 'упак', requestId: 1, requestNumber: 'PR-2026-00001', estimatedTotal: 750000,
  reason: 'Пополнение запаса', title: 'Поставка', dealId: 1, toStage: 'WON'
};

/**
 * Визуальный конструктор бизнес-процессов (low-code). Пользователь собирает процесс из блоков палитры,
 * соединяет их стрелками, настраивает свойства в панели справа, проверяет модель и выполняет пробный прогон
 * на тестовых данных — без программирования.
 */
@Component({
    selector: 'app-workflow-editor',
    imports: [TranslatePipe, FormsModule, NgTemplateOutlet, RouterLink, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatSelectModule,
        MatSlideToggleModule, MatTooltipModule, MatButtonToggleModule, MatDividerModule, ProcessCanvasComponent],
    template: `
    <div class="editor">
      <div class="toolbar">
        <button mat-icon-button routerLink="/workflows" aria-label="Назад"><mat-icon>arrow_back</mat-icon></button>
        <mat-form-field class="name"><mat-label>{{ 'Название процесса' | t }}</mat-label><input matInput [(ngModel)]="def.name" [readonly]="!canEdit()" /></mat-form-field>
        <mat-form-field class="code"><mat-label>{{ 'Код' | t }}</mat-label><input matInput [(ngModel)]="def.code" [readonly]="!!def.id || !canEdit()" /></mat-form-field>
        <mat-form-field class="trigger">
          <mat-label>{{ 'Запускается событием' | t }}</mat-label>
          <mat-select [(ngModel)]="def.triggerEvent" [disabled]="!canEdit()">
            @for (t of catalog()?.triggers ?? []; track t.code) { <mat-option [value]="t.code">{{ t.name }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-slide-toggle [(ngModel)]="def.active" [disabled]="!canEdit()">{{ 'Активен' | t }}</mat-slide-toggle>
        <span class="spacer"></span>
        @if (def.id) { <span class="muted small">ред. {{ def.revision }}</span> }
        <button mat-stroked-button (click)="validate()"><mat-icon>rule</mat-icon> {{ 'Проверить' | t }}</button>
        <button mat-stroked-button (click)="simOpen.set(!simOpen())"><mat-icon>science</mat-icon> {{ 'Тест-прогон' | t }}</button>
        @if (canEdit()) { <button mat-flat-button color="primary" (click)="save()" [disabled]="saving()"><mat-icon>save</mat-icon> {{ 'Сохранить' | t }}</button> }
      </div>

      <div class="body">
        @if (canEdit()) {
          <div class="palette">
            <div class="ptitle">{{ 'Блоки' | t }}</div>
            @for (t of paletteTypes; track t) {
              <button class="pbtn" (click)="addNode(t)" [style.border-left-color]="style(t).color"
                      [matTooltip]="hint(t)" matTooltipPosition="right">
                <mat-icon [style.color]="style(t).color">{{ style(t).icon }}</mat-icon>{{ typeName(t) }}
              </button>
            }
            <mat-divider />
            <div class="help small muted">
              {{ 'Перетаскивайте блоки мышью. Чтобы соединить блоки, щёлкните по кружку справа от блока, затем по целевому блоку. Удаление выбранного элемента — клавиша Delete.' | t }}
            </div>
          </div>
        }

        <app-process-canvas class="canvas" [graph]="def.definition" [editable]="canEdit()" [highlight]="highlight()"
                            (nodeSelected)="selectNode($event)" (edgeSelected)="selectedEdge.set($event)" (changed)="dirty.set(true)" />

        <div class="props">
          @if (selected(); as n) {
            <div class="row"><b>{{ typeName(n.type) }}</b><span class="spacer"></span>
              @if (canEdit() && n.type !== 'TRIGGER') {
                <button mat-icon-button color="warn" (click)="deleteSelected()" aria-label="Удалить узел"><mat-icon>delete</mat-icon></button>
              }
            </div>
            <mat-form-field class="full"><mat-label>{{ 'Подпись на схеме' | t }}</mat-label><input matInput [(ngModel)]="n.label" [readonly]="!canEdit()" /></mat-form-field>

            @switch (n.type) {
              @case ('CONDITION') {
                <mat-button-toggle-group [(ngModel)]="n.config['logic']" [disabled]="!canEdit()" class="logic">
                  <mat-button-toggle value="AND">{{ 'Все условия (И)' | t }}</mat-button-toggle>
                  <mat-button-toggle value="OR">{{ 'Любое (ИЛИ)' | t }}</mat-button-toggle>
                </mat-button-toggle-group>
                @for (c of n.config['conditions']; track $index; let i = $index) {
                  <div class="cond">
                    <mat-form-field class="full">
                      <mat-label>{{ 'Поле' | t }}</mat-label>
                      <mat-select [(ngModel)]="c.field" [disabled]="!canEdit()">
                        @for (f of fields(); track f) { <mat-option [value]="f">{{ f }}</mat-option> }
                      </mat-select>
                    </mat-form-field>
                    <mat-form-field class="half">
                      <mat-label>{{ 'Оператор' | t }}</mat-label>
                      <mat-select [(ngModel)]="c.operator" [disabled]="!canEdit()">
                        @for (o of catalog()?.operators ?? []; track o.code) { <mat-option [value]="o.code">{{ o.name }}</mat-option> }
                      </mat-select>
                    </mat-form-field>
                    <mat-form-field class="half"><mat-label>{{ 'Значение' | t }}</mat-label><input matInput [(ngModel)]="c.value" [readonly]="!canEdit()" /></mat-form-field>
                    @if (canEdit()) { <button mat-icon-button (click)="n.config['conditions'].splice(i, 1)" aria-label="Удалить условие"><mat-icon>close</mat-icon></button> }
                  </div>
                }
                @if (canEdit()) {
                  <button mat-button (click)="n.config['conditions'].push({ field: fields()[0], operator: 'EQ', value: '' })"><mat-icon>add</mat-icon> {{ 'Условие' | t }}</button>
                }
              }
              @case ('ACTION') {
                <mat-form-field class="full">
                  <mat-label>{{ 'Действие' | t }}</mat-label>
                  <mat-select [(ngModel)]="n.config['action']" [disabled]="!canEdit()">
                    @for (a of catalog()?.actions ?? []; track a.code) { <mat-option [value]="a.code">{{ a.name }}</mat-option> }
                  </mat-select>
                </mat-form-field>
                @if (n.config['action'] === 'SET_ORDER_STATUS') {
                  <mat-form-field class="full">
                    <mat-label>{{ 'Новый статус заказа' | t }}</mat-label>
                    <mat-select [(ngModel)]="n.config['status']" [disabled]="!canEdit()">
                      @for (s of catalog()?.orderStatuses ?? []; track s.code) { <mat-option [value]="s.code">{{ s.name }}</mat-option> }
                    </mat-select>
                  </mat-form-field>
                  <mat-form-field class="full"><mat-label>{{ 'Комментарий в истории' | t }}</mat-label><input matInput [(ngModel)]="n.config['comment']" [readonly]="!canEdit()" /></mat-form-field>
                }
                @if (n.config['action'] === 'CREATE_PURCHASE_REQUEST') {
                  <mat-form-field class="full"><mat-label>{{ 'Поле с ID товара' | t }}</mat-label><input matInput [(ngModel)]="n.config['productField']" placeholder="productId" [readonly]="!canEdit()" /></mat-form-field>
                  <mat-form-field class="full"><mat-label>{{ 'Поле с количеством' | t }}</mat-label><input matInput [(ngModel)]="n.config['quantityField']" placeholder="suggestedQuantity" [readonly]="!canEdit()" /></mat-form-field>
                  <mat-form-field class="full"><mat-label>{{ 'Основание заявки' | t }}</mat-label><textarea matInput rows="2" [(ngModel)]="n.config['reason']" [readonly]="!canEdit()"></textarea></mat-form-field>
                }
                @if (n.config['action'] === 'DECIDE_PURCHASE_REQUEST') {
                  <mat-slide-toggle [(ngModel)]="n.config['approved']" [disabled]="!canEdit()">{{ 'Согласовать (иначе — отклонить)' | t }}</mat-slide-toggle>
                  <mat-form-field class="full"><mat-label>{{ 'Комментарий' | t }}</mat-label><input matInput [(ngModel)]="n.config['comment']" [readonly]="!canEdit()" /></mat-form-field>
                }
                @if (n.config['action'] === 'SET_VARIABLE') {
                  <mat-form-field class="full"><mat-label>{{ 'Имя переменной' | t }}</mat-label><input matInput [(ngModel)]="n.config['name']" [readonly]="!canEdit()" /></mat-form-field>
                  <mat-form-field class="full"><mat-label>{{ 'Значение' | t }}</mat-label><input matInput [(ngModel)]="n.config['value']" [readonly]="!canEdit()" /></mat-form-field>
                }
                <mat-slide-toggle [(ngModel)]="n.config['continueOnError']" [disabled]="!canEdit()">{{ 'Продолжать при ошибке' | t }}</mat-slide-toggle>
              }
              @case ('NOTIFY') {
                <mat-form-field class="full">
                  <mat-label>{{ 'Канал' | t }}</mat-label>
                  <mat-select [(ngModel)]="n.config['channel']" [disabled]="!canEdit()">
                    @for (c of catalog()?.channels ?? []; track c.code) { <mat-option [value]="c.code">{{ c.name }}</mat-option> }
                  </mat-select>
                </mat-form-field>
                <mat-form-field class="full"><mat-label>{{ 'Получатель (e-mail, chat_id, телефон)' | t }}</mat-label><input matInput [(ngModel)]="n.config['to']" [readonly]="!canEdit()" [placeholder]="'пусто — получатель из настроек канала' | t" /></mat-form-field>
                <mat-form-field class="full"><mat-label>{{ 'Тема' | t }}</mat-label><input matInput [(ngModel)]="n.config['subject']" [readonly]="!canEdit()" /></mat-form-field>
                <mat-form-field class="full"><mat-label>{{ 'Текст сообщения' | t }}</mat-label><textarea matInput rows="4" [(ngModel)]="n.config['message']" [readonly]="!canEdit()"></textarea></mat-form-field>
              }
              @case ('APPROVAL') { <ng-container *ngTemplateOutlet="taskProps; context: { $implicit: n }" /> }
              @case ('TASK') { <ng-container *ngTemplateOutlet="taskProps; context: { $implicit: n }" /> }
              @case ('DELAY') {
                <mat-form-field class="full"><mat-label>{{ 'Задержка, минут' | t }}</mat-label><input matInput type="number" min="1" [(ngModel)]="n.config['minutes']" [readonly]="!canEdit()" /></mat-form-field>
              }
              @case ('TRIGGER') { <p class="muted small">Процесс запускается при событии «{{ triggerName() }}». Данные события доступны как переменные.</p> }
              @case ('END') { <p class="muted small">{{ 'Завершение процесса.' | t }}</p> }
            }

            @if (n.type !== 'END') {
              <div class="vars">
                <div class="small muted">{{ 'Переменные (щелчок — скопировать):' | t }}</div>
                @for (f of allVars(); track f) { <span class="var" (click)="copy(f)">{{ varText(f) }}</span> }
              </div>
            }
          } @else if (selectedEdge()) {
            <b>{{ 'Переход' | t }}</b>
            <p>{{ nodeLabel(selectedEdge()!.from) }} → {{ nodeLabel(selectedEdge()!.to) }} @if (selectedEdge()!.when) { ({{ selectedEdge()!.when }}) }</p>
            @if (canEdit()) { <button mat-stroked-button color="warn" (click)="deleteSelected()"><mat-icon>delete</mat-icon> {{ 'Удалить переход' | t }}</button> }
          } @else {
            <div class="muted">{{ 'Выберите блок на схеме, чтобы настроить его свойства.' | t }}</div>
            <mat-form-field class="full desc"><mat-label>{{ 'Описание процесса' | t }}</mat-label>
              <textarea matInput rows="4" [(ngModel)]="def.description" [readonly]="!canEdit()"></textarea></mat-form-field>
          }

          @if (validation(); as v) {
            <mat-divider />
            <h3>{{ 'Проверка модели' | t }}</h3>
            @if (!v.errors.length && !v.warnings.length) { <div class="ok">{{ '✓ Ошибок не найдено' | t }}</div> }
            @for (e of v.errors; track e) { <div class="error-box small">{{ e }}</div> }
            @for (w of v.warnings; track w) { <div class="warn-box small">{{ w }}</div> }
          }

          @if (simOpen()) {
            <mat-divider />
            <h3>{{ 'Пробный прогон' | t }}</h3>
            <mat-form-field class="full"><mat-label>{{ 'Данные события (JSON)' | t }}</mat-label>
              <textarea matInput rows="8" class="mono" [(ngModel)]="simInput"></textarea></mat-form-field>
            <mat-button-toggle-group [(ngModel)]="simDecision">
              <mat-button-toggle value="approved">{{ 'Согласовать' | t }}</mat-button-toggle>
              <mat-button-toggle value="rejected">{{ 'Отклонить' | t }}</mat-button-toggle>
            </mat-button-toggle-group>
            <button mat-flat-button color="primary" class="run" (click)="simulate()"><mat-icon>play_arrow</mat-icon> {{ 'Запустить' | t }}</button>
            @for (s of simSteps(); track $index; let i = $index) {
              <div class="step"><span class="num">{{ i + 1 }}</span><div><b>{{ s.label }}</b><div class="small">{{ s.message }}</div></div></div>
            }
          }
        </div>
      </div>
    </div>

    <ng-template #taskProps let-n>
      <mat-form-field class="full">
        <mat-label>{{ 'Роль исполнителя' | t }}</mat-label>
        <mat-select [(ngModel)]="n.config['role']" [disabled]="!canEdit()">
          @for (r of catalog()?.roles ?? []; track r) { <mat-option [value]="r">{{ roleName(r) }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <mat-form-field class="full"><mat-label>{{ 'Заголовок задачи' | t }}</mat-label><input matInput [(ngModel)]="n.config['title']" [readonly]="!canEdit()" /></mat-form-field>
      <mat-form-field class="full"><mat-label>{{ 'Описание' | t }}</mat-label><textarea matInput rows="2" [(ngModel)]="n.config['description']" [readonly]="!canEdit()"></textarea></mat-form-field>
      <mat-form-field class="full"><mat-label>{{ 'Срок исполнения, часов' | t }}</mat-label><input matInput type="number" [(ngModel)]="n.config['dueHours']" [readonly]="!canEdit()" /></mat-form-field>
    </ng-template>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .editor { display: flex; flex-direction: column; height: calc(100vh - 56px); }
    .toolbar { display: flex; gap: 10px; align-items: center; padding: 10px 16px 0; background: var(--bf-surface); border-bottom: 1px solid var(--bf-border); flex-wrap: wrap; }
    .toolbar .name { width: 300px; } .toolbar .code { width: 170px; } .toolbar .trigger { width: 260px; }
    .body { flex: 1; display: grid; grid-template-columns: 170px minmax(0, 1fr) 340px; min-height: 0; }
    .palette { background: var(--bf-surface); border-right: 1px solid var(--bf-border); padding: 10px; overflow: auto; }
    .ptitle { font-size: 12px; color: var(--bf-muted); text-transform: uppercase; margin-bottom: 8px; }
    .pbtn { display: flex; align-items: center; gap: 8px; width: 100%; padding: 8px; margin-bottom: 6px; background: var(--bf-surface); border: 1px solid var(--bf-border);
      border-left: 4px solid; border-radius: 6px; cursor: pointer; font: inherit; text-align: left; }
    .pbtn:hover { background: var(--bf-hover); }
    .help { margin-top: 10px; line-height: 1.45; }
    .canvas { min-height: 0; min-width: 0; margin: 10px; }
    .props { background: var(--bf-surface); border-left: 1px solid var(--bf-border); padding: 12px; overflow: auto; }
    .logic { margin-bottom: 10px; }
    .cond { border: 1px dashed var(--bf-border); border-radius: 8px; padding: 8px 8px 0; margin-bottom: 8px; display: flex; flex-wrap: wrap; gap: 0 8px; }
    .half { width: calc(50% - 30px); }
    .vars { margin-top: 10px; display: flex; flex-wrap: wrap; gap: 4px; }
    .var { font-family: monospace; font-size: 11px; background: var(--bf-subtle); padding: 2px 6px; border-radius: 4px; cursor: pointer; }
    .ok { color: var(--bf-good); }
    h3 { font-size: 14px; margin: 12px 0 8px; }
    .run { margin-left: 8px; }
    .step { display: flex; gap: 8px; padding: 6px 0; border-bottom: 1px solid var(--bf-divider); }
    .step .num { background: var(--bf-primary); color: var(--bf-surface); border-radius: 50%; width: 22px; height: 22px; display: inline-flex;
      align-items: center; justify-content: center; font-size: 12px; flex-shrink: 0; }
    @media (max-width: 1100px) { .body { grid-template-columns: 1fr; } .palette, .props { border: none; } .canvas { height: 520px; } }
  `]
})
export class WorkflowEditorComponent implements OnInit {
  private readonly prefs = inject(PreferencesService);
  readonly id = input<string>();
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  @ViewChild(ProcessCanvasComponent) canvas?: ProcessCanvasComponent;

  readonly catalog = signal<WorkflowCatalog | null>(null);
  readonly selected = signal<GraphNode | null>(null);
  readonly selectedEdge = signal<GraphEdge | null>(null);
  readonly validation = signal<ValidationResult | null>(null);
  readonly simSteps = signal<SimulationStep[]>([]);
  readonly highlight = signal<Set<string>>(new Set());
  readonly simOpen = signal(false);
  readonly dirty = signal(false);
  readonly saving = signal(false);
  readonly paletteTypes: NodeType[] = ['CONDITION', 'ACTION', 'NOTIFY', 'APPROVAL', 'TASK', 'DELAY', 'END'];
  simInput = '';
  simDecision = 'approved';

  def: Partial<ProcessDefinition> & { definition: ProcessGraph } = {
    code: '', name: this.prefs.t('Новый процесс'), description: '', triggerEvent: 'order.created', active: false,
    definition: { nodes: [{ id: 't1', type: 'TRIGGER', label: this.prefs.t('Старт'), x: 40, y: 160, config: {} }], edges: [] }
  };

  readonly canEdit = computed(() => this.auth.has('WORKFLOW_ADMIN'));
  readonly fields = computed(() => {
    this.selected();
    return this.catalog()?.triggers.find(t => t.code === this.def.triggerEvent)?.fields ?? [];
  });
  readonly allVars = computed(() => [...this.fields(), 'decision', 'decisionComment', 'decidedBy', 'eventActor']);

  ngOnInit(): void {
    this.api.get<WorkflowCatalog>('/workflows/catalog').subscribe(c => this.catalog.set(c));
    if (this.id()) {
      this.api.get<ProcessDefinition>(`/workflows/${this.id()}`).subscribe({
        next: d => { this.def = d; this.resetSample(); },
        error: this.api.fail
      });
    } else {
      this.resetSample();
    }
  }

  style(t: NodeType) { return NODE_STYLE[t]; }
  typeName(t: string): string { return this.prefs.t(NODE_TYPE[t] ?? t); }
  roleName(r: string): string { return ROLE[r] ?? r; }
  triggerName(): string { return this.catalog()?.triggers.find(t => t.code === this.def.triggerEvent)?.name ?? this.def.triggerEvent ?? ''; }
  nodeLabel(id: string): string { return this.def.definition.nodes.find(n => n.id === id)?.label ?? id; }

  hint(t: NodeType): string {
    return {
      CONDITION: 'Ветвление по условию (Да/Нет)', ACTION: 'Действие в системе: статус заказа, заявка на закупку…',
      NOTIFY: 'Отправка e-mail, Telegram, SMS или webhook', APPROVAL: 'Задача на согласование для роли',
      TASK: 'Поручение сотруднику', DELAY: 'Пауза перед следующим шагом', END: 'Завершение процесса', TRIGGER: ''
    }[t];
  }

  selectNode(n: GraphNode | null): void {
    this.selected.set(n);
    if (n) {
      this.selectedEdge.set(null);
    }
  }

  addNode(type: NodeType): void {
    const nodes = this.def.definition.nodes;
    let i = nodes.length + 1;
    while (nodes.some(n => n.id === 'n' + i)) {
      i++;
    }
    const sel = this.selected();
    const node: GraphNode = {
      id: 'n' + i, type, label: this.typeName(type),
      x: sel ? sel.x + 240 : 40 + (nodes.length % 5) * 230,
      y: sel ? sel.y : 60 + Math.floor(nodes.length / 5) * 130,
      config: DEFAULTS[type]()
    };
    nodes.push(node);
    this.selected.set(node);
    if (this.canvas) {
      this.canvas.selectedNode = node;
    }
    this.dirty.set(true);
  }

  @HostListener('document:keydown.delete', ['$event'])
  onDelete(ev: Event): void {
    const target = ev.target as HTMLElement;
    if (['INPUT', 'TEXTAREA'].includes(target.tagName) || target.isContentEditable) {
      return;
    }
    this.deleteSelected();
  }

  deleteSelected(): void {
    if (!this.canEdit()) {
      return;
    }
    const g = this.def.definition;
    const n = this.selected();
    const e = this.selectedEdge();
    if (n && n.type !== 'TRIGGER') {
      g.nodes = g.nodes.filter(x => x !== n);
      g.edges = g.edges.filter(x => x.from !== n.id && x.to !== n.id);
      this.selected.set(null);
    } else if (e) {
      g.edges = g.edges.filter(x => x !== e);
      this.selectedEdge.set(null);
    }
    this.canvas?.clearSelection();
    this.dirty.set(true);
  }

  validate(): void {
    this.api.post<ValidationResult>('/workflows/validate', { definition: this.def.definition })
      .subscribe({ next: v => this.validation.set(v), error: this.api.fail });
  }

  resetSample(): void {
    const sample: Record<string, any> = {};
    (this.catalog()?.triggers.find(t => t.code === this.def.triggerEvent)?.fields ?? Object.keys(SAMPLE))
      .forEach(f => (sample[f] = SAMPLE[f] ?? ''));
    this.simInput = JSON.stringify(Object.keys(sample).length ? sample : SAMPLE, null, 2);
  }

  simulate(): void {
    let variables: Record<string, any>;
    try {
      variables = JSON.parse(this.simInput || '{}');
    } catch {
      this.api.error('Некорректный JSON с данными события');
      return;
    }
    this.api.post<SimulationStep[]>('/workflows/simulate',
      { definition: this.def.definition, variables, approvalDecision: this.simDecision }).subscribe({
      next: steps => { this.simSteps.set(steps); this.highlight.set(new Set(steps.map(s => s.nodeId))); },
      error: this.api.fail
    });
  }

  save(): void {
    if (!this.def.code) {
      this.def.code = (this.def.name ?? 'PROCESS').toUpperCase().replace(/[^A-Z0-9]+/g, '_').replace(/^_|_$/g, '')
        || 'PROCESS_' + Date.now();
    }
    this.saving.set(true);
    const body = { code: this.def.code, name: this.def.name, description: this.def.description,
      triggerEvent: this.def.triggerEvent, active: this.def.active, definition: this.def.definition };
    const req = this.def.id ? this.api.put<ProcessDefinition>(`/workflows/${this.def.id}`, body)
      : this.api.post<ProcessDefinition>('/workflows', body);
    req.subscribe({
      next: d => {
        this.saving.set(false);
        this.dirty.set(false);
        this.api.ok(`Процесс сохранён (редакция ${d.revision})`);
        if (!this.def.id) {
          this.router.navigate(['/workflows', d.id]);
        }
        this.def = d;
        this.selected.set(null);
      },
      error: e => { this.saving.set(false); this.api.fail(e); this.validate(); }
    });
  }

  varText(field: string): string {
    return '{' + '{' + field + '}' + '}';
  }

  copy(field: string): void {
    navigator.clipboard?.writeText(this.varText(field));
    this.api.ok('Скопировано: ' + this.varText(field));
  }
}
