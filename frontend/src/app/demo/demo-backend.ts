import { Injectable } from '@angular/core';
import { HttpBackend, HttpErrorResponse, HttpEvent, HttpHeaders, HttpRequest, HttpResponse, HttpXhrBackend } from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, delay, of, throwError } from 'rxjs';
import {
  Client, Deal, GraphEdge, GraphNode, Interaction, Invoice, KpiDefinition, KpiValue, Movement, Order, ProcessDefinition,
  ProcessGraph, ProcessTask, Product, PurchaseOrder, PurchaseRequest, RoiInput, Stocktake, Supplier, User
} from '../core/models';
import * as D from './demo-data';
import { toKazakh } from './demo-kk';

type Json = any;
type Params = URLSearchParams;

/** Ошибка API в том же виде, что у настоящих сервисов ({ message }). */
class ApiError extends Error {
  constructor(readonly status: number, message: string) { super(message); }
}

/**
 * «Сервер» демо-режима: обрабатывает запросы /api/* в браузере, данные живут в памяти вкладки.
 * Подключается вместо HttpBackend только в сборке `--configuration demo`; в обычной сборке его нет.
 * Логика повторяет настоящие сервисы в упрощённом виде: статусы заказов, остатки, счета, процессы.
 */
@Injectable()
export class DemoBackend implements HttpBackend {
  private readonly xhr = inject(HttpXhrBackend);
  private readonly db = createDb();

