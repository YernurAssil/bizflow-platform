import { Routes } from '@angular/router';
import { authGuard, permissionGuard } from './core/guards';
import { ShellComponent } from './layout/shell.component';

const page = (permission?: string) => ({ canActivate: [permissionGuard], data: { permission } });

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./pages/login.component').then(m => m.LoginComponent) },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      { path: 'dashboard', loadComponent: () => import('./pages/dashboard.component').then(m => m.DashboardComponent) },
      { path: 'tasks', loadComponent: () => import('./pages/workflow/tasks.component').then(m => m.TasksComponent) },
      // CRM
      { path: 'clients', ...page('CLIENT_READ'), loadComponent: () => import('./pages/crm/clients.component').then(m => m.ClientsComponent) },
      { path: 'clients/:id', ...page('CLIENT_READ'), loadComponent: () => import('./pages/crm/client-detail.component').then(m => m.ClientDetailComponent) },
      { path: 'deals', ...page('CLIENT_READ'), loadComponent: () => import('./pages/crm/deals.component').then(m => m.DealsComponent) },
      // Продажи
      { path: 'orders', ...page('ORDER_READ'), loadComponent: () => import('./pages/orders/orders.component').then(m => m.OrdersComponent) },
      { path: 'orders/new', ...page('ORDER_WRITE'), loadComponent: () => import('./pages/orders/order-form.component').then(m => m.OrderFormComponent) },
      { path: 'orders/:id/edit', ...page('ORDER_WRITE'), loadComponent: () => import('./pages/orders/order-form.component').then(m => m.OrderFormComponent) },
      { path: 'orders/:id', ...page('ORDER_READ'), loadComponent: () => import('./pages/orders/order-detail.component').then(m => m.OrderDetailComponent) },
      { path: 'invoices', ...page('ORDER_READ'), loadComponent: () => import('./pages/orders/invoices.component').then(m => m.InvoicesComponent) },
      // Склад
      { path: 'products', ...page('INVENTORY_READ'), loadComponent: () => import('./pages/inventory/products.component').then(m => m.ProductsComponent) },
      { path: 'stock', ...page('INVENTORY_READ'), loadComponent: () => import('./pages/inventory/stock.component').then(m => m.StockComponent) },
      { path: 'movements', ...page('INVENTORY_READ'), loadComponent: () => import('./pages/inventory/movements.component').then(m => m.MovementsComponent) },
      { path: 'stocktakes', ...page('INVENTORY_READ'), loadComponent: () => import('./pages/inventory/stocktakes.component').then(m => m.StocktakesComponent) },
      // Закупки
      { path: 'suppliers', ...page('PURCHASE_READ'), loadComponent: () => import('./pages/procurement/suppliers.component').then(m => m.SuppliersComponent) },
      { path: 'purchase-requests', ...page('PURCHASE_READ'), loadComponent: () => import('./pages/procurement/purchase-requests.component').then(m => m.PurchaseRequestsComponent) },
      { path: 'purchase-orders', ...page('PURCHASE_READ'), loadComponent: () => import('./pages/procurement/purchase-orders.component').then(m => m.PurchaseOrdersComponent) },
      // Бизнес-процессы
      { path: 'workflows', ...page('WORKFLOW_READ'), loadComponent: () => import('./pages/workflow/workflows.component').then(m => m.WorkflowsComponent) },
      { path: 'workflows/new', ...page('WORKFLOW_ADMIN'), loadComponent: () => import('./pages/workflow/workflow-editor.component').then(m => m.WorkflowEditorComponent) },
      { path: 'workflows/:id', ...page('WORKFLOW_READ'), loadComponent: () => import('./pages/workflow/workflow-editor.component').then(m => m.WorkflowEditorComponent) },
      { path: 'process-instances', ...page('WORKFLOW_READ'), loadComponent: () => import('./pages/workflow/instances.component').then(m => m.InstancesComponent) },
      { path: 'process-instances/:id', ...page('WORKFLOW_READ'), loadComponent: () => import('./pages/workflow/instance-detail.component').then(m => m.InstanceDetailComponent) },
      // Аналитика
      { path: 'reports', ...page('REPORT_READ'), loadComponent: () => import('./pages/reports/reports.component').then(m => m.ReportsComponent) },
      { path: 'kpi', ...page('REPORT_ADMIN'), loadComponent: () => import('./pages/reports/kpi-settings.component').then(m => m.KpiSettingsComponent) },
      { path: 'roi', loadComponent: () => import('./pages/reports/roi.component').then(m => m.RoiComponent) },
      // Администрирование
      { path: 'integrations', ...page('INTEGRATION_ADMIN'), loadComponent: () => import('./pages/admin/integrations.component').then(m => m.IntegrationsComponent) },
      { path: 'users', ...page('USER_ADMIN'), loadComponent: () => import('./pages/admin/users.component').then(m => m.UsersComponent) },
      { path: 'profile', loadComponent: () => import('./pages/admin/profile.component').then(m => m.ProfileComponent) }
    ]
  },
  { path: '**', redirectTo: '' }
];
