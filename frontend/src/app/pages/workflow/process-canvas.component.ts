import { Component, inject, ElementRef, EventEmitter, HostListener, Input, Output, ViewChild, ChangeDetectionStrategy } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { GraphEdge, GraphNode, NodeType, ProcessGraph } from '../../core/models';
import { PreferencesService } from '../../core/preferences';
import { NODE_TYPE } from '../../core/labels';

export const NODE_W = 176;
export const NODE_H = 66;

interface Port { label: string | null; title: string; dy: number; }

/** Выходы узла: условие и согласование имеют по две ветки, остальные — одну. */
export function portsOf(type: NodeType): Port[] {
  switch (type) {
    case 'CONDITION': return [{ label: 'true', title: 'Да', dy: 0.3 }, { label: 'false', title: 'Нет', dy: 0.75 }];
    case 'APPROVAL': return [{ label: 'approved', title: 'Согласовано', dy: 0.3 }, { label: 'rejected', title: 'Отклонено', dy: 0.75 }];
    case 'END': return [];
    default: return [{ label: null, title: '', dy: 0.5 }];
  }
}

export const NODE_STYLE: Record<NodeType, { icon: string; color: string }> = {
  TRIGGER: { icon: 'bolt', color: '#1f5fae' },
  CONDITION: { icon: 'call_split', color: '#c77c00' },
  ACTION: { icon: 'play_circle', color: '#2e7d32' },
  NOTIFY: { icon: 'notifications', color: '#00838f' },
  APPROVAL: { icon: 'how_to_reg', color: '#7b5cc4' },
  TASK: { icon: 'assignment_ind', color: '#5d4037' },
  DELAY: { icon: 'schedule', color: '#546e7a' },
  END: { icon: 'flag', color: '#455a64' }
};

const EDGE_TITLES: Record<string, string> = { true: 'Да', false: 'Нет', approved: 'Согласовано', rejected: 'Отклонено', done: 'Выполнено' };

/**
 * Холст визуального конструктора бизнес-процессов.
 * Узлы перетаскиваются мышью; связь создаётся щелчком по выходу узла (кружок справа) и затем по целевому узлу.
 * Тот же компонент в режиме просмотра показывает путь исполнения экземпляра процесса.
 */
