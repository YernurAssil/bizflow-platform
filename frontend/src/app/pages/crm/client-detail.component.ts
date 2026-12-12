import { Component, OnInit, inject, input, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTabsModule } from '@angular/material/tabs';
import { MatDialog } from '@angular/material/dialog';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Client, Deal, Interaction, OrderListItem, Page } from '../../core/models';
import { DEAL_STAGE, INTERACTION_TYPE, ORDER_STATUS, PAYMENT_STATUS, SEGMENT, SOURCE } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';
import { ClientDialogComponent } from './client-dialog.component';

@Component({
    selector: 'app-client-detail',
    imports: [FormsModule, DatePipe, RouterLink, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule,
        MatSelectModule, MatTabsModule, ...SHARED_PIPES],
    template: `
    @if (client(); as c) {
      <div class="page">
        <div class="page-header">
          <button mat-icon-button routerLink="/clients" aria-label="Назад"><mat-icon>arrow_back</mat-icon></button>
          <h1>{{ c.name }}</h1>
          @if (auth.has('ORDER_WRITE')) {
            <button mat-stroked-button [routerLink]="['/orders/new']" [queryParams]="{ clientId: c.id }"><mat-icon>add_shopping_cart</mat-icon> {{ 'Новый заказ' | t }}</button>
          }
          @if (auth.has('CLIENT_WRITE')) {
            <button mat-flat-button color="primary" (click)="edit()"><mat-icon>edit</mat-icon> {{ 'Изменить' | t }}</button>
          }
        </div>
        <div class="grid grid-2">
          <div class="card">
            <h2>{{ 'Карточка клиента' | t }}</h2>
            <dl>
              <dt>{{ 'Тип' | t }}</dt><dd>{{ c.type === 'PERSON' ? 'Физическое лицо' : 'Юридическое лицо / ИП' }}</dd>
              <dt>{{ 'ИИН/БИН' | t }}</dt><dd class="mono">{{ c.iinBin || '—' }}</dd>
              <dt>{{ 'Телефон' | t }}</dt><dd>{{ c.phone || '—' }}</dd>
              <dt>E-mail</dt><dd>{{ c.email || '—' }}</dd>
              <dt>{{ 'Адрес' | t }}</dt><dd>{{ c.address || '—' }}</dd>
              <dt>{{ 'Сегмент' | t }}</dt><dd>{{ c.segment | label: SEGMENT }}</dd>
              <dt>{{ 'Источник' | t }}</dt><dd>{{ c.source | label: SOURCE }}</dd>
              <dt>{{ 'Менеджер' | t }}</dt><dd>{{ c.managerUsername || '—' }}</dd>
              <dt>{{ 'Клиент с' | t }}</dt><dd>{{ c.createdAt | date: 'dd.MM.yyyy' }}</dd>
            </dl>
            @if (c.notes) { <p class="muted">{{ c.notes }}</p> }
          </div>
          <div class="card">
            <mat-tab-group>
              <mat-tab label="История взаимодействий">
                @if (auth.has('CLIENT_WRITE')) {
                  <div class="add">
                    <mat-form-field>
                      <mat-label>{{ 'Тип' | t }}</mat-label>
                      <mat-select [(ngModel)]="newType">
                        @for (t of types; track t[0]) { <mat-option [value]="t[0]">{{ t[1] }}</mat-option> }
                      </mat-select>
                    </mat-form-field>
                    <mat-form-field class="grow">
                      <mat-label>{{ 'Тема' | t }}</mat-label>
                      <input matInput [(ngModel)]="newSubject" maxlength="200" />
                    </mat-form-field>
                    <mat-form-field class="full">
                      <mat-label>{{ 'Содержание' | t }}</mat-label>
                      <textarea matInput rows="2" [(ngModel)]="newContent"></textarea>
                    </mat-form-field>
                    <button mat-flat-button color="primary" [disabled]="!newSubject.trim()" (click)="addInteraction()">{{ 'Добавить' | t }}</button>
                  </div>
                }
                @for (i of interactions(); track i.id) {
                  <div class="timeline">
                    <span class="chip info">{{ i.type | label: INTERACTION_TYPE }}</span>
                    <div class="t-body">
                      <b>{{ i.subject }}</b>
                      @if (i.content) { <div>{{ i.content }}</div> }
                      <div class="muted small">{{ i.occurredAt | date: 'dd.MM.yyyy HH:mm' }} · {{ i.createdBy }}</div>
                    </div>
                  </div>
                } @empty { <div class="empty">{{ 'Взаимодействий пока нет' | t }}</div> }
              </mat-tab>
              <mat-tab [label]="'Сделки (' + deals().length + ')'">
                @for (d of deals(); track d.id) {
                  <div class="line">
                    <span class="grow">{{ d.title }}</span>
                    <span class="num">{{ d.amount | money }}</span>
                    <span class="chip" [class]="'chip ' + (d.stage | statusClass)">{{ d.stage | label: DEAL_STAGE }}</span>
                  </div>
                } @empty { <div class="empty">{{ 'Сделок нет' | t }}</div> }
              </mat-tab>
              <mat-tab [label]="'Заказы (' + orders().length + ')'">
                @for (o of orders(); track o.id) {
                  <a class="line link" [routerLink]="['/orders', o.id]">
                    <span class="mono">{{ o.number }}</span>
                    <span class="grow muted small">{{ o.createdAt | date: 'dd.MM.yyyy' }}</span>
                    <span class="num">{{ o.total | money }}</span>
                    <span class="chip" [class]="'chip ' + (o.status | statusClass)">{{ o.status | label: ORDER_STATUS }}</span>
                    <span class="chip" [class]="'chip ' + (o.paymentStatus | statusClass)">{{ o.paymentStatus | label: PAYMENT_STATUS }}</span>
                  </a>
                } @empty { <div class="empty">{{ 'Заказов нет' | t }}</div> }
              </mat-tab>
            </mat-tab-group>
          </div>
        </div>
      </div>
    }`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    dl { display: grid; grid-template-columns: 130px 1fr; gap: 6px 12px; margin: 0; }
    dt { color: var(--bf-muted); } dd { margin: 0; }
    .add { display: flex; flex-wrap: wrap; gap: 0 12px; align-items: center; padding-top: 12px; }
    .grow { flex: 1; }
    .timeline { display: flex; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--bf-divider); }
    .t-body { flex: 1; }
    .line { display: flex; gap: 10px; align-items: center; padding: 10px 0; border-bottom: 1px solid var(--bf-divider); }
    .link { color: inherit; text-decoration: none; }
  `]
})
export class ClientDetailComponent implements OnInit {
  readonly id = input.required<string>();
  readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly dialog = inject(MatDialog);
  readonly SEGMENT = SEGMENT; readonly SOURCE = SOURCE; readonly DEAL_STAGE = DEAL_STAGE;
  readonly ORDER_STATUS = ORDER_STATUS; readonly PAYMENT_STATUS = PAYMENT_STATUS; readonly INTERACTION_TYPE = INTERACTION_TYPE;
  readonly types = Object.entries(INTERACTION_TYPE);
  readonly client = signal<Client | null>(null);
  readonly interactions = signal<Interaction[]>([]);
  readonly deals = signal<Deal[]>([]);
  readonly orders = signal<OrderListItem[]>([]);
  newType = 'CALL';
  newSubject = '';
  newContent = '';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    const id = this.id();
    this.api.get<Client>(`/clients/${id}`).subscribe({ next: c => this.client.set(c), error: this.api.fail });
    this.api.get<Interaction[]>(`/clients/${id}/interactions`).subscribe(r => this.interactions.set(r));
    this.api.get<Deal[]>('/deals', { clientId: id }).subscribe(r => this.deals.set(r));
    if (this.auth.has('ORDER_READ')) {
      this.api.get<Page<OrderListItem>>('/orders', { clientId: id, size: 50 }).subscribe(p => this.orders.set(p.content));
    }
  }

  edit(): void {
    this.dialog.open(ClientDialogComponent, { data: this.client() }).afterClosed().subscribe(c => c && this.client.set(c));
  }

  addInteraction(): void {
    this.api.post<Interaction>(`/clients/${this.id()}/interactions`,
      { type: this.newType, subject: this.newSubject, content: this.newContent }).subscribe({
      next: i => { this.interactions.update(list => [i, ...list]); this.newSubject = ''; this.newContent = ''; },
      error: this.api.fail
    });
  }
}
