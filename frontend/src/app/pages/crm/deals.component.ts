import { Component, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { CdkDragDrop, DragDropModule } from '@angular/cdk/drag-drop';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Client, Deal, Page } from '../../core/models';
import { DEAL_STAGE } from '../../core/labels';
import { prompt } from '../../shared/dialogs';
import { SHARED_PIPES } from '../../shared/pipes';
import { TranslatePipe } from '../../core/preferences';

const STAGES = ['NEW', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'WON', 'LOST'];

@Component({
    imports: [TranslatePipe, ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule],
    changeDetection: ChangeDetectionStrategy.Eager,
    template: `
    <h2 mat-dialog-title>{{ 'Новая сделка' | t }}</h2>
    <mat-dialog-content>
      <form [formGroup]="form" class="form-grid">
        <mat-form-field style="grid-column: 1 / -1">
          <mat-label>{{ 'Клиент' | t }}</mat-label>
          <mat-select formControlName="clientId">
            @for (c of clients(); track c.id) { <mat-option [value]="c.id">{{ c.name }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field style="grid-column: 1 / -1">
          <mat-label>{{ 'Название сделки' | t }}</mat-label>
          <input matInput formControlName="title" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Сумма, ₸' | t }}</mat-label>
          <input matInput type="number" formControlName="amount" min="0" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>{{ 'Ожидаемая дата закрытия' | t }}</mat-label>
          <input matInput type="date" formControlName="expectedCloseDate" />
        </mat-form-field>
      </form>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>{{ 'Отмена' | t }}</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid" (click)="save()">{{ 'Создать' | t }}</button>
    </mat-dialog-actions>`
})
export class DealDialogComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly ref = inject(MatDialogRef<DealDialogComponent>);
  readonly clients = signal<Client[]>([]);
  readonly form = inject(FormBuilder).nonNullable.group({
    clientId: [null as number | null, Validators.required],
    title: ['', [Validators.required, Validators.maxLength(200)]],
    amount: [0, [Validators.required, Validators.min(0)]],
    expectedCloseDate: ['']
  });

  ngOnInit(): void {
    this.api.get<Page<Client>>('/clients', { size: 100, sort: 'name,asc' }).subscribe(p => this.clients.set(p.content));
  }

  save(): void {
    const v = this.form.getRawValue();
    this.api.post<Deal>('/deals', { ...v, expectedCloseDate: v.expectedCloseDate || null }).subscribe({
      next: d => this.ref.close(d), error: this.api.fail
    });
  }
}

/** Канбан воронки продаж: перетаскивание карточек между этапами (Angular CDK Drag&Drop). */
@Component({
    selector: 'app-deals',
    imports: [DragDropModule, RouterLink, MatButtonModule, MatIconModule, ...SHARED_PIPES],
    template: `
    <div class="page wide">
      <div class="page-header">
        <h1>{{ 'Воронка продаж' | t }}</h1>
        <span class="muted">{{ 'Взвешенный прогноз:' | t }} <b>{{ forecast() | money }}</b></span>
        @if (auth.has('CLIENT_WRITE')) {
          <button mat-flat-button color="primary" (click)="create()"><mat-icon>add</mat-icon> {{ 'Сделка' | t }}</button>
        }
      </div>
      <div class="board" cdkDropListGroup>
        @for (s of stages; track s) {
          <div class="column">
            <div class="col-head">
              <span>{{ s | label: DEAL_STAGE }}</span>
              <span class="muted small">{{ byStage()[s].length }} · {{ sum(s) | money }}</span>
            </div>
            <div class="list" cdkDropList [cdkDropListData]="s" [id]="s" (cdkDropListDropped)="drop($event)"
                 [cdkDropListDisabled]="!auth.has('CLIENT_WRITE')">
              @for (d of byStage()[s]; track d.id) {
                <div class="deal" cdkDrag [cdkDragData]="d">
                  <div class="title">{{ d.title }}</div>
                  <a class="client" [routerLink]="['/clients', d.clientId]">{{ d.clientName }}</a>
                  <div class="meta">
                    <b>{{ d.amount | money }}</b>
                    <span class="chip">{{ d.probability }}%</span>
                  </div>
                  @if (d.lostReason) { <div class="muted small">Причина: {{ d.lostReason }}</div> }
                  @if (d.expectedCloseDate) { <div class="muted small">{{ 'Закрытие' | t }}: {{ d.expectedCloseDate }}</div> }
                </div>
              }
            </div>
          </div>
        }
      </div>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .wide { max-width: none; }
    .board { display: grid; grid-template-columns: repeat(6, minmax(220px, 1fr)); gap: 12px; overflow-x: auto; }
    .column { background: var(--bf-column); border-radius: 10px; padding: 8px; min-height: 60vh; }
    .col-head { display: flex; flex-direction: column; padding: 4px 6px 10px; font-weight: 500; }
    .list { min-height: 50vh; }
    .deal { background: var(--bf-surface); border-radius: 8px; padding: 10px; margin-bottom: 8px; box-shadow: 0 1px 2px var(--bf-shadow); cursor: grab; }
    .deal .title { font-weight: 500; margin-bottom: 4px; }
    .deal .client { font-size: 13px; color: var(--bf-primary); text-decoration: none; }
    .deal .meta { display: flex; justify-content: space-between; align-items: center; margin-top: 6px; }
    .cdk-drag-preview { box-shadow: 0 6px 18px rgba(0,0,0,.2); border-radius: 8px; }
    .cdk-drag-placeholder { opacity: .3; }
  `]
})
export class DealsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly DEAL_STAGE = DEAL_STAGE;
  readonly stages = STAGES;
  readonly deals = signal<Deal[]>([]);
  readonly byStage = computed(() => {
    const map: Record<string, Deal[]> = {};
    STAGES.forEach(s => (map[s] = []));
    this.deals().forEach(d => map[d.stage]?.push(d));
    return map;
  });
  readonly forecast = computed(() => this.deals().filter(d => d.stage !== 'LOST' && d.stage !== 'WON')
    .reduce((acc, d) => acc + d.amount * d.probability / 100, 0));

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.get<Deal[]>('/deals').subscribe({ next: d => this.deals.set(d), error: this.api.fail });
  }

  sum(stage: string): number {
    return this.byStage()[stage].reduce((a, d) => a + Number(d.amount), 0);
  }

  drop(e: CdkDragDrop<string>): void {
    const deal = e.item.data as Deal;
    const target = e.container.data;
    if (deal.stage === target) {
      return;
    }
    const send = (lostReason?: string) => this.api.patch<Deal>(`/deals/${deal.id}/stage`, { stage: target, lostReason })
      .subscribe({
        next: updated => this.deals.update(list => list.map(d => d.id === updated.id ? updated : d)),
        error: this.api.fail
      });
    if (target === 'LOST') {
      prompt(this.dialog, { title: 'Сделка проиграна', label: 'Причина проигрыша', required: true })
        .subscribe(reason => reason && send(reason));
    } else {
      send();
    }
  }

  create(): void {
    this.dialog.open(DealDialogComponent, { width: '560px' }).afterClosed().subscribe(d => d && this.load());
  }
}
