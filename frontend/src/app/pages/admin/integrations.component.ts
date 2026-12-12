import { Component, OnInit, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTabsModule } from '@angular/material/tabs';
import { MatTableModule } from '@angular/material/table';
import { ApiService } from '../../core/api.service';
import { Connector, FiscalReceipt, IntegrationLog, Page } from '../../core/models';
import { PAYMENT_METHOD } from '../../core/labels';
import { SHARED_PIPES } from '../../shared/pipes';

interface SettingField { key: string; label: string; }

const SETTINGS: Record<string, SettingField[]> = {
  EMAIL: [{ key: 'host', label: 'SMTP-сервер' }, { key: 'port', label: 'Порт' }, { key: 'username', label: 'Логин' },
    { key: 'from', label: 'Адрес отправителя' }, { key: 'starttls', label: 'STARTTLS (true/false)' }],
  TELEGRAM: [{ key: 'chatId', label: 'chat_id по умолчанию' }],
  WEBHOOK: [{ key: 'url', label: 'URL получателя' }],
  SMS: [{ key: 'url', label: 'URL HTTP-шлюза' }, { key: 'sender', label: 'Имя отправителя' }],
  ONLINE_KASSA: [{ key: 'apiUrl', label: 'URL API кассы/ОФД (пусто — имитация)' }, { key: 'cashboxId', label: 'ID кассы' }],
  MARKETPLACE: [{ key: 'name', label: 'Название площадки' }, { key: 'defaultClientId', label: 'ID клиента для заказов' },
    { key: 'warehouseId', label: 'Склад отгрузки (ID)' }]
};
const SECRET_LABEL: Record<string, string> = {
  EMAIL: 'Пароль SMTP', TELEGRAM: 'Токен бота', WEBHOOK: 'Секрет подписи HMAC', SMS: 'API-ключ', ONLINE_KASSA: 'Токен API',
  MARKETPLACE: 'Секрет webhook (HMAC)'
};
const ICONS: Record<string, string> = { EMAIL: 'mail', TELEGRAM: 'send', WEBHOOK: 'webhook', SMS: 'sms', ONLINE_KASSA: 'point_of_sale', MARKETPLACE: 'storefront' };

