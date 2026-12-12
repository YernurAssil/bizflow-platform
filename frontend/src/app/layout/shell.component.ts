import { Component, OnDestroy, OnInit, computed, inject, signal, ChangeDetectionStrategy } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatListModule } from '@angular/material/list';
import { MatIconModule } from '@angular/material/icon';
import { MatButtonModule } from '@angular/material/button';
import { MatMenuModule } from '@angular/material/menu';
import { MatBadgeModule } from '@angular/material/badge';
import { MatTooltipModule } from '@angular/material/tooltip';
import { BreakpointObserver } from '@angular/cdk/layout';
import { AuthService } from '../core/auth.service';
import { ApiService } from '../core/api.service';
import { ProcessTask } from '../core/models';
import { ROLE } from '../core/labels';
import { PreferencesService, TranslatePipe } from '../core/preferences';

interface MenuItem { path: string; label: string; icon: string; permission?: string; }
interface MenuGroup { title: string; items: MenuItem[]; }

@Component({
    selector: 'app-shell',
    imports: [TranslatePipe, RouterOutlet, RouterLink, RouterLinkActive, MatSidenavModule, MatToolbarModule, MatListModule, MatIconModule,
        MatButtonModule, MatMenuModule, MatBadgeModule, MatTooltipModule],
    template: `
    <mat-sidenav-container class="container">
      <mat-sidenav [mode]="mobile() ? 'over' : 'side'" [opened]="!mobile() || menuOpen()" (closedStart)="menuOpen.set(false)" class="nav">
        <div class="brand" routerLink="/dashboard">
          <img src="favicon.svg" alt="" width="28" height="28" />
          <div><div class="name">BizFlow</div><div class="tag">{{ 'бизнес-процессы МСП' | t }}</div></div>
        </div>
        @for (g of menu(); track g.title) {
          <div class="group">{{ g.title | t }}</div>
          <mat-nav-list>
            @for (m of g.items; track m.path) {
              <a mat-list-item [routerLink]="m.path" routerLinkActive="active" (click)="mobile() && menuOpen.set(false)">
                <mat-icon matListItemIcon>{{ m.icon }}</mat-icon>
                <span matListItemTitle>{{ m.label | t }}</span>
              </a>
            }
          </mat-nav-list>
        }
      </mat-sidenav>
      <mat-sidenav-content>
        <mat-toolbar class="top">
          @if (mobile()) { <button mat-icon-button (click)="menuOpen.set(true)" [attr.aria-label]="'Меню' | t"><mat-icon>menu</mat-icon></button> }
          <span class="spacer"></span>
          <div class="lang" role="group" [attr.aria-label]="'Язык интерфейса' | t">
            <button type="button" [class.on]="prefs.lang() === 'kk'" (click)="prefs.setLang('kk')">ҚАЗ</button>
            <button type="button" [class.on]="prefs.lang() === 'ru'" (click)="prefs.setLang('ru')">РУС</button>
          </div>
          <button mat-icon-button (click)="prefs.toggleTheme()"
                  [matTooltip]="(prefs.theme() === 'dark' ? 'Светлая тема' : 'Тёмная тема') | t"
                  [attr.aria-label]="(prefs.theme() === 'dark' ? 'Светлая тема' : 'Тёмная тема') | t">
            <mat-icon>{{ prefs.theme() === 'dark' ? 'light_mode' : 'dark_mode' }}</mat-icon>
          </button>
          <button mat-icon-button routerLink="/tasks" [matTooltip]="'Мои задачи и согласования' | t"
                  [matBadge]="tasks() || null" matBadgeColor="warn" [attr.aria-label]="'Задачи' | t">
            <mat-icon>assignment_turned_in</mat-icon>
          </button>
          <button mat-button [matMenuTriggerFor]="userMenu" class="user">
            <mat-icon>account_circle</mat-icon>
            <span class="uname">{{ auth.user()?.fullName }}</span>
            <span class="role">{{ roleName() }}</span>
          </button>
          <mat-menu #userMenu="matMenu">
            <button mat-menu-item routerLink="/profile"><mat-icon>key</mat-icon>{{ 'Профиль и пароль' | t }}</button>
            <button mat-menu-item (click)="auth.logout()"><mat-icon>logout</mat-icon>{{ 'Выйти' | t }}</button>
          </mat-menu>
        </mat-toolbar>
        <router-outlet />
      </mat-sidenav-content>
    </mat-sidenav-container>`,
    changeDetection: ChangeDetectionStrategy.Eager,
    styles: [`
    .container { height: 100vh; }
    .nav { width: 268px; border-right: 1px solid var(--bf-border); background: var(--bf-surface); }
    .brand { display: flex; gap: 10px; align-items: center; padding: 16px; cursor: pointer; }
    .brand .name { font-weight: 600; font-size: 17px; color: var(--bf-primary); }
    .brand .tag { font-size: 11px; color: var(--bf-muted); }
    .group { font-size: 11px; text-transform: uppercase; letter-spacing: .04em; color: var(--bf-muted); padding: 10px 16px 0; }
    mat-nav-list { padding-top: 0; }
    mat-nav-list a { --mdc-list-list-item-label-text-size: 14px; --mdc-list-list-item-one-line-container-height: 44px; }
    a.active { background: var(--bf-primary-soft); }
    a.active mat-icon, a.active span { color: var(--bf-primary) !important; }
    .top { background: var(--bf-surface); border-bottom: 1px solid var(--bf-border); height: 56px; position: sticky; top: 0; z-index: 5; }
    .lang { display: inline-flex; border: 1px solid var(--bf-border); border-radius: 16px; overflow: hidden; margin-right: 4px; }
    .lang button { border: 0; background: transparent; color: var(--bf-muted); font: 500 12px/26px Roboto, sans-serif;
      padding: 0 10px; cursor: pointer; }
    .lang button.on { background: var(--bf-primary-soft); color: var(--bf-primary); }
    .lang button:focus-visible { outline: 2px solid var(--bf-primary); outline-offset: -2px; }
    .user { display: flex; align-items: center; gap: 6px; }
    .uname { margin: 0 6px; }
    .role { font-size: 12px; color: var(--bf-muted); }
    @media (max-width: 700px) { .uname, .role { display: none; } }
  `]
})
export class ShellComponent implements OnInit, OnDestroy {
  readonly auth = inject(AuthService);
  readonly prefs = inject(PreferencesService);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);
  readonly mobile = signal(false);
  readonly menuOpen = signal(false);
  readonly tasks = signal(0);
  private timer?: ReturnType<typeof setInterval>;

  private readonly groups: MenuGroup[] = [
    { title: 'Главное', items: [
      { path: '/dashboard', label: 'Дашборд', icon: 'space_dashboard' },
      { path: '/tasks', label: 'Мои задачи', icon: 'assignment_turned_in' }] },
    { title: 'Клиенты и продажи', items: [
      { path: '/clients', label: 'Клиенты', icon: 'groups', permission: 'CLIENT_READ' },
      { path: '/deals', label: 'Воронка продаж', icon: 'view_kanban', permission: 'CLIENT_READ' },
      { path: '/orders', label: 'Заказы', icon: 'receipt_long', permission: 'ORDER_READ' },
      { path: '/invoices', label: 'Счета и оплаты', icon: 'payments', permission: 'ORDER_READ' }] },
    { title: 'Склад', items: [
      { path: '/products', label: 'Номенклатура', icon: 'inventory_2', permission: 'INVENTORY_READ' },
      { path: '/stock', label: 'Остатки', icon: 'warehouse', permission: 'INVENTORY_READ' },
      { path: '/movements', label: 'Движения', icon: 'swap_horiz', permission: 'INVENTORY_READ' },
      { path: '/stocktakes', label: 'Инвентаризация', icon: 'fact_check', permission: 'INVENTORY_READ' }] },
    { title: 'Закупки', items: [
      { path: '/suppliers', label: 'Поставщики', icon: 'local_shipping', permission: 'PURCHASE_READ' },
      { path: '/purchase-requests', label: 'Заявки на закупку', icon: 'request_quote', permission: 'PURCHASE_READ' },
      { path: '/purchase-orders', label: 'Заказы поставщикам', icon: 'shopping_cart', permission: 'PURCHASE_READ' }] },
    { title: 'Бизнес-процессы', items: [
      { path: '/workflows', label: 'Конструктор процессов', icon: 'account_tree', permission: 'WORKFLOW_READ' },
      { path: '/process-instances', label: 'Мониторинг процессов', icon: 'monitor_heart', permission: 'WORKFLOW_READ' }] },
    { title: 'Аналитика', items: [
      { path: '/reports', label: 'Отчёты', icon: 'summarize', permission: 'REPORT_READ' },
      { path: '/kpi', label: 'Настройка KPI', icon: 'tune', permission: 'REPORT_ADMIN' },
      { path: '/roi', label: 'Калькулятор ROI', icon: 'calculate' }] },
    { title: 'Администрирование', items: [
      { path: '/integrations', label: 'Интеграции', icon: 'hub', permission: 'INTEGRATION_ADMIN' },
      { path: '/users', label: 'Пользователи и роли', icon: 'manage_accounts', permission: 'USER_ADMIN' }] }
  ];

  readonly menu = computed(() => {
    this.auth.user();
    return this.groups
      .map(g => ({ ...g, items: g.items.filter(i => !i.permission || this.auth.has(i.permission)) }))
      .filter(g => g.items.length > 0);
  });

  readonly roleName = computed(() => (this.auth.user()?.roles ?? []).map(r => this.prefs.t(ROLE[r] ?? r)).join(', '));

  constructor() {
    inject(BreakpointObserver).observe('(max-width: 900px)').subscribe(r => this.mobile.set(r.matches));
  }

  ngOnInit(): void {
    this.loadTasks();
    this.timer = setInterval(() => this.loadTasks(), 60_000);
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  loadTasks(): void {
    this.api.get<ProcessTask[]>('/tasks').subscribe({ next: t => this.tasks.set(t.length), error: () => this.tasks.set(0) });
  }
}