  handle(req: HttpRequest<unknown>): Observable<HttpEvent<unknown>> {
    const url = new URL(req.urlWithParams, location.origin);
    const path = url.pathname.replace(/^.*?\/api\//, '/');
    if (!url.pathname.includes('/api/')) {
      return this.xhr.handle(req);
    }
    try {
      const raw = route(this.db, req.method, path, url.searchParams, req.body);
      // интерфейс на казахском — демо-данные тоже (кроме процессов в редакторе: их сохраняют обратно как есть)
      const kk = document.documentElement.lang === 'kk' && !(req.method !== 'GET' && path.startsWith('/workflows'));
      const body = kk ? toKazakh(raw) : raw;
      if (req.responseType === 'blob') {
        return throwError(() => this.blobError(req, 501, 'В демо-режиме печатные формы не формируются. В полной версии JasperReports создаёт PDF и XLSX.'));
      }
      return of(new HttpResponse({ status: 200, body, url: req.url })).pipe(delay(120));
    } catch (e) {
      const status = e instanceof ApiError ? e.status : 500;
      const message = e instanceof Error ? e.message : 'Ошибка демо-режима';
      if (req.responseType === 'blob') {
        return throwError(() => this.blobError(req, status, message));
      }
      return throwError(() => new HttpErrorResponse({ status, error: { status, message }, url: req.url }));
    }
  }

  private blobError(req: HttpRequest<unknown>, status: number, message: string): HttpErrorResponse {
    return new HttpErrorResponse({
      status, url: req.url, headers: new HttpHeaders({ 'Content-Type': 'application/json' }),
      error: new Blob([JSON.stringify({ status, message })], { type: 'application/json' })
    });
  }
}

// =============================== хранилище ===============================

function createDb() {
  const { products, stock } = D.seedProducts();
  const { orders, history } = D.seedOrders(products);
  const invoices = D.seedInvoices(orders);
  const purchases = D.seedPurchases(products);
  const proc = D.seedInstances(orders, purchases.requests);
  const db = {
    users: structuredClone(D.USERS), roles: structuredClone(D.ROLES), warehouses: structuredClone(D.WAREHOUSES),
    categories: structuredClone(D.CATEGORIES), products, stock, clients: structuredClone(D.CLIENTS),
    interactions: structuredClone(D.INTERACTIONS), deals: structuredClone(D.DEALS), orders, history, invoices,
    movements: D.seedMovements(products), stocktakes: [] as Stocktake[], suppliers: structuredClone(D.SUPPLIERS),
    requests: purchases.requests, purchaseOrders: purchases.orders, workflows: D.seedWorkflows(),
    instances: proc.instances, tasks: proc.tasks, kpis: structuredClone(D.KPI_DEFINITIONS),
    connectors: structuredClone(D.CONNECTORS), logs: D.seedLogs(), receipts: D.seedReceipts(invoices),
    templates: structuredClone(D.REPORT_TEMPLATES),
    audit: D.USERS.map((u, i) => ({ id: i + 1, username: u.username, event: 'LOGIN_SUCCESS', ipAddress: '10.0.0.' + (12 + i), createdAt: u.lastLoginAt! })),
    seq: 1000
  };
  recalcProducts(db);
  return db;
}
type Db = ReturnType<typeof createDb>;

const nextId = (db: Db) => ++db.seq;

function recalcProducts(db: Db): void {
  for (const p of db.products) {
    const cells = db.stock.filter(s => s.productId === p.id);
    p.totalQuantity = cells.reduce((s, c) => s + c.quantity, 0);
    p.available = cells.reduce((s, c) => s + c.quantity - c.reserved, 0);
    p.lowStock = p.available < p.minStock;
  }
}

function cell(db: Db, productId: number, warehouseId: number) {
  let c = db.stock.find(s => s.productId === productId && s.warehouseId === warehouseId);
  if (!c) {
    c = { productId, warehouseId, quantity: 0, reserved: 0 };
    db.stock.push(c);
  }
  return c;
}

// =============================== маршруты ===============================

function route(db: Db, method: string, path: string, q: Params, body: Json): Json {
  const seg = path.split('/').filter(Boolean);
  const id = Number(seg[1]);
  const key = `${method} /${seg[0]}${seg.length > 1 ? (isNaN(id) ? '/' + seg[1] : '/:id') : ''}${seg.length > 2 ? '/' + seg.slice(2).join('/') : ''}`;

  switch (key) {
    // ---- вход ----
    case 'POST /auth/login': return login(db, body?.username);
    case 'POST /auth/refresh': return login(db, String(body?.refreshToken ?? '').replace('demo:', ''));
    case 'GET /auth/me': return db.users[1];
    case 'POST /auth/change-password': return null;

    // ---- пользователи и роли ----
    case 'GET /users': return page(db.users, q, ['username', 'fullName']);
    case 'GET /users/audit': return page([...db.audit].reverse(), q);
    case 'POST /users': return saveUser(db, undefined, body);
    case 'PUT /users/:id': return saveUser(db, id, body);
    case 'POST /users/:id/reset-password': return null;
    case 'POST /users/:id/unlock': { const u = find(db.users, id); u.locked = false; return null; }
    case 'GET /roles': return db.roles;
    case 'GET /roles/permissions': return D.ALL_PERMISSIONS;
    case 'PUT /roles/:id/permissions': { const r = find(db.roles, id); r.permissions = body.permissions; return r; }

    // ---- дашборд и KPI ----
    case 'GET /dashboard': return dashboard(db);
    case 'GET /kpi': return db.kpis;
    case 'GET /kpi/metrics': return D.KPI_METRICS;
    case 'GET /kpi/values': return kpiValues(db);
    case 'POST /kpi': { const k: KpiDefinition = { ...body, id: nextId(db) }; db.kpis.push(k); return k; }
    case 'PUT /kpi/:id': { const i = db.kpis.findIndex(k => k.id === id); db.kpis[i] = { ...body, id }; return db.kpis[i]; }
    case 'DELETE /kpi/:id': db.kpis = db.kpis.filter(k => k.id !== id); return null;

    // ---- CRM ----
    case 'GET /clients': return page(db.clients.filter(c => match(c, q, 'segment') && match(c, q, 'status')), q, ['name', 'iinBin', 'phone', 'email']);
    case 'GET /clients/:id': return find(db.clients, id);
    case 'POST /clients': return saveClient(db, undefined, body);
    case 'PUT /clients/:id': return saveClient(db, id, body);
    case 'GET /clients/:id/interactions': return db.interactions.filter(i => i.clientId === id).sort(byDateDesc('occurredAt'));
    case 'POST /clients/:id/interactions': {
      const it: Interaction = { id: nextId(db), clientId: id, ...body, occurredAt: new Date().toISOString(), createdBy: 'manager' };
      db.interactions.push(it); return it;
    }
    case 'POST /clients/import': return importResult(q, 'клиент');
    case 'GET /deals': return db.deals;
    case 'GET /deals/funnel': return funnel(db);
    case 'POST /deals': {
      const client = find(db.clients, body.clientId);
      const d: Deal = { id: nextId(db), ...body, clientName: client.name, stage: body.stage ?? 'NEW', probability: 10, ownerUsername: 'manager', createdAt: new Date().toISOString() };
      db.deals.push(d); return d;
    }
    case 'PATCH /deals/:id/stage': {
      const d = find(db.deals, id);
      d.stage = body.stage;
      d.probability = ({ NEW: 10, QUALIFIED: 25, PROPOSAL: 50, NEGOTIATION: 75, WON: 100, LOST: 0 } as Record<string, number>)[d.stage] ?? d.probability;
      d.lostReason = body.lostReason ?? undefined;
      d.closedAt = ['WON', 'LOST'].includes(d.stage) ? new Date().toISOString() : undefined;
      return d;
    }

    // ---- склад ----
    case 'GET /products': return page(db.products.filter(p => match(p, q, 'categoryId') && (q.get('active') !== 'true' || p.active)), q, ['name', 'sku', 'barcode']);
    case 'GET /products/:id': return find(db.products, id);
    case 'GET /products/categories': return db.categories;
    case 'POST /products/categories': { const c = { id: nextId(db), name: body.name }; db.categories.push(c); return c; }
    case 'POST /products': return saveProduct(db, undefined, body);
    case 'PUT /products/:id': return saveProduct(db, id, body);
    case 'POST /products/import': return importResult(q, 'товар');
    case 'GET /warehouses': return db.warehouses;
    case 'GET /stock': return stockRows(db, q);
    case 'GET /movements': return page(db.movements.filter(m => match(m, q, 'type')), q);
    case 'POST /movements': return move(db, body);
    case 'GET /stocktakes': return db.stocktakes;
    case 'GET /stocktakes/:id': return find(db.stocktakes, id);
    case 'POST /stocktakes': return newStocktake(db, body.warehouseId);
    case 'PUT /stocktakes/:id/count': {
      const st = find(db.stocktakes, id);
      for (const l of body.lines ?? []) {
        const line = st.lines.find(x => x.id === l.id || x.productId === l.productId);
        if (line) { line.actualQty = l.actualQty; line.difference = (l.actualQty ?? line.expectedQty) - line.expectedQty; }
      }
      return st;
    }
    case 'POST /stocktakes/:id/complete': {
      const st = find(db.stocktakes, id);
      for (const l of st.lines) {
        if (l.actualQty != null) { cell(db, l.productId, st.warehouseId).quantity = l.actualQty; }
      }
      st.status = 'COMPLETED'; st.completedAt = new Date().toISOString(); recalcProducts(db); return st;
    }
    case 'POST /stocktakes/:id/cancel': { const st = find(db.stocktakes, id); st.status = 'CANCELLED'; return st; }

    // ---- заказы и счета ----
    case 'GET /orders': return page(db.orders.filter(o => match(o, q, 'status') && match(o, q, 'paymentStatus')).sort(byDateDesc('createdAt')).map(listItem), q, ['number', 'clientName']);
    case 'GET /orders/:id': return find(db.orders, id);
    case 'GET /orders/:id/history': return db.history[id] ?? [];
    case 'GET /orders/:id/invoice': {
      const inv = db.invoices.find(i => i.orderId === id);
      if (!inv) { throw new ApiError(404, 'Счёт по заказу не выставлен'); }
      return inv;
    }
    case 'POST /orders': return saveOrder(db, undefined, body);
    case 'PUT /orders/:id': return saveOrder(db, id, body);
    case 'POST /orders/:id/status': return setStatus(db, find(db.orders, id), body.status, body.comment);
    case 'POST /orders/:id/cancel': { const o = find(db.orders, id); o.cancelReason = body.reason; return setStatus(db, o, 'CANCELLED', body.reason); }
    case 'POST /orders/:id/invoice': return issueInvoice(db, find(db.orders, id));
    case 'GET /invoices': return [...db.invoices].sort(byDateDesc('issueDate'));
    case 'GET /invoices/:id': return find(db.invoices, id);
    case 'POST /invoices/:id/payments': return pay(db, find(db.invoices, id), body);

    // ---- закупки ----
    case 'GET /suppliers': return db.suppliers;
    case 'POST /suppliers': { const s: Supplier = { ...body, id: nextId(db) }; db.suppliers.push(s); return s; }
    case 'PUT /suppliers/:id': { const i = db.suppliers.findIndex(s => s.id === id); db.suppliers[i] = { ...db.suppliers[i], ...body, id }; return db.suppliers[i]; }
    case 'GET /purchase-requests': return db.requests.filter(r => match(r, q, 'status')).sort(byDateDesc('createdAt'));
    case 'GET /purchase-requests/:id': return find(db.requests, id);
    case 'POST /purchase-requests': return newRequest(db, body, q.get('submit') === 'true');
    case 'POST /purchase-requests/:id/submit': return submitRequest(db, find(db.requests, id));
    case 'POST /purchase-requests/:id/decision': return decide(db, find(db.requests, id), body.approved, body.comment);
    case 'POST /purchase-requests/:id/order': return orderFromRequest(db, find(db.requests, id), body);
    case 'GET /purchase-orders': return [...db.purchaseOrders].sort(byDateDesc('createdAt'));
    case 'GET /purchase-orders/:id': return find(db.purchaseOrders, id);
    case 'POST /purchase-orders/:id/receive': return receive(db, find(db.purchaseOrders, id), body.lines ?? []);
    case 'POST /purchase-orders/:id/cancel': { const po = find(db.purchaseOrders, id); po.status = 'CANCELLED'; return po; }

    // ---- бизнес-процессы ----
    case 'GET /workflows': return db.workflows;
    case 'GET /workflows/catalog': return D.WORKFLOW_CATALOG;
    case 'GET /workflows/:id': return find(db.workflows, id);
    case 'POST /workflows': {
      const w: ProcessDefinition = { ...body, id: nextId(db), revision: 1, updatedAt: new Date().toISOString(), updatedBy: 'manager' };
      db.workflows.push(w); return w;
    }
    case 'PUT /workflows/:id': {
      const i = db.workflows.findIndex(w => w.id === id);
      db.workflows[i] = { ...db.workflows[i], ...body, id, revision: db.workflows[i].revision + 1, updatedAt: new Date().toISOString(), updatedBy: 'manager' };
      return db.workflows[i];
    }
    case 'POST /workflows/:id/activate': { const w = find(db.workflows, id); w.active = true; return w; }
    case 'POST /workflows/:id/deactivate': { const w = find(db.workflows, id); w.active = false; return w; }
    case 'POST /workflows/validate': return validate(body.definition);
    case 'POST /workflows/simulate': return simulate(body.definition, body.variables ?? {}, body.approvalDecision);
    case 'GET /process-instances': return page(db.instances.map(r => r.instance).filter(i => match(i, q, 'status')).sort((a, b) => b.id - a.id), q);
    case 'GET /process-instances/stats': {
      const s: Record<string, number> = {};
      db.instances.forEach(r => s[r.instance.status] = (s[r.instance.status] ?? 0) + 1);
      return s;
    }
    case 'GET /process-instances/:id': {
      const r = db.instances.find(x => x.instance.id === id);
      if (!r) { throw new ApiError(404, 'Экземпляр процесса не найден'); }
      return { instance: r.instance, definition: find(db.workflows, r.instance.definitionId).definition, log: r.log, tasks: db.tasks.filter(t => t.instanceId === id) };
    }
    case 'POST /process-instances/:id/cancel': {
      const r = db.instances.find(x => x.instance.id === id)!;
      r.instance.status = 'CANCELLED'; r.instance.finishedAt = new Date().toISOString();
      db.tasks.filter(t => t.instanceId === id && t.status === 'OPEN').forEach(t => t.status = 'CANCELLED');
      return r.instance;
    }
    case 'GET /tasks': {
      const status = q.get('status');
      return db.tasks.filter(t => !status || t.status === status).sort(byDateDesc('createdAt'));
    }
    case 'POST /tasks/:id/complete': return completeTask(db, find(db.tasks, id), body.decision, body.comment);

    // ---- отчёты ----
    case 'GET /reports': return D.REPORTS;
    case 'GET /reports/templates': return db.templates;
    case 'DELETE /reports/templates/:id':
    case 'POST /reports/templates/:id':
      throw new ApiError(501, 'В демо-режиме шаблоны отчётов не изменяются');

    // ---- интеграции ----
    case 'GET /integrations/connectors': return db.connectors;
    case 'PUT /integrations/connectors/:id': {
      const c = find(db.connectors, id);
      Object.assign(c, { name: body.name, enabled: body.enabled, settings: body.settings, hasSecret: c.hasSecret || !!body.secret });
      return c;
    }
    case 'POST /integrations/connectors/:id/test': {
      const c = find(db.connectors, id);
      const log = { id: nextId(db), connectorType: c.type, direction: 'OUT', operation: 'test', status: 'SIMULATED', reference: body?.to || '—', durationMs: 7, createdAt: new Date().toISOString(), response: 'Демо-режим: сообщение не отправлялось' };
      db.logs.unshift(log); c.lastStatus = 'SIMULATED'; c.lastUsedAt = log.createdAt;
      return log;
    }
    case 'GET /integrations/logs': return page(db.logs, q);
    case 'GET /integrations/receipts': return db.receipts;
    case 'POST /integrations/marketplace/simulate': return marketplaceOrder(db);

    // ---- ROI ----
    case 'GET /roi/baseline': return { monthlyRevenue: 31_840_000, inventoryValue: stockValue(db), employees: db.users.filter(u => u.active).length };
    case 'POST /roi/calculate': return roi(body);
  }
  if (method === 'GET' && seg[0] === 'reports') {
    return null; // скачивание обрабатывается в DemoBackend как blob
  }
  throw new ApiError(404, `Демо-режим: ${method} /api${path} не поддерживается`);
}

// =============================== помощники ===============================

function find<T extends { id?: number }>(list: T[], id: number): T {
  const x = list.find(i => i.id === id);
  if (!x) { throw new ApiError(404, 'Запись не найдена'); }
  return x;
}

function match(o: Json, q: Params, field: string): boolean {
  const v = q.get(field);
  return v === null || v === '' || String(o[field]) === v;
}

function byDateDesc(field: string) {
  return (a: Json, b: Json) => String(b[field]).localeCompare(String(a[field]));
}

function page<T>(items: T[], q: Params, searchFields: string[] = []): Json {
  const text = (q.get('q') ?? '').trim().toLowerCase();
  const filtered = text ? items.filter(i => searchFields.some(f => String((i as Json)[f] ?? '').toLowerCase().includes(text))) : items;
  const size = Number(q.get('size') ?? 20) || 20;
  const pageNo = Number(q.get('page') ?? 0) || 0;
  return {
    content: filtered.slice(pageNo * size, pageNo * size + size), page: pageNo, size,
    totalElements: filtered.length, totalPages: Math.max(1, Math.ceil(filtered.length / size))
  };
}

function login(db: Db, username: string | undefined): Json {
  const user = db.users.find(u => u.username === (username || '').trim().toLowerCase());
  if (!user) {
    throw new ApiError(401, 'Демо-пользователи: manager, admin, accountant, employee (пароль любой)');
  }
  user.lastLoginAt = new Date().toISOString();
  return { accessToken: 'demo', refreshToken: 'demo:' + user.username, expiresInSeconds: 86_400, user };
}

function saveUser(db: Db, id: number | undefined, body: Json): User {
  const permissions = [...new Set((body.roles as string[]).flatMap(r => db.roles.find(x => x.code === r)?.permissions ?? []))];
  if (id) {
    const u = find(db.users, id);
    Object.assign(u, { fullName: body.fullName, email: body.email, position: body.position, roles: body.roles, active: body.active, permissions });
    return u;
  }
  if (db.users.some(u => u.username === body.username)) { throw new ApiError(409, 'Пользователь с таким логином уже есть'); }
  const u: User = { id: nextId(db), username: body.username, fullName: body.fullName, email: body.email, position: body.position, roles: body.roles, permissions, active: true, locked: false };
  db.users.push(u);
  return u;
}

function saveClient(db: Db, id: number | undefined, body: Json): Client {
  if (id) {
    const c = find(db.clients, id);
    Object.assign(c, body, { id, version: c.version + 1 });
    return c;
  }
  const c: Client = { status: 'ACTIVE', segment: 'RETAIL', source: 'OTHER', ...body, id: nextId(db), createdAt: new Date().toISOString(), managerUsername: 'manager', version: 1 };
  db.clients.unshift(c);
  return c;
}

function saveProduct(db: Db, id: number | undefined, body: Json): Product {
  const categoryName = db.categories.find(c => c.id === body.categoryId)?.name;
  if (id) {
    const p = find(db.products, id);
    Object.assign(p, body, { id, categoryName });
    recalcProducts(db);
    return p;
  }
  if (db.products.some(p => p.sku === body.sku)) { throw new ApiError(409, `Артикул ${body.sku} уже используется`); }
  const p: Product = { active: true, unit: 'шт', minStock: 0, ...body, id: nextId(db), categoryName, totalQuantity: 0, available: 0, lowStock: false };
  db.products.push(p);
  recalcProducts(db);
  return p;
}

function importResult(q: Params, what: string): Json {
  const dryRun = q.get('dryRun') !== 'false';
  return {
    total: 48, created: 41, updated: 5, skipped: 2, dryRun,
    errors: [{ line: 17, message: 'Цена продажи должна быть числом' }, { line: 33, message: 'Не заполнен артикул' }],
    note: dryRun ? undefined : `Демо-режим: ${what}ы не сохраняются`
  };
}

function stockValue(db: Db): number {
  return db.stock.reduce((s, c) => s + c.quantity * (db.products.find(p => p.id === c.productId)?.purchasePrice ?? 0), 0);
}

function stockRows(db: Db, q: Params): Json[] {
  const wh = q.get('warehouseId');
  const text = (q.get('q') ?? '').toLowerCase();
  return db.stock
    .filter(c => !wh || String(c.warehouseId) === wh)
    .map(c => {
      const p = db.products.find(x => x.id === c.productId)!;
      const w = db.warehouses.find(x => x.id === c.warehouseId)!;
      return {
        productId: p.id, sku: p.sku, productName: p.name, unit: p.unit, warehouseId: w.id, warehouseName: w.name,
        quantity: c.quantity, reserved: c.reserved, available: c.quantity - c.reserved, minStock: p.minStock,
        stockValue: c.quantity * p.purchasePrice
      };
    })
    .filter(r => !text || r.productName.toLowerCase().includes(text) || r.sku.toLowerCase().includes(text))
    .filter(r => q.get('onlyLow') !== 'true' || db.products.find(p => p.id === r.productId)!.lowStock);
}

function move(db: Db, body: Json): Movement {
  const p = find(db.products, body.productId);
  const qty = Number(body.quantity);
  if (body.warehouseFromId) {
    const from = cell(db, p.id, body.warehouseFromId);
    if (from.quantity - from.reserved < qty) { throw new ApiError(409, `Недостаточно товара «${p.name}» на складе: доступно ${from.quantity - from.reserved}`); }
    from.quantity -= qty;
  }
  if (body.warehouseToId) { cell(db, p.id, body.warehouseToId).quantity += qty; }
  const m: Movement = {
    id: nextId(db), type: body.type, productId: p.id, sku: p.sku, productName: p.name, warehouseFromId: body.warehouseFromId ?? undefined,
    warehouseToId: body.warehouseToId ?? undefined, quantity: qty, unitCost: body.unitCost ?? p.purchasePrice, documentRef: body.documentRef,
    comment: body.comment, createdAt: new Date().toISOString(), createdBy: 'manager'
  };
  db.movements.unshift(m);
  recalcProducts(db);
  return m;
}

function newStocktake(db: Db, warehouseId: number): Stocktake {
  const w = find(db.warehouses, warehouseId);
  const st: Stocktake = {
    id: nextId(db), number: `INV-ST-${String(db.stocktakes.length + 1).padStart(3, '0')}`, warehouseId, warehouseName: w.name,
    status: 'IN_PROGRESS', createdAt: new Date().toISOString(), createdBy: 'manager',
    lines: db.stock.filter(c => c.warehouseId === warehouseId).map((c, i) => {
      const p = db.products.find(x => x.id === c.productId)!;
      return { id: i + 1, productId: p.id, sku: p.sku, name: p.name, unit: p.unit, expectedQty: c.quantity, difference: 0 };
    })
  };
  db.stocktakes.unshift(st);
  return st;
}

function listItem(o: Order): Json {
  return {
    id: o.id, number: o.number, clientName: o.clientName, status: o.status, paymentStatus: o.paymentStatus, channel: o.channel,
    total: o.total, itemsCount: o.items.length, createdAt: o.createdAt, createdBy: o.createdBy
  };
}

function addHistory(db: Db, o: Order, from: string | undefined, to: string, comment?: string, by = 'manager'): void {
  (db.history[o.id] ??= []).push({ fromStatus: from, toStatus: to, comment, changedAt: new Date().toISOString(), changedBy: by });
}

function saveOrder(db: Db, id: number | undefined, body: Json): Order {
  if (!body.items?.length) { throw new ApiError(400, 'Добавьте в заказ хотя бы одну позицию'); }
  const client = find(db.clients, body.clientId);
  const items = D.buildItems(db.products, body.items);
  if (id) {
    const o = find(db.orders, id);
    if (o.status !== 'DRAFT') { throw new ApiError(409, 'Редактировать можно только черновик'); }
    Object.assign(o, { clientId: client.id, clientName: client.name, warehouseId: body.warehouseId, channel: body.channel, comment: body.comment, items, version: o.version + 1 });
    D.totals(o);
    return o;
  }
  const o: Order = {
    id: nextId(db), number: `ORD-${new Date().getFullYear()}-${String(241 + db.orders.length).padStart(6, '0')}`, clientId: client.id,
    clientName: client.name, status: 'DRAFT', paymentStatus: 'UNPAID', channel: body.channel ?? 'OFFICE', warehouseId: body.warehouseId ?? 1,
    subtotal: 0, discountTotal: 0, vatRate: D.VAT_RATE, vatTotal: 0, total: 0, comment: body.comment, createdAt: new Date().toISOString(),
    createdBy: 'manager', allowedTransitions: [], items, version: 1
  };
  D.totals(o);
  db.orders.unshift(o);
  addHistory(db, o, undefined, 'DRAFT', 'Заказ создан');
  runOrderApproval(db, o);
  return o;
}

/** Типовой процесс «Согласование крупных заказов»: тот же граф, что видит пользователь в конструкторе. */
function runOrderApproval(db: Db, o: Order): void {
  const wf = db.workflows.find(w => w.code === 'ORDER_APPROVAL');
  if (!wf?.active) { return; }
  const instanceId = nextId(db);
  const at = new Date().toISOString();
  const big = o.total > 1_000_000;
  const log = (nodeId: string, nodeType: string, message: string) => ({ id: nextId(db), nodeId, nodeType, level: 'INFO', message, createdAt: at });
  const record: D.InstanceRecord = {
    instance: { id: instanceId, definitionId: wf.id, definitionName: wf.name, definitionRevision: wf.revision, status: big ? 'WAITING' : 'COMPLETED', businessKey: o.number, currentNodeId: big ? 'p1' : undefined, startedAt: at, finishedAt: big ? undefined : at, context: { orderId: o.id, orderNumber: o.number, clientName: o.clientName, total: o.total, itemsCount: o.items.length } },
    log: [log('t1', 'TRIGGER', 'Запуск по событию order.created'), log('c1', 'CONDITION', `Условие «Сумма > 1 000 000 ₸»: ${big ? 'ДА' : 'НЕТ'}`)]
  };
  if (big) {
    o.status = 'PENDING_APPROVAL';
    addHistory(db, o, 'DRAFT', 'PENDING_APPROVAL', `Требуется согласование (сумма ${D.fmt(o.total)} ₸)`, 'workflow');
    record.log.push(log('a1', 'ACTION', 'Статус заказа → PENDING_APPROVAL'), log('p1', 'APPROVAL', 'Создана задача согласования для роли MANAGER'));
    db.tasks.unshift({
      id: nextId(db), instanceId, nodeId: 'p1', type: 'APPROVAL', title: `Согласовать заказ ${o.number} на ${D.fmt(o.total)} ₸`,
      description: `Клиент: ${o.clientName}. Позиций: ${o.items.length}.`, assigneeRole: 'MANAGER', status: 'OPEN',
      dueAt: new Date(Date.now() + 86_400_000).toISOString(), overdue: false, createdAt: at, businessKey: o.number
    });
  } else {
    try {
      setStatus(db, o, 'CONFIRMED', 'Автоподтверждение', 'workflow');
      record.log.push(log('a4', 'ACTION', 'Статус заказа → CONFIRMED'), log('e1', 'END', 'Процесс завершён'));
    } catch (e) {
      record.instance.status = 'FAILED';
      record.instance.error = e instanceof Error ? e.message : String(e);
      record.log.push({ ...log('a4', 'ACTION', record.instance.error), level: 'ERROR' });
    }
  }
  D.totals(o);
  db.instances.unshift(record);
}

function setStatus(db: Db, o: Order, status: string, comment?: string, by = 'manager'): Order {
  if (!D.TRANSITIONS[o.status].includes(status)) {
    throw new ApiError(409, `Переход ${o.status} → ${status} недопустим`);
  }
  const from = o.status;
  if (status === 'CONFIRMED') {
    for (const i of o.items) {
      const c = cell(db, i.productId, o.warehouseId);
      if (c.quantity - c.reserved < i.quantity) {
        throw new ApiError(409, `Недостаточно товара «${i.name}»: доступно ${c.quantity - c.reserved} ${i.unit}`);
      }
    }
    o.items.forEach(i => cell(db, i.productId, o.warehouseId).reserved += i.quantity);
    if (o.total > 1_000_000) { o.approvedBy = by; }
  }
  if (from === 'CONFIRMED' && (status === 'CANCELLED' || status === 'SHIPPED')) {
    o.items.forEach(i => {
      const c = cell(db, i.productId, o.warehouseId);
      c.reserved = Math.max(0, c.reserved - i.quantity);
      if (status === 'SHIPPED') { c.quantity -= i.quantity; }
    });
  }
  if (status === 'SHIPPED') {
    o.shippedAt = new Date().toISOString();
    o.items.forEach(i => db.movements.unshift({
      id: nextId(db), type: 'ISSUE', productId: i.productId, sku: i.sku, productName: i.name, warehouseFromId: o.warehouseId,
      quantity: i.quantity, unitCost: db.products.find(p => p.id === i.productId)?.purchasePrice, documentRef: o.number,
      createdAt: o.shippedAt!, createdBy: by
    }));
  }
  o.status = status;
  addHistory(db, o, from, status, comment, by);
  if (status === 'SHIPPED' && o.paymentStatus === 'PAID') {
    o.status = 'COMPLETED';
    addHistory(db, o, 'SHIPPED', 'COMPLETED', 'Отгружен и полностью оплачен', 'system');
  }
  D.totals(o);
  recalcProducts(db);
  return o;
}

function issueInvoice(db: Db, o: Order): Invoice {
  if (db.invoices.some(i => i.orderId === o.id)) { throw new ApiError(409, 'Счёт по заказу уже выставлен'); }
  if (!['CONFIRMED', 'SHIPPED', 'COMPLETED'].includes(o.status)) { throw new ApiError(409, 'Счёт выставляется по подтверждённому заказу'); }
  const inv: Invoice = {
    id: nextId(db), number: `INV-${new Date().getFullYear()}-${String(191 + db.invoices.length).padStart(6, '0')}`, orderId: o.id,
    orderNumber: o.number, clientId: o.clientId, clientName: o.clientName, amount: o.total, vatAmount: o.vatTotal, paidAmount: 0,
    outstanding: o.total, status: 'ISSUED', issueDate: D.dateOnly(0), dueDate: D.dateOnly(-10), overdue: false, payments: []
  };
  db.invoices.unshift(inv);
  return inv;
}

function pay(db: Db, inv: Invoice, body: Json): Invoice {
  const amount = Number(body.amount);
  if (!(amount > 0) || amount > inv.outstanding + 0.001) { throw new ApiError(400, `Сумма оплаты должна быть от 0 до ${D.fmt(inv.outstanding)} ₸`); }
  const paidAt = new Date().toISOString();
  inv.payments.push({ id: nextId(db), amount, method: body.method, paidAt, reference: body.reference, createdBy: 'accountant' });
  inv.paidAmount = Math.round((inv.paidAmount + amount) * 100) / 100;
  inv.outstanding = Math.round((inv.amount - inv.paidAmount) * 100) / 100;
  inv.status = inv.outstanding <= 0 ? 'PAID' : 'PARTIALLY_PAID';
  inv.overdue = false;
  const o = db.orders.find(x => x.id === inv.orderId);
  if (o) {
    o.paymentStatus = inv.status === 'PAID' ? 'PAID' : 'PARTIALLY_PAID';
    if (o.status === 'SHIPPED' && o.paymentStatus === 'PAID') {
      o.status = 'COMPLETED';
      addHistory(db, o, 'SHIPPED', 'COMPLETED', 'Отгружен и полностью оплачен', 'system');
      D.totals(o);
    }
  }
  db.receipts.unshift({ id: nextId(db), orderNumber: inv.orderNumber, invoiceNumber: inv.number, paymentMethod: body.method, amount, fiscalNumber: `SIM-${Date.now() % 1_000_000}`, status: 'SIMULATED', createdAt: paidAt });
  db.logs.unshift({ id: nextId(db), connectorType: 'ONLINE_KASSA', direction: 'OUT', operation: 'fiscalize', status: 'SIMULATED', reference: inv.number, durationMs: 9, createdAt: paidAt });
  return inv;
}

function newRequest(db: Db, body: Json, submit: boolean): PurchaseRequest {
  const items = (body.items ?? []).map((l: Json, i: number) => {
    const p = find(db.products, l.productId);
    return { id: i + 1, productId: p.id, sku: p.sku, name: p.name, unit: p.unit, quantity: Number(l.quantity), estimatedPrice: Number(l.estimatedPrice ?? p.purchasePrice) };
  });
  const r: PurchaseRequest = {
    id: nextId(db), number: `PR-${new Date().getFullYear()}-${String(58 + db.requests.length).padStart(5, '0')}`, status: 'DRAFT', source: 'MANUAL',
    reason: body.reason, createdBy: 'manager', createdAt: new Date().toISOString(), items,
    estimatedTotal: items.reduce((s: number, i: Json) => s + i.quantity * i.estimatedPrice, 0)
  };
  db.requests.unshift(r);
  return submit ? submitRequest(db, r) : r;
}

function submitRequest(db: Db, r: PurchaseRequest): PurchaseRequest {
  if (r.estimatedTotal > 500_000) {
    r.status = 'PENDING_APPROVAL';
    const instanceId = nextId(db);
    db.instances.unshift({
      instance: { id: instanceId, definitionId: 3, definitionName: 'Согласование заявок на закупку', definitionRevision: 1, status: 'WAITING', businessKey: r.number, currentNodeId: 'p1', startedAt: new Date().toISOString(), context: { requestNumber: r.number, estimatedTotal: r.estimatedTotal } },
      log: []
    });
    db.tasks.unshift({
      id: nextId(db), instanceId, nodeId: 'p1', type: 'APPROVAL', title: `Согласовать заявку ${r.number} на ${D.fmt(r.estimatedTotal)} ₸`,
      description: `Основание: ${r.reason ?? '—'}`, assigneeRole: 'MANAGER', status: 'OPEN', dueAt: new Date(Date.now() + 2 * 86_400_000).toISOString(),
      overdue: false, createdAt: new Date().toISOString(), businessKey: r.number
    });
  } else {
    decide(db, r, true, 'Автосогласование: сумма в пределах лимита', 'workflow');
  }
  return r;
}

function decide(db: Db, r: PurchaseRequest, approved: boolean, comment?: string, by = 'manager'): PurchaseRequest {
  r.status = approved ? 'APPROVED' : 'REJECTED';
  r.decidedBy = by; r.decidedAt = new Date().toISOString(); r.decisionComment = comment;
  return r;
}

function orderFromRequest(db: Db, r: PurchaseRequest, body: Json): PurchaseOrder {
  const s = find(db.suppliers, body.supplierId);
  const po: PurchaseOrder = {
    id: nextId(db), number: `PO-${new Date().getFullYear()}-${String(32 + db.purchaseOrders.length).padStart(5, '0')}`, supplierId: s.id,
    supplierName: s.name, requestId: r.id, warehouseId: body.warehouseId ?? 1, status: 'SENT', expectedDate: body.expectedDate ?? undefined,
    total: r.estimatedTotal, createdAt: new Date().toISOString(), createdBy: 'manager',
    items: r.items.map(i => ({ id: i.id, productId: i.productId, sku: i.sku, name: i.name, unit: i.unit, quantity: i.quantity, receivedQuantity: 0, price: i.estimatedPrice }))
  };
  r.status = 'ORDERED';
  db.purchaseOrders.unshift(po);
  return po;
}

function receive(db: Db, po: PurchaseOrder, lines: Json[]): PurchaseOrder {
  for (const l of lines) {
    const it = po.items.find(i => i.id === l.itemId || i.id === l.id || i.productId === l.productId);
    const qty = Number(l.quantity ?? l.receivedQuantity ?? 0);
    if (!it || !(qty > 0)) { continue; }
    it.receivedQuantity += qty;
    cell(db, it.productId, po.warehouseId).quantity += qty;
    db.movements.unshift({ id: nextId(db), type: 'RECEIPT', productId: it.productId, sku: it.sku, productName: it.name, warehouseToId: po.warehouseId, quantity: qty, unitCost: it.price, documentRef: po.number, createdAt: new Date().toISOString(), createdBy: 'manager' });
  }
  po.status = po.items.every(i => i.receivedQuantity >= i.quantity) ? 'RECEIVED' : 'PARTIALLY_RECEIVED';
  if (po.status === 'RECEIVED') { po.receivedAt = new Date().toISOString(); }
  recalcProducts(db);
  return po;
}

function completeTask(db: Db, t: ProcessTask, decision: string, comment?: string): Json {
  if (t.status !== 'OPEN') { throw new ApiError(409, 'Задача уже закрыта'); }
  const approved = (decision ?? '').toUpperCase() !== 'REJECTED';
  const order = db.orders.find(o => o.number === t.businessKey && o.status === 'PENDING_APPROVAL');
  if (order) {
    // сначала заказ: при нехватке товара задача остаётся открытой, как в настоящем сервисе
    setStatus(db, order, approved ? 'CONFIRMED' : 'CANCELLED', approved ? 'Согласовано: manager' : `Отклонён при согласовании: ${comment ?? ''}`);
  }
  t.status = approved ? 'APPROVED' : 'REJECTED';
  t.decidedBy = 'manager'; t.decidedAt = new Date().toISOString(); t.decisionComment = comment;
  const rec = db.instances.find(r => r.instance.id === t.instanceId);
  if (rec) {
    const at = t.decidedAt;
    rec.log.push({ id: nextId(db), nodeId: t.nodeId, nodeType: 'APPROVAL', level: 'INFO', message: approved ? 'Согласовано: manager' : `Отклонено: ${comment ?? ''}`, createdAt: at });
    rec.instance.status = 'COMPLETED'; rec.instance.finishedAt = at; rec.instance.currentNodeId = undefined;
  }
  if (order) {
    if (approved) {
      db.logs.unshift({ id: nextId(db), connectorType: 'EMAIL', direction: 'OUT', operation: 'notification', status: 'SIMULATED', reference: order.number, durationMs: 11, createdAt: t.decidedAt });
      rec?.log.push({ id: nextId(db), nodeId: 'n1', nodeType: 'NOTIFY', level: 'INFO', message: `Письмо клиенту: заказ ${order.number} подтверждён`, createdAt: t.decidedAt });
    }
  }
  const request = db.requests.find(r => r.number === t.businessKey);
  if (request && request.status === 'PENDING_APPROVAL') { decide(db, request, approved, comment ?? (approved ? 'Согласовано' : 'Отклонено')); }
  return rec?.instance ?? {};
}

function marketplaceOrder(db: Db): Json {
  const items = [{ productId: 5, quantity: 2 + (db.seq % 4) }, { productId: 9, quantity: 1 + (db.seq % 3) }];
  const o = saveOrder(db, undefined, { clientId: 4, warehouseId: 1, channel: 'MARKETPLACE', comment: 'Импорт с маркетплейса (демо)', items });
  o.externalRef = `MP-${78000 + (db.seq % 1000)}`;
  o.createdBy = 'integration';
  if (o.status === 'DRAFT') { setStatus(db, o, 'CONFIRMED', 'Автоподтверждение', 'workflow'); }
  db.logs.unshift({ id: nextId(db), connectorType: 'MARKETPLACE', direction: 'IN', operation: 'order.import', status: 'SUCCESS', reference: o.externalRef, durationMs: 38, createdAt: new Date().toISOString() });
  return o;
}

function funnel(db: Db): Json[] {
  return ['NEW', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'WON'].map(stage => {
    const ds = db.deals.filter(d => d.stage === stage);
    const amount = ds.reduce((s, d) => s + d.amount, 0);
    return { stage, count: ds.length, amount, weightedAmount: ds.reduce((s, d) => s + d.amount * d.probability / 100, 0) };
  });
}

function kpiValues(db: Db): KpiValue[] {
  const label = new Date().toLocaleDateString('ru-RU', { month: 'long', year: 'numeric' }).replace(' г.', '');
  return db.kpis.filter(k => k.active).sort((a, b) => a.sortOrder - b.sortOrder).map(def => {
    const [value, previous] = D.KPI_VALUES[def.metric] ?? [0, 0];
    const changePct = previous ? Math.round((value - previous) / previous * 1000) / 10 : null;
    const targetProgressPct = def.target ? Math.round(value / def.target * 1000) / 10 : null;
    const status = targetProgressPct == null ? 'NEUTRAL' : targetProgressPct >= 100 ? 'GOOD' : targetProgressPct >= 85 ? 'WARN' : 'BAD';
    return { definition: def, value, previous, changePct, targetProgressPct, status, periodLabel: label };
  });
}

function dashboard(db: Db): Json {
  const statuses = ['COMPLETED', 'SHIPPED', 'CONFIRMED', 'PENDING_APPROVAL', 'DRAFT', 'CANCELLED'];
  const base: Record<string, number> = { COMPLETED: 140, SHIPPED: 35, CONFIRMED: 27, PENDING_APPROVAL: 5, DRAFT: 10, CANCELLED: 4 };
  return {
    kpis: kpiValues(db),
    salesByDay: D.SALES_BY_DAY,
    topProducts: [
      { name: 'Стиральный порошок Ariel 6 кг', quantity: 412, revenue: 3_296_000 }, { name: 'Масло подсолнечное 5 л', quantity: 530, revenue: 2_650_000 },
      { name: 'Бумага офисная A4, 500 л.', quantity: 690, revenue: 1_932_000 }, { name: 'Чай чёрный 250 г', quantity: 880, revenue: 1_408_000 },
      { name: 'Средство для посуды 1 л', quantity: 760, revenue: 912_000 }
    ],
    ordersByStatus: statuses.map(s => ({ status: s, count: base[s] + db.orders.filter(o => o.status === s).length })),
    funnel: funnel(db).map(f => ({ stage: f.stage, count: f.count + 8, amount: f.amount + 3_000_000 })),
    lowStock: db.products.filter(p => p.lowStock).map(p => ({ sku: p.sku, name: p.name, unit: p.unit, min_stock: p.minStock, available: p.available })),
    openTasks: db.tasks.filter(t => t.status === 'OPEN').length
  };
}

function roi(b: RoiInput): Json {
  const labor = b.employees * b.hoursSavedPerEmployee * b.hourlyCost;
  const errors = b.monthlyRevenue * b.errorLossPct / 100 * b.errorReductionPct / 100;
  const inventory = b.inventoryValue * b.inventoryReductionPct / 100 * b.holdingCostPctAnnual / 100 / 12;
  const monthly = labor + errors + inventory;
  const net = monthly - b.monthlyCost;
  const T = b.horizonMonths;
  const totalBenefit = monthly * T;
  const totalCost = b.implementationCost + b.monthlyCost * T;
  const m = b.discountRateAnnual / 100 / 12;
  let npv = -b.implementationCost;
  for (let t = 1; t <= T; t++) { npv += net / Math.pow(1 + m, t); }
  return {
    laborSavings: labor, errorSavings: errors, inventorySavings: inventory, monthlyBenefit: monthly, monthlyNetBenefit: net,
    totalBenefit, totalCost, netGain: totalBenefit - totalCost,
    roiPct: totalCost > 0 ? Math.round((totalBenefit - totalCost) / totalCost * 1000) / 10 : null,
    paybackMonths: net > 0 ? Math.round(b.implementationCost / net * 10) / 10 : null, npv: Math.round(npv),
    cashFlow: Array.from({ length: T + 1 }, (_, t) => ({ month: t, cumulativeCashFlow: -b.implementationCost + net * t }))
  };
}

// ---------------- проверка и пробный прогон процесса (как GraphValidator и WorkflowEngine.simulate) ----------------

const ACTIONS = ['SET_ORDER_STATUS', 'CREATE_PURCHASE_REQUEST', 'DECIDE_PURCHASE_REQUEST', 'SET_VARIABLE'];
const CHANNELS = ['EMAIL', 'TELEGRAM', 'WEBHOOK', 'SMS'];
const OPERATORS = ['EQ', 'NEQ', 'GT', 'GTE', 'LT', 'LTE', 'CONTAINS', 'IN', 'IS_EMPTY', 'IS_NOT_EMPTY'];

function validate(g: ProcessGraph): Json {
  const errors: string[] = [];
  const warnings: string[] = [];
  const nodes = new Map<string, GraphNode>();
  g.nodes.forEach(n => nodes.has(n.id) ? errors.push('Повторяющийся идентификатор узла: ' + n.id) : nodes.set(n.id, n));
  const triggers = g.nodes.filter(n => n.type === 'TRIGGER').length;
  if (triggers !== 1) { errors.push(`Процесс должен содержать ровно один узел «Старт» (найдено: ${triggers})`); }
  if (!g.nodes.some(n => n.type === 'END')) { warnings.push('Нет узла «Конец»: процесс завершится в последнем узле без исходящих переходов'); }
  g.edges.forEach(e => { if (!nodes.has(e.from) || !nodes.has(e.to)) { errors.push(`Переход ${e.from} → ${e.to} ссылается на несуществующий узел`); } });
  const str = (n: GraphNode, k: string) => { const v = n.config?.[k]; return v === undefined || v === null || String(v).trim() === '' ? null : String(v); };
  for (const n of g.nodes) {
    const out = g.edges.filter(e => e.from === n.id);
    const labels = new Set(out.map(e => (e.when ?? '').toLowerCase()));
    const name = `«${n.label || n.id}»`;
    switch (n.type) {
      case 'TRIGGER': if (g.edges.some(e => e.to === n.id)) { errors.push('В узел «Старт» не может вести переход'); } break;
      case 'END': if (out.length) { errors.push('Из узла «Конец» не может быть переходов'); } break;
      case 'CONDITION': {
        if (!labels.has('true') || !labels.has('false')) { errors.push(`Условие ${name} должно иметь ветки «Да» (true) и «Нет» (false)`); }
        const conds = n.config?.['conditions'];
        if (!Array.isArray(conds) || !conds.length) { warnings.push(`Условие ${name} пустое и всегда истинно`); }
        else {
          conds.forEach((c: Json) => {
            if (!OPERATORS.includes(String(c.operator).toUpperCase())) { errors.push(`Условие ${name}: неизвестный оператор ${c.operator}`); }
            if (!c.field || !String(c.field).trim()) { errors.push(`Условие ${name}: не указано поле`); }
          });
        }
        break;
      }
      case 'APPROVAL':
        if (!labels.has('approved') || !labels.has('rejected')) { errors.push(`Согласование ${name} должно иметь ветки «Согласовано» и «Отклонено»`); }
        if (!str(n, 'role')) { errors.push(`Согласование ${name}: не указана роль согласующего`); }
        break;
      case 'ACTION': {
        const a = str(n, 'action');
        if (!a || !ACTIONS.includes(a)) { errors.push(`Действие ${name}: неизвестный тип действия ${a}`); }
        if (a === 'SET_ORDER_STATUS' && !str(n, 'status')) { errors.push(`Действие ${name}: не указан целевой статус заказа`); }
        break;
      }
      case 'NOTIFY':
        if (!str(n, 'channel') || !CHANNELS.includes(str(n, 'channel')!)) { errors.push(`Уведомление ${name}: неизвестный канал ${str(n, 'channel')}`); }
        if (!str(n, 'message')) { errors.push(`Уведомление ${name}: не задан текст сообщения`); }
        break;
      case 'DELAY': {
        const m = Number(str(n, 'minutes') ?? '0');
        if (!Number.isFinite(m)) { errors.push(`Задержка ${name}: некорректное число минут`); } else if (m <= 0) { errors.push(`Задержка ${name}: укажите положительное число минут`); }
        break;
      }
      case 'TASK': if (!str(n, 'role')) { errors.push(`Задача ${name}: не указана роль исполнителя`); } break;
    }
    if (n.type !== 'END' && n.type !== 'CONDITION' && n.type !== 'APPROVAL' && !out.length) {
      warnings.push(`Из узла ${name} нет перехода — процесс завершится на нём`);
    }
  }
  const start = g.nodes.find(n => n.type === 'TRIGGER');
  if (start) {
    const seen = new Set<string>();
    const queue = [start.id];
    while (queue.length) {
      const cur = queue.shift()!;
      if (!seen.has(cur)) { seen.add(cur); g.edges.filter(e => e.from === cur).forEach(e => queue.push(e.to)); }
    }
    g.nodes.filter(n => !seen.has(n.id)).forEach(n => warnings.push(`Узел «${n.label}» недостижим от старта`));
    if (hasCycle(g)) { warnings.push('Граф содержит цикл: убедитесь, что из него есть выход (ограничение — 100 шагов)'); }
  }
  return { errors, warnings, valid: errors.length === 0 };
}

function hasCycle(g: ProcessGraph): boolean {
  const done = new Set<string>();
  const stack = new Set<string>();
  const dfs = (id: string): boolean => {
    if (stack.has(id)) { return true; }
    if (done.has(id)) { return false; }
    done.add(id); stack.add(id);
    const found = g.edges.some(e => e.from === id && dfs(e.to));
    stack.delete(id);
    return found;
  };
  return g.nodes.some(n => dfs(n.id));
}

function render(template: string | undefined, ctx: Record<string, unknown>): string {
  return (template ?? '').replace(/\{\{\s*([\w.]+)\s*\}\}/g, (_, k) => ctx[k] === undefined || ctx[k] === null ? '' : String(ctx[k]));
}

function evaluate(config: Json, ctx: Record<string, unknown>): boolean {
  const conds: Json[] = config?.conditions ?? [];
  if (!conds.length) { return true; }
  const test = (c: Json): boolean => {
    const raw = ctx[c.field];
    const v = raw === undefined || raw === null ? '' : String(raw);
    const target = String(c.value ?? '');
    const a = Number(v); const b = Number(target);
    const num = v !== '' && target !== '' && !isNaN(a) && !isNaN(b);
    switch (String(c.operator).toUpperCase()) {
      case 'EQ': return num ? a === b : v.toLowerCase() === target.toLowerCase();
      case 'NEQ': return num ? a !== b : v.toLowerCase() !== target.toLowerCase();
      case 'GT': return num && a > b;
      case 'GTE': return num && a >= b;
      case 'LT': return num && a < b;
      case 'LTE': return num && a <= b;
      case 'CONTAINS': return v.toLowerCase().includes(target.toLowerCase());
      case 'IN': return target.split(',').map(s => s.trim().toLowerCase()).includes(v.toLowerCase());
      case 'IS_EMPTY': return v.trim() === '';
      case 'IS_NOT_EMPTY': return v.trim() !== '';
      default: return false;
    }
  };
  return String(config.logic ?? 'AND').toUpperCase() === 'OR' ? conds.some(test) : conds.every(test);
}

function next(g: ProcessGraph, nodeId: string, label: string | null): string | null {
  const out: GraphEdge[] = g.edges.filter(e => e.from === nodeId);
  if (label !== null) {
    return (out.find(e => (e.when ?? '').toLowerCase() === label) ?? out.find(e => !e.when))?.to ?? null;
  }
  return (out.find(e => !e.when) ?? out[0])?.to ?? null;
}

function simulate(g: ProcessGraph, input: Record<string, unknown>, approvalDecision?: string): Json[] {
  const ctx: Record<string, unknown> = { ...input };
  const steps: Json[] = [];
  let current: string | null = g.nodes.find(n => n.type === 'TRIGGER')?.id ?? null;
  let count = 0;
  while (current && count++ < 100) {
    const node = g.nodes.find(n => n.id === current);
    if (!node) { steps.push({ nodeId: current, type: 'ERROR', label: current, message: 'Узел не найден' }); break; }
    const c = node.config ?? {};
    let label: string | null = null;
    let message: string;
    switch (node.type) {
      case 'CONDITION': { const r = evaluate(c, ctx); label = r ? 'true' : 'false'; message = 'Условие: ' + (r ? 'ДА' : 'НЕТ'); break; }
      case 'ACTION': message = 'Будет выполнено действие ' + c['action'] + (c['status'] ? ' → ' + c['status'] : ''); break;
      case 'NOTIFY': message = `Уведомление ${c['channel']}: ` + render(c['message'], ctx); break;
      case 'APPROVAL':
        label = (approvalDecision ?? '').toLowerCase() === 'rejected' ? 'rejected' : 'approved';
        Object.assign(ctx, { decision: label.toUpperCase(), decidedBy: 'Тестовый пользователь', decisionComment: 'Тест' });
        message = `Задача «${render(c['title'] ?? node.label, ctx)}» для роли ${c['role']} → ${label}`;
        break;
      case 'TASK': label = 'done'; message = 'Задача для роли ' + c['role']; break;
      case 'DELAY': message = `Ожидание ${c['minutes']} мин.`; break;
      case 'END': message = 'Процесс завершён'; break;
      default: message = 'Старт';
    }
    steps.push({ nodeId: node.id, type: node.type, label: node.label, message });
    if (node.type === 'END') { break; }
    current = next(g, node.id, label);
  }
  return steps;
}