/** Панель управления интеграциями: настройки подключений, тестовая отправка, журнал обмена, фискальные чеки. */
@Component({
    selector: 'app-integrations',
    imports: [FormsModule, DatePipe, MatButtonModule, MatIconModule, MatFormFieldModule, MatInputModule, MatSlideToggleModule,
        MatTabsModule, MatTableModule, ...SHARED_PIPES],
    template: `
    <div class="page">
      <div class="page-header"><h1>{{ 'Интеграции с внешними сервисами' | t }}</h1>
        <button mat-icon-button (click)="loadAll()" [attr.aria-label]="'Обновить' | t"><mat-icon>refresh</mat-icon></button></div>
      <mat-tab-group>
        <mat-tab [label]="'Подключения' | t">
          <div class="grid grid-2 tabbody">
            @for (c of connectors(); track c.id) {
              <div class="card conn">
                <div class="row">
                  <mat-icon class="ic">{{ icon(c.type) }}</mat-icon>
                  <mat-form-field class="grow"><mat-label>{{ 'Название' | t }}</mat-label><input matInput [(ngModel)]="c.name" /></mat-form-field>
                  <mat-slide-toggle [(ngModel)]="c.enabled">{{ 'Включено' | t }}</mat-slide-toggle>
                </div>
                <div class="row small muted">
                  {{ 'Последний обмен' | t }}: {{ c.lastUsedAt ? (c.lastUsedAt | date: 'dd.MM.yyyy HH:mm') : '—' }}
                  @if (c.lastStatus) { <span class="chip" [class]="'chip ' + (c.lastStatus | statusClass)">{{ c.lastStatus }}</span> }
                </div>
                <div class="form-grid">
                  @for (f of fields(c.type); track f.key) {
                    <mat-form-field><mat-label>{{ f.label | t }}</mat-label><input matInput [(ngModel)]="c.settings[f.key]" /></mat-form-field>
                  }
                  <mat-form-field>
                    <mat-label>{{ secretLabel(c.type) | t }}</mat-label>
                    <input matInput type="password" autocomplete="new-password" [(ngModel)]="secrets[c.id]"
                           [placeholder]="c.hasSecret ? '•••••• (' + ('сохранён' | t) + ')' : ('не задан' | t)" />
                    <mat-hint>{{ 'Хранится в зашифрованном виде, не отображается' | t }}</mat-hint>
                  </mat-form-field>
                </div>
                <div class="row actions">
                  @if (c.type !== 'ONLINE_KASSA' && c.type !== 'MARKETPLACE') {
                    <mat-form-field class="to"><mat-label>{{ 'Тестовый получатель' | t }}</mat-label><input matInput [(ngModel)]="testTo[c.id]" /></mat-form-field>
                    <button mat-stroked-button (click)="test(c)"><mat-icon>send</mat-icon> {{ 'Тест' | t }}</button>
                  }
                  @if (c.type === 'MARKETPLACE') {
                    <button mat-stroked-button (click)="simulate()"><mat-icon>download</mat-icon> {{ 'Загрузить тестовый заказ' | t }}</button>
                  }
                  <span class="spacer"></span>
                  <button mat-flat-button color="primary" (click)="save(c)">{{ 'Сохранить' | t }}</button>
                </div>
              </div>
            }
          </div>
        </mat-tab>
        <mat-tab [label]="'Журнал обмена' | t">
          <div class="card tabbody">
            <table mat-table [dataSource]="logs()" class="data">
              <ng-container matColumnDef="time"><th mat-header-cell *matHeaderCellDef>{{ 'Время' | t }}</th>
                <td mat-cell *matCellDef="let l">{{ l.createdAt | date: 'dd.MM HH:mm:ss' }}</td></ng-container>
              <ng-container matColumnDef="type"><th mat-header-cell *matHeaderCellDef>{{ 'Канал' | t }}</th>
                <td mat-cell *matCellDef="let l"><mat-icon inline>{{ icon(l.connectorType) }}</mat-icon> {{ l.connectorType }} · {{ (l.direction === 'IN' ? 'входящий' : 'исходящий') | t }}</td></ng-container>
              <ng-container matColumnDef="status"><th mat-header-cell *matHeaderCellDef>{{ 'Результат' | t }}</th>
                <td mat-cell *matCellDef="let l"><span class="chip" [class]="'chip ' + (l.status | statusClass)">{{ l.status }}</span></td></ng-container>
              <ng-container matColumnDef="details"><th mat-header-cell *matHeaderCellDef>{{ 'Детали' | t }}</th>
                <td mat-cell *matCellDef="let l" class="details"><span class="mono small">{{ l.reference }}</span>
                  <div class="small">{{ l.error || l.response || l.request }}</div></td></ng-container>
              <ng-container matColumnDef="ms"><th mat-header-cell *matHeaderCellDef class="num">{{ 'мс' | t }}</th>
                <td mat-cell *matCellDef="let l" class="num">{{ l.durationMs }}</td></ng-container>
              <tr mat-header-row *matHeaderRowDef="logCols"></tr>
              <tr mat-row *matRowDef="let row; columns: logCols"></tr>
            </table>
            @if (!logs().length) { <div class="empty">{{ 'Журнал пуст' | t }}</div> }
          </div>
        </mat-tab>
        <mat-tab [label]="'Фискальные чеки' | t">
          <div class="card tabbody">
            <table mat-table [dataSource]="receipts()" class="data">
              <ng-container matColumnDef="time"><th mat-header-cell *matHeaderCellDef>{{ 'Время' | t }}</th>
                <td mat-cell *matCellDef="let r">{{ r.createdAt | date: 'dd.MM.yyyy HH:mm' }}</td></ng-container>
              <ng-container matColumnDef="doc"><th mat-header-cell *matHeaderCellDef>{{ 'Заказ / счёт' | t }}</th>
                <td mat-cell *matCellDef="let r" class="mono">{{ r.orderNumber }}<div class="small">{{ r.invoiceNumber }}</div></td></ng-container>
              <ng-container matColumnDef="method"><th mat-header-cell *matHeaderCellDef>{{ 'Оплата' | t }}</th>
                <td mat-cell *matCellDef="let r">{{ r.paymentMethod | label: PAYMENT_METHOD }}</td></ng-container>
              <ng-container matColumnDef="amount"><th mat-header-cell *matHeaderCellDef class="num">{{ 'Сумма' | t }}</th>
                <td mat-cell *matCellDef="let r" class="num">{{ r.amount | money }}</td></ng-container>
              <ng-container matColumnDef="fiscal"><th mat-header-cell *matHeaderCellDef>{{ 'Фискальный признак' | t }}</th>
                <td mat-cell *matCellDef="let r"><span class="mono">{{ r.fiscalNumber }}</span>
                  <span class="chip" [class]="'chip ' + (r.status | statusClass)">{{ r.status }}</span></td></ng-container>
              <tr mat-header-row *matHeaderRowDef="receiptCols"></tr>
              <tr mat-row *matRowDef="let row; columns: receiptCols"></tr>
            </table>
            @if (!receipts().length) { <div class="empty">{{ 'Чеков пока нет. Они формируются при оплате наличными, картой или Kaspi QR.' | t }}</div> }
          </div>
        </mat-tab>
      </mat-tab-group>
    </div>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .tabbody { margin-top: 16px; }
    .conn .ic { color: var(--bf-primary); } .grow { flex: 1; }
    .actions { margin-top: 8px; } .to { width: 220px; }
    .details { max-width: 520px; word-break: break-word; }
  `]
})
export class IntegrationsComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly PAYMENT_METHOD = PAYMENT_METHOD;
  readonly connectors = signal<Connector[]>([]);
  readonly logs = signal<IntegrationLog[]>([]);
  readonly receipts = signal<FiscalReceipt[]>([]);
  readonly logCols = ['time', 'type', 'status', 'details', 'ms'];
  readonly receiptCols = ['time', 'doc', 'method', 'amount', 'fiscal'];
  readonly secrets: Record<number, string> = {};
  readonly testTo: Record<number, string> = {};

  ngOnInit(): void {
    this.loadAll();
  }

  loadAll(): void {
    this.api.get<Connector[]>('/integrations/connectors').subscribe({ next: c => this.connectors.set(c), error: this.api.fail });
    this.api.get<Page<IntegrationLog>>('/integrations/logs', { size: 100 }).subscribe(p => this.logs.set(p.content));
    this.api.get<FiscalReceipt[]>('/integrations/receipts').subscribe(r => this.receipts.set(r));
  }

  fields(type: string): SettingField[] { return SETTINGS[type] ?? []; }
  secretLabel(type: string): string { return SECRET_LABEL[type] ?? 'Секрет'; }
  icon(type: string): string { return ICONS[type] ?? 'hub'; }

  save(c: Connector): void {
    this.api.put<Connector>(`/integrations/connectors/${c.id}`,
      { name: c.name, enabled: c.enabled, settings: c.settings, secret: this.secrets[c.id] || null, clearSecret: false })
      .subscribe({
        next: u => { this.connectors.update(l => l.map(x => x.id === u.id ? u : x)); this.secrets[c.id] = ''; this.api.ok('Подключение сохранено'); },
        error: this.api.fail
      });
  }

  test(c: Connector): void {
    this.api.post<IntegrationLog>(`/integrations/connectors/${c.id}/test`, { to: this.testTo[c.id] ?? '' }).subscribe({
      next: l => {
        l.status === 'FAILED' ? this.api.error('Ошибка: ' + l.error) : this.api.ok('Результат: ' + l.status);
        this.loadAll();
      },
      error: this.api.fail
    });
  }

  simulate(): void {
    this.api.post<{ number: string }>('/integrations/marketplace/simulate').subscribe({
      next: o => { this.api.ok('Импортирован заказ ' + o.number); this.loadAll(); }, error: this.api.fail
    });
  }
}
