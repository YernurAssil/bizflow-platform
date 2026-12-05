import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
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

interface MenuItem { path: string; label: string; icon: string; permission?: string; }
interface MenuGroup { title: string; items: MenuItem[]; }

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatSidenavModule, MatToolbarModule, MatListModule, MatIconModule,
    MatButtonModule, MatMenuModule, MatBadgeModule, MatTooltipModule],
  template: `
    <mat-sidenav-container class="container">
      <mat-sidenav [mode]="mobile() ? 'over' : 'side'" [opened]="!mobile() || menuOpen()" (closedStart)="menuOpen.set(false)" class="nav">
        <div class="brand" routerLink="/dashboard">
          <img src="favicon.svg" alt="" width="28" height="28" />
          <div><div class="name">BizFlow</div><div class="tag">бизнес-процессы МСП</div></div>
        </div>
        @for (g of menu(); track g.title) {
          <div class="group">{{ g.title }}</div>
          <mat-nav-list>
            @for (m of g.items; track m.path) {
              <a mat-list-item [routerLink]="m.path" routerLinkActive="active" (click)="mobile() && menuOpen.set(false)">
                <mat-icon matListItemIcon>{{ m.icon }}</mat-icon>
                <span matListItemTitle>{{ m.label }}</span>
              </a>
            }
          </mat-nav-list>
        }
      </mat-sidenav>
      <mat-sidenav-content>
        <mat-toolbar class="top">
          @if (mobile()) { <button mat-icon-button (click)="menuOpen.set(true)" aria-label="Меню"><mat-icon>menu</mat-icon></button> }
          <span class="spacer"></span>
          <button mat-icon-button routerLink="/tasks" matTooltip="Мои задачи и согласования"
                  [matBadge]="tasks() || null" matBadgeColor="warn" aria-label="Задачи">
            <mat-icon>assignment_turned_in</mat-icon>
          </button>
          <button mat-button [matMenuTriggerFor]="userMenu" class="user">
            <mat-icon>account_circle</mat-icon>
            <span class="uname">{{ auth.user()?.fullName }}</span>
            <span class="role">{{ roleName() }}</span>
          </button>
          <mat-menu #userMenu="matMenu">
            <button mat-menu-item routerLink="/profile"><mat-icon>key</mat-icon>Профиль и пароль</button>
            <button mat-menu-item (click)="auth.logout()"><mat-icon>logout</mat-icon>Выйти</button>
          </mat-menu>
        </mat-toolbar>
        <router-outlet />
      </mat-sidenav-content>
    </mat-sidenav-container>`,
  styles: [`
    .container { height: 100vh; }
    .nav { width: 248px; border-right: 1px solid var(--bf-border); background: #fff; }
    .brand { display: flex; gap: 10px; align-items: center; padding: 16px; cursor: pointer; }
    .brand .name { font-weight: 600; font-size: 17px; color: var(--bf-primary); }
    .brand .tag { font-size: 11px; color: var(--bf-muted); }
    .group { font-size: 11px; text-transform: uppercase; letter-spacing: .04em; color: var(--bf-muted); padding: 10px 16px 0; }
    mat-nav-list { padding-top: 0; }
    a.active { background: var(--bf-primary-soft); }
    a.active mat-icon, a.active span { color: var(--bf-primary) !important; }
    .top { background: #fff; border-bottom: 1px solid var(--bf-border); height: 56px; position: sticky; top: 0; z-index: 5; }
    .user { display: flex; align-items: center; gap: 6px; }
    .uname { margin: 0 6px; }
    .role { font-size: 12px; color: var(--bf-muted); }
    @media (max-width: 700px) { .uname, .role { display: none; } }
  `]
})
export class ShellComponent implements OnInit, OnDestroy {
  readonly auth = inject(AuthService);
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

  readonly roleName = computed(() => (this.auth.user()?.roles ?? []).map(r => ROLE[r] ?? r).join(', '));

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