@Component({
    selector: 'app-process-canvas',
    imports: [MatIconModule],
    template: `
    <div class="scroll" #scroll>
      <div class="canvas" [style.width.px]="size().w" [style.height.px]="size().h"
           (pointermove)="onMove($event)" (click)="background($event)">
        <svg class="edges" [attr.width]="size().w" [attr.height]="size().h">
          <defs>
            <marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
              <path d="M0,0 L10,5 L0,10 z" fill="#8a94a6" />
            </marker>
            <marker id="arrow-hl" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
              <path d="M0,0 L10,5 L0,10 z" fill="#1f5fae" />
            </marker>
          </defs>
          @for (e of graph.edges; track $index) {
            @if (geometry(e); as g) {
              <path [attr.d]="g.path" class="hit" (click)="pickEdge(e, $event)" />
              <path [attr.d]="g.path" class="edge" [class.sel]="e === selectedEdge" [class.hl]="edgeHighlighted(e)"
                    [attr.marker-end]="edgeHighlighted(e) ? 'url(#arrow-hl)' : 'url(#arrow)'" />
              @if (e.when) {
                <text [attr.x]="g.lx" [attr.y]="g.ly" class="elabel" text-anchor="middle">{{ title(e.when) }}</text>
              }
            }
          }
          @if (connecting && cursor) {
            <path [attr.d]="tempPath()" class="edge temp" />
          }
        </svg>

        @for (n of graph.nodes; track n.id) {
          <div class="node" [style.left.px]="n.x" [style.top.px]="n.y" [style.border-color]="style(n).color"
               [class.sel]="n === selectedNode" [class.hl]="highlight.has(n.id)" [class.current]="current === n.id"
               [class.target]="connecting && connecting.from !== n.id"
               (pointerdown)="startDrag(n, $event)" (click)="pickNode(n, $event)">
            <div class="head" [style.background]="style(n).color">
              <mat-icon>{{ style(n).icon }}</mat-icon>
              <span>{{ typeName(n.type) }}</span>
            </div>
            <div class="label" [title]="n.label">{{ n.label || '—' }}</div>
            @if (editable) {
              @for (p of ports(n.type); track p.label) {
                <div class="port" [style.top.%]="p.dy * 100" [title]="'Соединить: ' + (p.title || 'далее')"
                     [class.active]="connecting?.from === n.id && connecting?.label === p.label"
                     (pointerdown)="$event.stopPropagation()" (click)="startConnect(n, p.label, $event)">
                  @if (p.title && !hasEdge(n.id, p.label)) { <span class="ptitle">{{ p.title }}</span> }
                </div>
              }
            }
          </div>
        }
      </div>
    </div>
    @if (connecting) {
      <div class="hint">Выберите узел, к которому ведёт переход «{{ connecting.label ? title(connecting.label) : 'далее' }}» (Esc — отмена)</div>
    }`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    :host { display: block; position: relative; }
    .scroll { overflow: auto; height: 100%; background-color: var(--bf-canvas);
      background-image: radial-gradient(var(--bf-canvas-dot) 1px, transparent 1px); background-size: 20px 20px; border-radius: 8px; }
    .canvas { position: relative; }
    .edges { position: absolute; left: 0; top: 0; overflow: visible; }
    .edge { fill: none; stroke: var(--bf-axis); stroke-width: 2; pointer-events: none; }
    .edge.sel { stroke: #c62828; stroke-width: 3; }
    .edge.hl { stroke: #1f5fae; stroke-width: 3; }
    .edge.temp { stroke: #1f5fae; stroke-dasharray: 6 4; }
    .hit { fill: none; stroke: transparent; stroke-width: 14; cursor: pointer; pointer-events: stroke; }
    .elabel { font-size: 11px; fill: var(--bf-text-2); paint-order: stroke; stroke: var(--bf-canvas); stroke-width: 4px; }
    .node { position: absolute; width: 176px; height: 66px; background: var(--bf-surface); border: 2px solid; border-radius: 10px;
      box-shadow: 0 1px 3px var(--bf-shadow); user-select: none; cursor: grab; box-sizing: border-box; touch-action: none; }
    .node.sel { box-shadow: 0 0 0 3px rgba(31,95,174,.35); }
    .node.hl { box-shadow: 0 0 0 3px rgba(31,95,174,.55); }
    .node.current { box-shadow: 0 0 0 4px rgba(199,124,0,.7); }
    .node.target:hover { box-shadow: 0 0 0 4px rgba(46,125,50,.6); cursor: crosshair; }
    .head { display: flex; align-items: center; gap: 4px; color: #fff; font-size: 11px; padding: 2px 6px; border-radius: 7px 7px 0 0; }
    .head mat-icon { font-size: 16px; width: 16px; height: 16px; }
    .label { padding: 5px 8px; font-size: 12px; line-height: 1.3; overflow: hidden; display: -webkit-box;
      -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
    .port { position: absolute; right: -8px; width: 14px; height: 14px; margin-top: -7px; border-radius: 50%; background: var(--bf-surface);
      border: 2px solid #1f5fae; cursor: crosshair; }
    .port:hover, .port.active { background: #1f5fae; }
    .ptitle { position: absolute; left: 18px; top: -2px; font-size: 10px; color: var(--bf-text-2); white-space: nowrap; background: var(--bf-surface);
      padding: 0 3px; border-radius: 3px; }
    .hint { position: absolute; top: 8px; left: 50%; transform: translateX(-50%); background: #1f5fae; color: #fff;
      padding: 6px 12px; border-radius: 16px; font-size: 13px; }
  `]
})
export class ProcessCanvasComponent {
  private readonly prefs = inject(PreferencesService);
  @Input({ required: true }) graph!: ProcessGraph;
  @Input() editable = false;
  @Input() highlight: Set<string> = new Set();
  @Input() current: string | null = null;
  @Output() nodeSelected = new EventEmitter<GraphNode | null>();
  @Output() edgeSelected = new EventEmitter<GraphEdge | null>();
  @Output() changed = new EventEmitter<void>();
  @ViewChild('scroll') scroll!: ElementRef<HTMLDivElement>;

  selectedNode: GraphNode | null = null;
  selectedEdge: GraphEdge | null = null;
  connecting: { from: string; label: string | null } | null = null;
  cursor: { x: number; y: number } | null = null;
  private drag: { node: GraphNode; dx: number; dy: number; moved: boolean } | null = null;

  readonly ports = portsOf;

  size(): { w: number; h: number } {
    const maxX = Math.max(0, ...this.graph.nodes.map(n => n.x)) + NODE_W + 200;
    const maxY = Math.max(0, ...this.graph.nodes.map(n => n.y)) + NODE_H + 160;
    return { w: Math.max(1200, maxX), h: Math.max(520, maxY) };
  }

  style(n: GraphNode) { return NODE_STYLE[n.type]; }
  typeName(t: string): string { return this.prefs.t(NODE_TYPE[t] ?? t); }
  title(when: string): string { return EDGE_TITLES[when] ?? when; }

  geometry(e: GraphEdge): { path: string; lx: number; ly: number } | null {
    const from = this.graph.nodes.find(n => n.id === e.from);
    const to = this.graph.nodes.find(n => n.id === e.to);
    if (!from || !to) {
      return null;
    }
    const port = portsOf(from.type).find(p => (p.label ?? null) === (e.when ?? null)) ?? portsOf(from.type)[0];
    const sx = from.x + NODE_W;
    const sy = from.y + NODE_H * (port?.dy ?? 0.5);
    const tx = to.x;
    const ty = to.y + NODE_H / 2;
    const c = Math.max(40, Math.abs(tx - sx) / 2);
    return { path: `M${sx},${sy} C${sx + c},${sy} ${tx - c},${ty} ${tx},${ty}`, lx: (sx + tx) / 2, ly: (sy + ty) / 2 - 6 };
  }

  tempPath(): string {
    const from = this.graph.nodes.find(n => n.id === this.connecting?.from);
    if (!from || !this.cursor) {
      return '';
    }
    const port = portsOf(from.type).find(p => p.label === this.connecting!.label) ?? portsOf(from.type)[0];
    const sx = from.x + NODE_W;
    const sy = from.y + NODE_H * (port?.dy ?? 0.5);
    return `M${sx},${sy} L${this.cursor.x},${this.cursor.y}`;
  }

  hasEdge(nodeId: string, label: string | null): boolean {
    return this.graph.edges.some(e => e.from === nodeId && (e.when ?? null) === label);
  }

  edgeHighlighted(e: GraphEdge): boolean {
    return this.highlight.has(e.from) && this.highlight.has(e.to);
  }

  // ---------- выбор ----------

  pickNode(n: GraphNode, ev: MouseEvent): void {
    ev.stopPropagation();
    if (this.drag?.moved) {
      return;
    }
    if (this.connecting) {
      this.finishConnect(n);
      return;
    }
    this.selectedNode = n;
    this.selectedEdge = null;
    this.nodeSelected.emit(n);
    this.edgeSelected.emit(null);
  }

  pickEdge(e: GraphEdge, ev: MouseEvent): void {
    ev.stopPropagation();
    if (!this.editable) {
      return;
    }
    this.selectedEdge = e;
    this.selectedNode = null;
    this.edgeSelected.emit(e);
    this.nodeSelected.emit(null);
  }

  background(ev: MouseEvent): void {
    if (this.connecting) {
      this.connecting = null;
      return;
    }
    if (ev.target === ev.currentTarget || (ev.target as Element).tagName === 'svg') {
      this.selectedNode = null;
      this.selectedEdge = null;
      this.nodeSelected.emit(null);
      this.edgeSelected.emit(null);
    }
  }

  // ---------- соединение узлов ----------

  startConnect(n: GraphNode, label: string | null, ev: MouseEvent): void {
    ev.stopPropagation();
    this.connecting = { from: n.id, label };
  }

  private finishConnect(target: GraphNode): void {
    const c = this.connecting!;
    this.connecting = null;
    this.cursor = null;
    if (target.id === c.from || target.type === 'TRIGGER') {
      return;
    }
    // у каждого выхода — не более одного перехода: новая связь заменяет старую
    this.graph.edges = this.graph.edges.filter(e => !(e.from === c.from && (e.when ?? null) === c.label));
    this.graph.edges.push({ from: c.from, to: target.id, when: c.label });
    this.changed.emit();
  }

  // ---------- перетаскивание ----------

  startDrag(n: GraphNode, ev: PointerEvent): void {
    if (!this.editable || this.connecting || ev.button !== 0) {
      return;
    }
    const p = this.point(ev);
    this.drag = { node: n, dx: p.x - n.x, dy: p.y - n.y, moved: false };
    (ev.target as Element).setPointerCapture?.(ev.pointerId);
  }

  onMove(ev: PointerEvent): void {
    const p = this.point(ev);
    if (this.connecting) {
      this.cursor = p;
    }
    if (this.drag) {
      const x = Math.max(0, Math.round((p.x - this.drag.dx) / 10) * 10);
      const y = Math.max(0, Math.round((p.y - this.drag.dy) / 10) * 10);
      if (x !== this.drag.node.x || y !== this.drag.node.y) {
        this.drag.node.x = x;
        this.drag.node.y = y;
        this.drag.moved = true;
      }
    }
  }

  @HostListener('document:pointerup')
  endDrag(): void {
    if (this.drag?.moved) {
      this.changed.emit();
      const d = this.drag;
      setTimeout(() => { if (this.drag === d) { this.drag = null; } });
    } else {
      this.drag = null;
    }
  }

  @HostListener('document:keydown.escape')
  cancel(): void {
    this.connecting = null;
    this.cursor = null;
  }

  private point(ev: MouseEvent): { x: number; y: number } {
    const canvas = this.scroll.nativeElement.firstElementChild as HTMLElement;
    const r = canvas.getBoundingClientRect();
    return { x: ev.clientX - r.left, y: ev.clientY - r.top };
  }

  clearSelection(): void {
    this.selectedNode = null;
    this.selectedEdge = null;
  }
}
