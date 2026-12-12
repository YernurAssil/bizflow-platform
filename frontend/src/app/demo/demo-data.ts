// Демо-данные для режима без сервера (сборка `ng build --configuration demo`).
// Торговая компания из Алматы: 10 товаров, 8 клиентов, 12 заказов, 5 типовых процессов.
// Даты отсчитываются от текущего дня, поэтому демо всегда выглядит «свежим».

import {
  Category, Client, Connector, Deal, FiscalReceipt, IntegrationLog, Interaction, Invoice, KpiDefinition, Movement,
  Order, OrderItem, ProcessDefinition, ProcessInstance, ProcessTask, Product, PurchaseOrder, PurchaseRequest, ReportInfo,
  Role, Stocktake, Supplier, User, Warehouse, WorkflowCatalog, HistoryEntry, LogEntry
} from '../core/models';

const DAY = 86_400_000;
export const now = () => new Date();
export const iso = (offsetDays = 0, hour = 10, minute = 0): string => {
  const d = new Date(Date.now() - offsetDays * DAY);
  d.setHours(hour, minute, 0, 0);
  return d.toISOString();
};
export const dateOnly = (offsetDays = 0): string => iso(offsetDays).slice(0, 10);

export const ALL_PERMISSIONS = ['CLIENT_READ', 'CLIENT_WRITE', 'ORDER_READ', 'ORDER_WRITE', 'ORDER_APPROVE', 'PAYMENT_WRITE',
  'INVENTORY_READ', 'INVENTORY_WRITE', 'PURCHASE_READ', 'PURCHASE_WRITE', 'PURCHASE_APPROVE', 'REPORT_READ', 'REPORT_ADMIN',
  'WORKFLOW_READ', 'WORKFLOW_ADMIN', 'INTEGRATION_ADMIN', 'USER_ADMIN'];

export const ROLES: Role[] = [
  { id: 1, code: 'ADMIN', name: 'Администратор', description: 'Полный доступ', permissions: [...ALL_PERMISSIONS] },
  {
    id: 2, code: 'MANAGER', name: 'Менеджер', description: 'Продажи, закупки, согласования',
    permissions: ALL_PERMISSIONS.filter(p => p !== 'USER_ADMIN' && p !== 'INTEGRATION_ADMIN' && p !== 'REPORT_ADMIN')
  },
  {
    id: 3, code: 'ACCOUNTANT', name: 'Бухгалтер', description: 'Счета, оплаты, отчёты',
    permissions: ['CLIENT_READ', 'ORDER_READ', 'PAYMENT_WRITE', 'INVENTORY_READ', 'PURCHASE_READ', 'REPORT_READ']
  },
  {
    id: 4, code: 'EMPLOYEE', name: 'Сотрудник', description: 'Работа с клиентами, заказами и складом',
    permissions: ['CLIENT_READ', 'CLIENT_WRITE', 'ORDER_READ', 'ORDER_WRITE', 'INVENTORY_READ', 'INVENTORY_WRITE',
      'PURCHASE_READ', 'PURCHASE_WRITE', 'REPORT_READ', 'WORKFLOW_READ']
  }
];

const perms = (role: string) => ROLES.find(r => r.code === role)!.permissions;
export const USERS: User[] = [
  { id: 1, username: 'admin', fullName: 'Администратор системы', email: 'admin@bizflow.kz', position: 'Администратор', active: true, locked: false, roles: ['ADMIN'], permissions: perms('ADMIN'), lastLoginAt: iso(1, 9) },
  { id: 2, username: 'manager', fullName: 'Сапарова Айгерим', email: 'a.saparova@bizflow.kz', position: 'Коммерческий директор', active: true, locked: false, roles: ['MANAGER'], permissions: perms('MANAGER'), lastLoginAt: iso(0, 9) },
  { id: 3, username: 'accountant', fullName: 'Ахметова Гульнара', email: 'g.akhmetova@bizflow.kz', position: 'Главный бухгалтер', active: true, locked: false, roles: ['ACCOUNTANT'], permissions: perms('ACCOUNTANT'), lastLoginAt: iso(1, 10) },
  { id: 4, username: 'employee', fullName: 'Серикбаев Данияр', email: 'd.serikbayev@bizflow.kz', position: 'Менеджер по продажам', active: true, locked: false, roles: ['EMPLOYEE'], permissions: perms('EMPLOYEE'), lastLoginAt: iso(0, 8) }
];

export const WAREHOUSES: Warehouse[] = [
  { id: 1, code: 'MAIN', name: 'Основной склад', address: 'Алматы, ул. Рыскулова, 57', active: true },
  { id: 2, code: 'SHOP', name: 'Магазин на Абая', address: 'Алматы, пр. Абая, 150', active: true }
];

export const CATEGORIES: Category[] = [
  { id: 1, name: 'Бытовая химия' }, { id: 2, name: 'Продукты' }, { id: 3, name: 'Канцтовары' }
];

interface ProductSeed { sku: string; name: string; cat: number; barcode: string; buy: number; sell: number; min: number; main: number; shop: number; }
const PRODUCT_SEEDS: ProductSeed[] = [
  { sku: 'CHM-001', name: 'Стиральный порошок Ariel 6 кг', cat: 1, barcode: '4600123000011', buy: 6100, sell: 8000, min: 30, main: 110, shop: 30 },
  { sku: 'CHM-002', name: 'Кондиционер для белья Lenor 2 л', cat: 1, barcode: '4600123000028', buy: 2300, sell: 3200, min: 25, main: 64, shop: 12 },
  { sku: 'CHM-003', name: 'Мыло хозяйственное 200 г', cat: 1, barcode: '4600123000035', buy: 180, sell: 290, min: 80, main: 420, shop: 60 },
  { sku: 'CHM-004', name: 'Средство для посуды 1 л', cat: 1, barcode: '4600123000042', buy: 820, sell: 1200, min: 60, main: 31, shop: 10 },
  { sku: 'FOD-001', name: 'Чай чёрный 250 г', cat: 2, barcode: '4870001000013', buy: 1150, sell: 1600, min: 50, main: 250, shop: 60 },
  { sku: 'FOD-002', name: 'Масло подсолнечное 5 л', cat: 2, barcode: '4870001000020', buy: 3900, sell: 5000, min: 40, main: 14, shop: 4 },
  { sku: 'FOD-003', name: 'Сахар 1 кг', cat: 2, barcode: '4870001000037', buy: 430, sell: 590, min: 100, main: 380, shop: 90 },
  { sku: 'FOD-004', name: 'Мука высший сорт 2 кг', cat: 2, barcode: '4870001000044', buy: 620, sell: 850, min: 80, main: 210, shop: 40 },
  { sku: 'OFC-001', name: 'Бумага офисная A4, 500 л.', cat: 3, barcode: '4607001000015', buy: 2100, sell: 2800, min: 100, main: 360, shop: 60 },
  { sku: 'OFC-002', name: 'Ручка шариковая синяя', cat: 3, barcode: '4607001000022', buy: 60, sell: 120, min: 200, main: 1500, shop: 300 }
];

export interface StockCell { productId: number; warehouseId: number; quantity: number; reserved: number; }

export function seedProducts(): { products: Product[]; stock: StockCell[] } {
  const stock: StockCell[] = [];
  const products = PRODUCT_SEEDS.map((s, i): Product => {
    const id = i + 1;
    stock.push({ productId: id, warehouseId: 1, quantity: s.main, reserved: id === 1 ? 4 : id === 5 ? 6 : 0 });
    stock.push({ productId: id, warehouseId: 2, quantity: s.shop, reserved: 0 });
    return {
      id, sku: s.sku, name: s.name, categoryId: s.cat, categoryName: CATEGORIES.find(c => c.id === s.cat)!.name, unit: 'шт',
      barcode: s.barcode, purchasePrice: s.buy, salePrice: s.sell, minStock: s.min, totalQuantity: 0, available: 0,
      lowStock: false, active: true, description: ''
    };
  });
  return { products, stock };
}

export const CLIENTS: Client[] = [
  { id: 1, type: 'COMPANY', name: 'ТОО «Алатау Маркет»', iinBin: '180940012345', phone: '+7 727 355 11 22', email: 'zakup@alatau-market.kz', address: 'Алматы, ул. Толе би, 101', segment: 'VIP', source: 'REFERRAL', status: 'ACTIVE', managerUsername: 'manager', createdAt: iso(140), version: 1 },
  { id: 2, type: 'PERSON', name: 'ИП Сериков Д.', iinBin: '880312300456', phone: '+7 701 222 33 44', email: 'serikov.d@mail.kz', address: 'Алматы, мкр. Самал-2, 33', segment: 'WHOLESALE', source: 'CALL', status: 'ACTIVE', managerUsername: 'employee', createdAt: iso(96), version: 1 },
  { id: 3, type: 'COMPANY', name: 'ТОО «Нур-Сауда»', iinBin: '150640098765', phone: '+7 727 390 45 67', email: 'office@nur-sauda.kz', address: 'Алматы, пр. Райымбека, 212', segment: 'WHOLESALE', source: 'WEBSITE', status: 'ACTIVE', managerUsername: 'manager', createdAt: iso(80), version: 1 },
  { id: 4, type: 'COMPANY', name: 'Kaspi Магазин', iinBin: '', phone: '', email: '', address: 'Маркетплейс', segment: 'RETAIL', source: 'MARKETPLACE', status: 'ACTIVE', managerUsername: 'manager', createdAt: iso(200), version: 1, notes: 'Сводный покупатель для заказов с маркетплейса' },
  { id: 5, type: 'COMPANY', name: 'ТОО «Береке Трейд»', iinBin: '170240054321', phone: '+7 727 278 90 12', email: 'info@bereke-trade.kz', address: 'Алматы, ул. Жибек жолы, 64', segment: 'VIP', source: 'EXHIBITION', status: 'ACTIVE', managerUsername: 'manager', createdAt: iso(60), version: 1 },
  { id: 6, type: 'PERSON', name: 'Ахметова Г.', iinBin: '920705400789', phone: '+7 777 456 78 90', email: 'g.akhmetova@gmail.com', address: 'Алматы, ул. Сатпаева, 30', segment: 'RETAIL', source: 'SOCIAL', status: 'ACTIVE', managerUsername: 'employee', createdAt: iso(25), version: 1 },
  { id: 7, type: 'COMPANY', name: 'Кафе «Достар»', iinBin: '200840011122', phone: '+7 708 111 22 33', email: 'dostar.cafe@mail.kz', address: 'Алматы, ул. Байтурсынова, 12', segment: 'WHOLESALE', source: 'REFERRAL', status: 'ACTIVE', managerUsername: 'employee', createdAt: iso(40), version: 1 },
  { id: 8, type: 'PERSON', name: 'ИП Жумабаев А.', iinBin: '850101300321', phone: '+7 702 999 00 11', email: '', address: 'Каскелен, ул. Абылай хана, 5', segment: 'RETAIL', source: 'CALL', status: 'INACTIVE', managerUsername: 'employee', createdAt: iso(180), version: 1 }
];

export const INTERACTIONS: Interaction[] = [
  { id: 1, clientId: 1, type: 'CALL', subject: 'Уточнение графика поставок на январь', content: 'Клиент просит поставку дважды в неделю.', occurredAt: iso(2, 11), createdBy: 'manager' },
  { id: 2, clientId: 1, type: 'MEETING', subject: 'Переговоры по годовому контракту', content: 'Обсудили скидку 5 % при объёме от 4 млн ₸ в квартал.', occurredAt: iso(9, 15), createdBy: 'manager' },
  { id: 3, clientId: 3, type: 'EMAIL', subject: 'Коммерческое предложение на канцтовары', occurredAt: iso(4, 10), createdBy: 'manager' },
  { id: 4, clientId: 2, type: 'CALL', subject: 'Напоминание об оплате счёта', occurredAt: iso(1, 16), createdBy: 'employee' }
];

export const DEALS: Deal[] = [
  { id: 1, clientId: 1, clientName: 'ТОО «Алатау Маркет»', title: 'Поставка бытовой химии на I квартал', amount: 4_800_000, stage: 'NEGOTIATION', probability: 75, expectedCloseDate: dateOnly(-14), ownerUsername: 'manager', createdAt: iso(30) },
  { id: 2, clientId: 3, clientName: 'ТОО «Нур-Сауда»', title: 'Канцтовары для 3 филиалов', amount: 1_250_000, stage: 'PROPOSAL', probability: 50, expectedCloseDate: dateOnly(-20), ownerUsername: 'manager', createdAt: iso(18) },
  { id: 3, clientId: 2, clientName: 'ИП Сериков Д.', title: 'Оптовая закупка продуктов', amount: 620_000, stage: 'QUALIFIED', probability: 25, expectedCloseDate: dateOnly(-10), ownerUsername: 'employee', createdAt: iso(12) },
  { id: 4, clientId: 5, clientName: 'ТОО «Береке Трейд»', title: 'Годовой контракт', amount: 9_600_000, stage: 'NEW', probability: 10, expectedCloseDate: dateOnly(-45), ownerUsername: 'manager', createdAt: iso(5) },
  { id: 5, clientId: 7, clientName: 'Кафе «Достар»', title: 'Расходники для кухни', amount: 340_000, stage: 'WON', probability: 100, expectedCloseDate: dateOnly(3), ownerUsername: 'employee', createdAt: iso(20), closedAt: iso(3) },
  { id: 6, clientId: 6, clientName: 'Ахметова Г.', title: 'Сезонная закупка', amount: 410_000, stage: 'QUALIFIED', probability: 25, expectedCloseDate: dateOnly(-7), ownerUsername: 'employee', createdAt: iso(8) },
  { id: 7, clientId: 8, clientName: 'ИП Жумабаев А.', title: 'Пробная партия', amount: 180_000, stage: 'LOST', probability: 0, expectedCloseDate: dateOnly(15), ownerUsername: 'employee', createdAt: iso(40), closedAt: iso(15), lostReason: 'Выбрал другого поставщика' }
];

/** Заказ: клиент, статус, оплата, канал, дней назад, позиции [productId, количество]. */
type OrderSeed = [number, string, string, string, number, [number, number][]];
const ORDER_SEEDS: OrderSeed[] = [
  [1, 'PENDING_APPROVAL', 'UNPAID', 'OFFICE', 0, [[1, 80], [2, 60], [3, 400], [9, 150]]],
  [2, 'CONFIRMED', 'PARTIALLY_PAID', 'PHONE', 1, [[5, 40], [7, 120], [8, 60]]],
  [3, 'SHIPPED', 'PAID', 'WEBSITE', 2, [[9, 120], [10, 600]]],
  [4, 'COMPLETED', 'PAID', 'MARKETPLACE', 2, [[1, 6], [5, 30]]],
  [5, 'COMPLETED', 'PAID', 'OFFICE', 4, [[1, 40], [3, 400], [7, 300]]],
  [6, 'DRAFT', 'UNPAID', 'PHONE', 0, [[5, 10], [6, 4]]],
  [1, 'SHIPPED', 'PARTIALLY_PAID', 'OFFICE', 5, [[6, 60], [7, 400], [8, 200]]],
  [8, 'CANCELLED', 'UNPAID', 'WEBSITE', 9, [[3, 200], [10, 300]]],
  [7, 'COMPLETED', 'PAID', 'PHONE', 11, [[5, 50], [7, 150], [8, 100]]],
  [3, 'COMPLETED', 'PAID', 'OFFICE', 14, [[9, 200], [10, 1000]]],
  [5, 'COMPLETED', 'PAID', 'OFFICE', 18, [[1, 30], [2, 40], [4, 80]]],
  [4, 'CONFIRMED', 'UNPAID', 'MARKETPLACE', 1, [[2, 3], [9, 5]]]
];

export const VAT_RATE = 16;
export const TRANSITIONS: Record<string, string[]> = {
  DRAFT: ['PENDING_APPROVAL', 'CONFIRMED', 'CANCELLED'],
  PENDING_APPROVAL: ['CONFIRMED', 'CANCELLED', 'DRAFT'],
  CONFIRMED: ['SHIPPED', 'CANCELLED'],
  SHIPPED: ['COMPLETED'],
  COMPLETED: [],
  CANCELLED: []
};

export function buildItems(products: Product[], lines: { productId: number; quantity: number; price?: number; discountPercent?: number }[]): OrderItem[] {
  return lines.map((l, i) => {
    const p = products.find(x => x.id === l.productId)!;
    const price = l.price ?? p.salePrice;
    const discount = l.discountPercent ?? 0;
    const lineTotal = Math.round(price * l.quantity * (1 - discount / 100) * 100) / 100;
    return {
      id: i + 1, productId: p.id, sku: p.sku, name: p.name, unit: p.unit, quantity: l.quantity, price,
      discountPercent: discount, lineTotal, vatAmount: Math.round(lineTotal * VAT_RATE / (100 + VAT_RATE) * 100) / 100
    };
  });
}

export function totals(o: Order): void {
  o.subtotal = o.items.reduce((s, i) => s + i.price * i.quantity, 0);
  o.total = o.items.reduce((s, i) => s + i.lineTotal, 0);
  o.discountTotal = Math.round((o.subtotal - o.total) * 100) / 100;
  o.vatTotal = Math.round(o.items.reduce((s, i) => s + i.vatAmount, 0) * 100) / 100;
  o.allowedTransitions = TRANSITIONS[o.status];
}

export function seedOrders(products: Product[]): { orders: Order[]; history: Record<number, HistoryEntry[]> } {
  const history: Record<number, HistoryEntry[]> = {};
  const orders = ORDER_SEEDS.map(([clientId, status, paymentStatus, channel, ago, lines], i): Order => {
    const id = i + 1;
    const client = CLIENTS.find(c => c.id === clientId)!;
    const created = iso(ago, 9 + (i % 8), (i * 7) % 60);
    const o: Order = {
      id, number: `ORD-${new Date().getFullYear()}-${String(240 - i).padStart(6, '0')}`, clientId, clientName: client.name, status,
      paymentStatus, channel, warehouseId: 1, subtotal: 0, discountTotal: 0, vatRate: VAT_RATE, vatTotal: 0, total: 0,
      createdAt: created, createdBy: channel === 'MARKETPLACE' ? 'integration' : (i % 3 === 0 ? 'manager' : 'employee'),
      allowedTransitions: [], items: buildItems(products, lines.map(([productId, quantity]) => ({ productId, quantity }))), version: 1,
      externalRef: channel === 'MARKETPLACE' ? `MP-${77800 + i}` : undefined
    };
    if (status === 'SHIPPED' || status === 'COMPLETED') { o.shippedAt = iso(Math.max(ago - 1, 0), 16); }
    if (status === 'CANCELLED') { o.cancelReason = 'Клиент отказался от заказа'; }
    if (status === 'CONFIRMED' && o.total > 1_000_000) { o.approvedBy = 'manager'; }
    totals(o);
    const h: HistoryEntry[] = [{ toStatus: 'DRAFT', changedAt: created, changedBy: o.createdBy, comment: 'Заказ создан' }];
    if (status === 'PENDING_APPROVAL') { h.push({ fromStatus: 'DRAFT', toStatus: 'PENDING_APPROVAL', changedAt: created, changedBy: 'workflow', comment: 'Требуется согласование (сумма больше 1 000 000 ₸)' }); }
    if (['CONFIRMED', 'SHIPPED', 'COMPLETED'].includes(status)) { h.push({ fromStatus: 'DRAFT', toStatus: 'CONFIRMED', changedAt: created, changedBy: 'workflow', comment: 'Автоподтверждение' }); }
    if (['SHIPPED', 'COMPLETED'].includes(status)) { h.push({ fromStatus: 'CONFIRMED', toStatus: 'SHIPPED', changedAt: o.shippedAt!, changedBy: 'employee' }); }
    if (status === 'COMPLETED') { h.push({ fromStatus: 'SHIPPED', toStatus: 'COMPLETED', changedAt: o.shippedAt!, changedBy: 'system', comment: 'Отгружен и полностью оплачен' }); }
    if (status === 'CANCELLED') { h.push({ fromStatus: 'DRAFT', toStatus: 'CANCELLED', changedAt: created, changedBy: 'employee', comment: o.cancelReason }); }
    history[id] = h;
    return o;
  });
  return { orders, history };
}

export function seedInvoices(orders: Order[]): Invoice[] {
  const result: Invoice[] = [];
  for (const o of orders) {
    if (!['CONFIRMED', 'SHIPPED', 'COMPLETED'].includes(o.status)) { continue; }
    const id = result.length + 1;
    const paid = o.paymentStatus === 'PAID' ? o.total : o.paymentStatus === 'PARTIALLY_PAID' ? Math.round(o.total * 0.4) : 0;
    const daysAgo = Math.round((Date.now() - Date.parse(o.createdAt)) / DAY);
    const inv: Invoice = {
      id, number: `INV-${new Date().getFullYear()}-${String(190 - id).padStart(6, '0')}`, orderId: o.id, orderNumber: o.number,
      clientId: o.clientId, clientName: o.clientName, amount: o.total, vatAmount: o.vatTotal, paidAmount: paid,
      outstanding: Math.round((o.total - paid) * 100) / 100, status: paid >= o.total ? 'PAID' : paid > 0 ? 'PARTIALLY_PAID' : 'ISSUED',
      issueDate: dateOnly(daysAgo), dueDate: dateOnly(daysAgo - 10), overdue: false,
      payments: paid > 0 ? [{ id: id * 10, amount: paid, method: o.channel === 'MARKETPLACE' ? 'KASPI_QR' : 'BANK_TRANSFER', paidAt: iso(Math.max(daysAgo - 1, 0), 12), reference: `PP-${5500 + id}`, createdBy: 'accountant' }] : []
    };
    inv.overdue = inv.outstanding > 0 && Date.parse(inv.dueDate) < Date.now();
    result.push(inv);
  }
  return result;
}

export const SUPPLIERS: Supplier[] = [
  { id: 1, name: 'ТОО «Химпром Азия»', bin: '120340056789', contactPerson: 'Ержан Касымов', phone: '+7 727 311 22 33', email: 'sales@himprom.kz', address: 'Алматы, ул. Суюнбая, 89', paymentTermsDays: 14, leadTimeDays: 3, rating: 5, active: true },
  { id: 2, name: 'ТОО «Агро Продукт»', bin: '090740012398', contactPerson: 'Марат Ибраев', phone: '+7 727 222 44 55', email: 'order@agroproduct.kz', address: 'Алматинская обл., Талгар', paymentTermsDays: 7, leadTimeDays: 2, rating: 4, active: true },
  { id: 3, name: 'ТОО «Офис Снаб»', bin: '140840076543', contactPerson: 'Анна Ким', phone: '+7 727 333 66 77', email: 'b2b@officesnab.kz', address: 'Алматы, ул. Розыбакиева, 247', paymentTermsDays: 30, leadTimeDays: 5, rating: 4, active: true },
  { id: 4, name: 'ИП Ташенов Б.', bin: '790512300111', contactPerson: 'Бауыржан Ташенов', phone: '+7 701 555 44 33', email: '', address: 'Алматы', paymentTermsDays: 0, leadTimeDays: 1, rating: 3, active: false }
];

export function seedPurchases(products: Product[]): { requests: PurchaseRequest[]; orders: PurchaseOrder[] } {
  const item = (id: number, productId: number, quantity: number) => {
    const p = products.find(x => x.id === productId)!;
    return { id, productId, sku: p.sku, name: p.name, unit: p.unit, quantity, estimatedPrice: p.purchasePrice };
  };
  const y = new Date().getFullYear();
  const requests: PurchaseRequest[] = [
    { id: 1, number: `PR-${y}-00057`, status: 'PENDING_APPROVAL', source: 'AUTO', reason: 'Автозаказ: остаток «Масло подсолнечное 5 л» ниже минимального (18 ≤ 40)', createdBy: 'workflow', createdAt: iso(1, 10, 40), estimatedTotal: 0, items: [item(1, 6, 160)] },
    { id: 2, number: `PR-${y}-00056`, status: 'ORDERED', source: 'MANUAL', reason: 'Пополнение канцтоваров к концу года', createdBy: 'employee', createdAt: iso(6, 11), decidedBy: 'manager', decidedAt: iso(6, 14), decisionComment: 'Согласовано', estimatedTotal: 0, items: [item(2, 9, 200), item(3, 10, 1000)] },
    { id: 3, number: `PR-${y}-00055`, status: 'DRAFT', source: 'MANUAL', reason: 'Средство для посуды — сезонный спрос', createdBy: 'employee', createdAt: iso(0, 9, 30), estimatedTotal: 0, items: [item(4, 4, 120)] }
  ];
  requests.forEach(r => r.estimatedTotal = r.items.reduce((s, i) => s + i.quantity * i.estimatedPrice, 0));
  const poItem = (id: number, productId: number, quantity: number, received: number) => {
    const p = products.find(x => x.id === productId)!;
    return { id, productId, sku: p.sku, name: p.name, unit: p.unit, quantity, receivedQuantity: received, price: p.purchasePrice };
  };
  const orders: PurchaseOrder[] = [
    { id: 1, number: `PO-${y}-00031`, supplierId: 3, supplierName: 'ТОО «Офис Снаб»', requestId: 2, warehouseId: 1, status: 'SENT', expectedDate: dateOnly(-2), total: 0, createdAt: iso(5, 10), createdBy: 'manager', items: [poItem(1, 9, 200, 0), poItem(2, 10, 1000, 0)] },
    { id: 2, number: `PO-${y}-00030`, supplierId: 1, supplierName: 'ТОО «Химпром Азия»', warehouseId: 1, status: 'RECEIVED', expectedDate: dateOnly(8), total: 0, createdAt: iso(12, 10), createdBy: 'manager', receivedAt: iso(9, 15), items: [poItem(1, 1, 60, 60), poItem(2, 2, 40, 40)] }
  ];
  orders.forEach(o => o.total = o.items.reduce((s, i) => s + i.quantity * i.price, 0));
  return { requests, orders };
}

export function seedMovements(products: Product[]): Movement[] {
  const m = (id: number, type: string, productId: number, quantity: number, ago: number, ref: string, from?: number, to?: number, comment?: string): Movement => {
    const p = products.find(x => x.id === productId)!;
    return { id, type, productId, sku: p.sku, productName: p.name, warehouseFromId: from, warehouseToId: to, quantity, unitCost: p.purchasePrice, documentRef: ref, comment, createdAt: iso(ago, 15, id * 3), createdBy: id % 2 ? 'employee' : 'manager' };
  };
  const y = new Date().getFullYear();
  return [
    m(10, 'ISSUE', 9, 120, 1, `ORD-${y}-000238`, 1),
    m(9, 'ISSUE', 10, 600, 1, `ORD-${y}-000238`, 1),
    m(8, 'TRANSFER', 5, 30, 2, 'Пополнение магазина', 1, 2),
    m(7, 'WRITE_OFF', 3, 6, 3, 'Акт списания №14', 1, undefined, 'Повреждена упаковка'),
    m(6, 'ISSUE', 6, 60, 4, `ORD-${y}-000234`, 1),
    m(5, 'RECEIPT', 1, 60, 9, `PO-${y}-00030`, undefined, 1),
    m(4, 'RECEIPT', 2, 40, 9, `PO-${y}-00030`, undefined, 1),
    m(3, 'RETURN', 5, 2, 10, 'Возврат от клиента', undefined, 2),
    m(2, 'ISSUE', 1, 40, 12, `ORD-${y}-000236`, 1),
    m(1, 'RECEIPT', 7, 500, 20, 'Ввод остатков', undefined, 1)
  ];
}

export const STOCKTAKES: Stocktake[] = [];

export const KPI_DEFINITIONS: KpiDefinition[] = [
  { id: 1, code: 'REVENUE', name: 'Выручка', metric: 'REVENUE', period: 'MONTH', target: 35_000_000, unit: '₸', higherIsBetter: true, active: true, sortOrder: 1 },
  { id: 2, code: 'ORDERS', name: 'Заказы', metric: 'ORDERS_COUNT', period: 'MONTH', target: 220, unit: 'шт', higherIsBetter: true, active: true, sortOrder: 2 },
  { id: 3, code: 'AVG', name: 'Средний чек', metric: 'AVG_ORDER', period: 'MONTH', target: 150_000, unit: '₸', higherIsBetter: true, active: true, sortOrder: 3 },
  { id: 4, code: 'AUTO', name: 'Процессы без ручного вмешательства', metric: 'AUTOMATION_RATE', period: 'MONTH', target: 80, unit: '%', higherIsBetter: true, active: true, sortOrder: 4 }
];
export const KPI_VALUES: Record<string, [number, number]> = {
  REVENUE: [31_840_000, 27_650_000], ORDERS_COUNT: [236, 201], AVG_ORDER: [134_915, 137_562], AUTOMATION_RATE: [84.6, 78.1],
  RECEIVABLES: [2_310_000, 2_870_000], NEW_CLIENTS: [14, 11], GROSS_MARGIN: [27.4, 26.1], STOCK_VALUE: [12_400_000, 11_900_000]
};
export const KPI_METRICS = [
  { code: 'REVENUE', name: 'Выручка', snapshot: false }, { code: 'ORDERS_COUNT', name: 'Количество заказов', snapshot: false },
  { code: 'AVG_ORDER', name: 'Средний чек', snapshot: false }, { code: 'AUTOMATION_RATE', name: 'Доля процессов без ручного вмешательства', snapshot: false },
  { code: 'NEW_CLIENTS', name: 'Новые клиенты', snapshot: false }, { code: 'GROSS_MARGIN', name: 'Валовая маржа, %', snapshot: false },
  { code: 'RECEIVABLES', name: 'Дебиторская задолженность', snapshot: true }, { code: 'STOCK_VALUE', name: 'Стоимость запасов', snapshot: true }
];

const REVENUE_BY_DAY = [820, 640, 910, 1150, 980, 450, 380, 1020, 1240, 1310, 990, 1420, 610, 520, 1380, 1510, 1270, 1640,
  1450, 720, 560, 1580, 1720, 1490, 1830, 1610, 840, 690, 1760, 1920];
export const SALES_BY_DAY = REVENUE_BY_DAY.map((r, i) => ({ day: dateOnly(29 - i), revenue: r * 1000, orders: Math.max(2, Math.floor(r / 120)) }));

export const REPORTS: ReportInfo[] = [
  { code: 'invoice', name: 'Счёт на оплату', description: 'Печатная форма счёта по выставленному счёту', params: ['invoiceId'], formats: ['pdf'] },
  { code: 'waybill', name: 'Накладная на отпуск запасов (З-2)', description: 'Печатная форма накладной по заказу', params: ['orderId'], formats: ['pdf'] },
  { code: 'stock-balance', name: 'Остатки товаров на складах', description: 'Количество, резерв, стоимость запасов', params: ['warehouseId'], formats: ['pdf', 'xlsx'] },
  { code: 'stock-turnover', name: 'Оборотная ведомость по складу', description: 'Остаток на начало, приход, расход, остаток на конец', params: ['from', 'to', 'warehouseId'], formats: ['pdf', 'xlsx'] },
  { code: 'sales-by-product', name: 'Продажи по товарам', description: 'Выручка, себестоимость, валовая прибыль и маржа', params: ['from', 'to'], formats: ['pdf', 'xlsx'] },
  { code: 'orders-register', name: 'Реестр заказов', description: 'Все заказы за период со статусами оплаты', params: ['from', 'to'], formats: ['pdf', 'xlsx'] },
  { code: 'receivables', name: 'Дебиторская задолженность', description: 'Неоплаченные счета и просрочка в днях', params: [], formats: ['pdf', 'xlsx'] },
  { code: 'pnl', name: 'Отчёт о прибылях и убытках (упрощённый)', description: 'Управленческий P&L за период', params: ['from', 'to'], formats: ['pdf', 'xlsx'] }
];
export const REPORT_TEMPLATES = REPORTS.map(r => ({ code: r.code, name: r.name, custom: r.code === 'invoice', uploadedBy: r.code === 'invoice' ? 'admin' : undefined, uploadedAt: r.code === 'invoice' ? iso(20) : undefined }));

export const CONNECTORS: Connector[] = [
  { id: 1, type: 'EMAIL', name: 'Почта (SMTP)', enabled: true, settings: { host: 'smtp.bizflow.kz', port: 587, username: 'noreply', from: 'noreply@bizflow.kz' }, hasSecret: true, lastStatus: 'SUCCESS', lastUsedAt: iso(0, 9, 14) },
  { id: 2, type: 'TELEGRAM', name: 'Telegram-бот склада', enabled: true, settings: { chatId: '-100123456' }, hasSecret: true, lastStatus: 'SUCCESS', lastUsedAt: iso(0, 8, 51) },
  { id: 3, type: 'ONLINE_KASSA', name: 'Онлайн-касса (ОФД)', enabled: true, settings: { url: '', kassaId: 'KZ-0001' }, hasSecret: false, lastStatus: 'SIMULATED', lastUsedAt: iso(0, 9, 2) },
  { id: 4, type: 'MARKETPLACE', name: 'Маркетплейс', enabled: true, settings: { marketplace: 'Kaspi Магазин', defaultClientId: 4, warehouseId: 1 }, hasSecret: true, lastStatus: 'SUCCESS', lastUsedAt: iso(1, 17, 40) },
  { id: 5, type: 'WEBHOOK', name: 'Webhook бухгалтерии', enabled: false, settings: { url: 'https://example.kz/hook' }, hasSecret: true },
  { id: 6, type: 'SMS', name: 'SMS-шлюз', enabled: false, settings: { url: '', sender: 'BizFlow' }, hasSecret: false }
];

export function seedLogs(): IntegrationLog[] {
  const y = new Date().getFullYear();
  const rows: [string, string, string, string, string, number, string?][] = [
    ['EMAIL', 'OUT', 'notification', 'SUCCESS', `ORD-${y}-000238`, 84],
    ['ONLINE_KASSA', 'OUT', 'fiscalize', 'SIMULATED', `INV-${y}-000188`, 12],
    ['TELEGRAM', 'OUT', 'notification', 'SUCCESS', 'FOD-002', 231],
    ['MARKETPLACE', 'IN', 'order.import', 'SUCCESS', 'MP-77803', 46],
    ['EMAIL', 'OUT', 'notification', 'FAILED', 'client-58', 5003, 'Connection timed out: smtp.bizflow.kz:587'],
    ['TELEGRAM', 'OUT', 'notification', 'SUCCESS', `INV-${y}-000186`, 198],
    ['ONLINE_KASSA', 'OUT', 'fiscalize', 'SIMULATED', `INV-${y}-000186`, 9]
  ];
  return rows.map(([connectorType, direction, operation, status, reference, durationMs, error], i) => ({
    id: rows.length - i, connectorType, direction, operation, status, reference, durationMs, error, createdAt: iso(i < 5 ? 0 : 1, 9, 50 - i * 6)
  }));
}

export function seedReceipts(invoices: Invoice[]): FiscalReceipt[] {
  return invoices.filter(i => i.payments.length).slice(0, 5).map((i, n) => ({
    id: n + 1, orderNumber: i.orderNumber, invoiceNumber: i.number, paymentMethod: i.payments[0].method, amount: i.payments[0].amount,
    fiscalNumber: `SIM-${String(424000 + n * 17)}`, status: 'SIMULATED', createdAt: i.payments[0].paidAt
  }));
}

// ---------------- бизнес-процессы ----------------

export const WORKFLOW_CATALOG: WorkflowCatalog = (() => {
  const order = ['orderId', 'orderNumber', 'clientId', 'clientName', 'clientSegment', 'clientEmail', 'total', 'status',
    'paymentStatus', 'channel', 'itemsCount', 'warehouseId', 'createdBy'];
  return {
    triggers: [
      { code: 'order.created', name: 'Создан заказ', fields: order },
      { code: 'order.status_changed', name: 'Изменён статус заказа', fields: [...order, 'fromStatus', 'toStatus', 'comment'] },
      { code: 'order.shipped', name: 'Заказ отгружен', fields: order },
      { code: 'order.cancelled', name: 'Заказ отменён', fields: order },
      { code: 'invoice.issued', name: 'Выставлен счёт', fields: [...order, 'invoiceId', 'invoiceNumber', 'amount', 'dueDate'] },
      { code: 'payment.received', name: 'Поступила оплата', fields: [...order, 'invoiceNumber', 'amount', 'method', 'fullyPaid'] },
      { code: 'client.created', name: 'Новый клиент', fields: ['clientId', 'clientName', 'segment', 'source', 'email', 'manager'] },
      { code: 'deal.stage_changed', name: 'Сделка перешла на этап', fields: ['dealId', 'title', 'clientId', 'clientName', 'amount', 'fromStage', 'toStage', 'owner'] },
      { code: 'stock.low', name: 'Остаток ниже минимального', fields: ['productId', 'sku', 'productName', 'available', 'minStock', 'suggestedQuantity', 'unit', 'warehouseId', 'purchasePrice'] },
      { code: 'purchase_request.submitted', name: 'Заявка на закупку отправлена', fields: ['requestId', 'requestNumber', 'estimatedTotal', 'itemsCount', 'source', 'reason', 'requestedBy'] },
      { code: 'purchase_order.received', name: 'Товар от поставщика принят', fields: ['purchaseOrderId', 'purchaseOrderNumber', 'supplierName', 'total', 'complete'] },
      { code: 'marketplace.order_imported', name: 'Импортирован заказ с маркетплейса', fields: ['orderId', 'orderNumber', 'externalRef', 'marketplace', 'total'] },
      { code: 'manual', name: 'Ручной запуск', fields: [] }
    ],
    nodeTypes: [
      { code: 'TRIGGER', name: 'Старт' }, { code: 'CONDITION', name: 'Условие' }, { code: 'ACTION', name: 'Действие' },
      { code: 'NOTIFY', name: 'Уведомление' }, { code: 'APPROVAL', name: 'Согласование' }, { code: 'TASK', name: 'Задача сотруднику' },
      { code: 'DELAY', name: 'Задержка' }, { code: 'END', name: 'Конец' }
    ],
    actions: [
      { code: 'SET_ORDER_STATUS', name: 'Изменить статус заказа' }, { code: 'CREATE_PURCHASE_REQUEST', name: 'Создать заявку на закупку' },
      { code: 'DECIDE_PURCHASE_REQUEST', name: 'Согласовать/отклонить заявку на закупку' }, { code: 'SET_VARIABLE', name: 'Установить переменную процесса' }
    ],
    operators: [
      { code: 'EQ', name: 'равно' }, { code: 'NEQ', name: 'не равно' }, { code: 'GT', name: 'больше' }, { code: 'GTE', name: 'больше или равно' },
      { code: 'LT', name: 'меньше' }, { code: 'LTE', name: 'меньше или равно' }, { code: 'CONTAINS', name: 'содержит' },
      { code: 'IN', name: 'одно из (через запятую)' }, { code: 'IS_EMPTY', name: 'пусто' }, { code: 'IS_NOT_EMPTY', name: 'заполнено' }
    ],
    channels: [{ code: 'EMAIL', name: 'Электронная почта' }, { code: 'TELEGRAM', name: 'Telegram' }, { code: 'WEBHOOK', name: 'Webhook (HTTP)' }, { code: 'SMS', name: 'SMS' }],
    roles: ['ADMIN', 'MANAGER', 'ACCOUNTANT', 'EMPLOYEE'],
    orderStatuses: [
      { code: 'PENDING_APPROVAL', name: 'На согласовании' }, { code: 'CONFIRMED', name: 'Подтверждён' }, { code: 'SHIPPED', name: 'Отгружен' },
      { code: 'CANCELLED', name: 'Отменён' }, { code: 'DRAFT', name: 'Черновик' }
    ]
  };
})();

/** Типовые процессы — те же, что поставляет миграция workflow-service V2__default_processes.sql. */
export function seedWorkflows(): ProcessDefinition[] {
  const def = (id: number, code: string, name: string, description: string, triggerEvent: string, definition: ProcessDefinition['definition']): ProcessDefinition =>
    ({ id, code, name, description, triggerEvent, active: true, revision: 1, definition, updatedAt: iso(30), updatedBy: 'system' });
  return [
    def(1, 'ORDER_APPROVAL', 'Согласование крупных заказов',
      'Заказы свыше 1 000 000 ₸ направляются менеджеру на согласование, остальные подтверждаются автоматически (с резервированием товара).',
      'order.created', {
        nodes: [
          { id: 't1', type: 'TRIGGER', label: 'Создан заказ', x: 40, y: 200, config: {} },
          { id: 'c1', type: 'CONDITION', label: 'Сумма > 1 000 000 ₸', x: 280, y: 200, config: { logic: 'AND', conditions: [{ field: 'total', operator: 'GT', value: '1000000' }] } },
          { id: 'a1', type: 'ACTION', label: 'На согласование', x: 520, y: 80, config: { action: 'SET_ORDER_STATUS', status: 'PENDING_APPROVAL', comment: 'Требуется согласование (сумма {{total}} ₸)' } },
          { id: 'p1', type: 'APPROVAL', label: 'Согласование менеджером', x: 760, y: 80, config: { role: 'MANAGER', title: 'Согласовать заказ {{orderNumber}} на {{total}} ₸', description: 'Клиент: {{clientName}}. Позиций: {{itemsCount}}.', dueHours: 24 } },
          { id: 'a2', type: 'ACTION', label: 'Подтвердить заказ', x: 1000, y: 20, config: { action: 'SET_ORDER_STATUS', status: 'CONFIRMED', comment: 'Согласовано: {{decidedBy}}' } },
          { id: 'n1', type: 'NOTIFY', label: 'Письмо клиенту', x: 1240, y: 20, config: { channel: 'EMAIL', to: '{{clientEmail}}', subject: 'Заказ {{orderNumber}} подтверждён', message: 'Здравствуйте! Ваш заказ {{orderNumber}} на сумму {{total}} ₸ подтверждён и передан в комплектацию.' } },
          { id: 'a3', type: 'ACTION', label: 'Отменить заказ', x: 1000, y: 160, config: { action: 'SET_ORDER_STATUS', status: 'CANCELLED', comment: 'Отклонён при согласовании: {{decisionComment}}' } },
          { id: 'a4', type: 'ACTION', label: 'Подтвердить автоматически', x: 520, y: 320, config: { action: 'SET_ORDER_STATUS', status: 'CONFIRMED', comment: 'Автоподтверждение' } },
          { id: 'e1', type: 'END', label: 'Конец', x: 1480, y: 200, config: {} }
        ],
        edges: [
          { from: 't1', to: 'c1' }, { from: 'c1', to: 'a1', when: 'true' }, { from: 'c1', to: 'a4', when: 'false' }, { from: 'a1', to: 'p1' },
          { from: 'p1', to: 'a2', when: 'approved' }, { from: 'p1', to: 'a3', when: 'rejected' }, { from: 'a2', to: 'n1' },
          { from: 'n1', to: 'e1' }, { from: 'a3', to: 'e1' }, { from: 'a4', to: 'e1' }
        ]
      }),
    def(2, 'LOW_STOCK_REORDER', 'Автозаказ при низком остатке',
      'При снижении остатка ниже минимального уведомляет ответственных в Telegram и создаёт заявку на закупку.', 'stock.low', {
        nodes: [
          { id: 't1', type: 'TRIGGER', label: 'Низкий остаток', x: 40, y: 160, config: {} },
          { id: 'n1', type: 'NOTIFY', label: 'Сообщение в Telegram', x: 280, y: 160, config: { channel: 'TELEGRAM', to: '', subject: 'Низкий остаток', message: '⚠ Низкий остаток: {{productName}} ({{sku}}) — {{available}} {{unit}}, минимум {{minStock}}. Создана заявка на закупку.' } },
          { id: 'a1', type: 'ACTION', label: 'Создать заявку на закупку', x: 520, y: 160, config: { action: 'CREATE_PURCHASE_REQUEST', productField: 'productId', quantityField: 'suggestedQuantity', reason: 'Автозаказ: остаток «{{productName}}» ниже минимального ({{available}} ≤ {{minStock}})' } },
          { id: 'e1', type: 'END', label: 'Конец', x: 760, y: 160, config: {} }
        ],
        edges: [{ from: 't1', to: 'n1' }, { from: 'n1', to: 'a1' }, { from: 'a1', to: 'e1' }]
      }),
    def(3, 'PURCHASE_APPROVAL', 'Согласование заявок на закупку',
      'Заявки свыше 500 000 ₸ согласует менеджер, заявки в пределах лимита согласуются автоматически.', 'purchase_request.submitted', {
        nodes: [
          { id: 't1', type: 'TRIGGER', label: 'Заявка отправлена', x: 40, y: 200, config: {} },
          { id: 'c1', type: 'CONDITION', label: 'Сумма > 500 000 ₸', x: 280, y: 200, config: { logic: 'AND', conditions: [{ field: 'estimatedTotal', operator: 'GT', value: '500000' }] } },
          { id: 'p1', type: 'APPROVAL', label: 'Согласование менеджером', x: 520, y: 80, config: { role: 'MANAGER', title: 'Согласовать заявку {{requestNumber}} на {{estimatedTotal}} ₸', description: 'Основание: {{reason}}', dueHours: 48 } },
          { id: 'a1', type: 'ACTION', label: 'Утвердить заявку', x: 760, y: 20, config: { action: 'DECIDE_PURCHASE_REQUEST', approved: true, comment: 'Согласовано: {{decidedBy}}' } },
          { id: 'a2', type: 'ACTION', label: 'Отклонить заявку', x: 760, y: 160, config: { action: 'DECIDE_PURCHASE_REQUEST', approved: false, comment: '{{decisionComment}}' } },
          { id: 'a3', type: 'ACTION', label: 'Автосогласование', x: 520, y: 320, config: { action: 'DECIDE_PURCHASE_REQUEST', approved: true, comment: 'Автосогласование: сумма в пределах лимита' } },
          { id: 'e1', type: 'END', label: 'Конец', x: 1000, y: 200, config: {} }
        ],
        edges: [
          { from: 't1', to: 'c1' }, { from: 'c1', to: 'p1', when: 'true' }, { from: 'c1', to: 'a3', when: 'false' },
          { from: 'p1', to: 'a1', when: 'approved' }, { from: 'p1', to: 'a2', when: 'rejected' },
          { from: 'a1', to: 'e1' }, { from: 'a2', to: 'e1' }, { from: 'a3', to: 'e1' }
        ]
      }),
    def(4, 'PAYMENT_NOTICE', 'Уведомление бухгалтерии о полной оплате',
      'При полной оплате счёта отправляет сообщение в рабочий чат бухгалтерии.', 'payment.received', {
        nodes: [
          { id: 't1', type: 'TRIGGER', label: 'Поступила оплата', x: 40, y: 120, config: {} },
          { id: 'c1', type: 'CONDITION', label: 'Счёт оплачен полностью', x: 280, y: 120, config: { logic: 'AND', conditions: [{ field: 'fullyPaid', operator: 'EQ', value: 'true' }] } },
          { id: 'n1', type: 'NOTIFY', label: 'Сообщение бухгалтерии', x: 520, y: 60, config: { channel: 'TELEGRAM', to: '', subject: 'Оплата', message: '💰 Счёт {{invoiceNumber}} по заказу {{orderNumber}} ({{clientName}}) оплачен полностью: {{total}} ₸.' } },
          { id: 'e1', type: 'END', label: 'Конец', x: 760, y: 120, config: {} }
        ],
        edges: [{ from: 't1', to: 'c1' }, { from: 'c1', to: 'n1', when: 'true' }, { from: 'c1', to: 'e1', when: 'false' }, { from: 'n1', to: 'e1' }]
      }),
    def(5, 'CLIENT_WELCOME', 'Приветственное письмо новому клиенту',
      'Через 1 минуту после регистрации клиента с e-mail отправляет приветственное письмо (пример узла «Задержка»).', 'client.created', {
        nodes: [
          { id: 't1', type: 'TRIGGER', label: 'Новый клиент', x: 40, y: 120, config: {} },
          { id: 'c1', type: 'CONDITION', label: 'Указан e-mail', x: 280, y: 120, config: { logic: 'AND', conditions: [{ field: 'email', operator: 'IS_NOT_EMPTY', value: '' }] } },
          { id: 'd1', type: 'DELAY', label: 'Подождать 1 мин', x: 520, y: 60, config: { minutes: 1 } },
          { id: 'n1', type: 'NOTIFY', label: 'Приветственное письмо', x: 760, y: 60, config: { channel: 'EMAIL', to: '{{email}}', subject: 'Добро пожаловать!', message: 'Здравствуйте, {{clientName}}! Благодарим за сотрудничество. Ваш персональный менеджер: {{manager}}.' } },
          { id: 'e1', type: 'END', label: 'Конец', x: 1000, y: 120, config: {} }
        ],
        edges: [{ from: 't1', to: 'c1' }, { from: 'c1', to: 'd1', when: 'true' }, { from: 'c1', to: 'e1', when: 'false' }, { from: 'd1', to: 'n1' }, { from: 'n1', to: 'e1' }]
      })
  ];
}

export interface InstanceRecord { instance: ProcessInstance; log: LogEntry[]; }

export function seedInstances(orders: Order[], requests: PurchaseRequest[]): { instances: InstanceRecord[]; tasks: ProcessTask[] } {
  const big = orders[0];
  const pr = requests[0];
  const done = orders.filter(o => ['CONFIRMED', 'SHIPPED', 'COMPLETED'].includes(o.status)).slice(0, 4);
  const instances: InstanceRecord[] = [];
  let logId = 1;
  const log = (nodeId: string, nodeType: string, message: string, at: string, level = 'INFO'): LogEntry =>
    ({ id: logId++, nodeId, nodeType, level, message, createdAt: at });

  instances.push({
    instance: { id: 41, definitionId: 1, definitionName: 'Согласование крупных заказов', definitionRevision: 1, status: 'WAITING', businessKey: big.number, currentNodeId: 'p1', startedAt: big.createdAt, context: { orderId: big.id, orderNumber: big.number, clientName: big.clientName, total: big.total, itemsCount: big.items.length } },
    log: [log('t1', 'TRIGGER', 'Запуск по событию order.created', big.createdAt), log('c1', 'CONDITION', 'Условие «Сумма > 1 000 000 ₸»: ДА', big.createdAt),
      log('a1', 'ACTION', 'Статус заказа → PENDING_APPROVAL', big.createdAt), log('p1', 'APPROVAL', 'Создана задача согласования для роли MANAGER', big.createdAt)]
  });
  instances.push({
    instance: { id: 44, definitionId: 3, definitionName: 'Согласование заявок на закупку', definitionRevision: 1, status: 'WAITING', businessKey: pr.number, currentNodeId: 'p1', startedAt: pr.createdAt, context: { requestId: pr.id, requestNumber: pr.number, estimatedTotal: pr.estimatedTotal, reason: pr.reason } },
    log: [log('t1', 'TRIGGER', 'Запуск по событию purchase_request.submitted', pr.createdAt), log('c1', 'CONDITION', 'Условие «Сумма > 500 000 ₸»: ДА', pr.createdAt),
      log('p1', 'APPROVAL', 'Создана задача согласования для роли MANAGER', pr.createdAt)]
  });
  done.forEach((o, i) => {
    const id = 40 - i;
    const auto = o.total <= 1_000_000;
    instances.push({
      instance: { id, definitionId: 1, definitionName: 'Согласование крупных заказов', definitionRevision: 1, status: 'COMPLETED', businessKey: o.number, startedAt: o.createdAt, finishedAt: o.createdAt, context: { orderId: o.id, orderNumber: o.number, total: o.total } },
      log: auto
        ? [log('t1', 'TRIGGER', 'Запуск по событию order.created', o.createdAt), log('c1', 'CONDITION', 'Условие «Сумма > 1 000 000 ₸»: НЕТ', o.createdAt),
          log('a4', 'ACTION', 'Статус заказа → CONFIRMED', o.createdAt), log('e1', 'END', 'Процесс завершён', o.createdAt)]
        : [log('t1', 'TRIGGER', 'Запуск по событию order.created', o.createdAt), log('c1', 'CONDITION', 'Условие «Сумма > 1 000 000 ₸»: ДА', o.createdAt),
          log('p1', 'APPROVAL', 'Согласовано: manager', o.createdAt), log('a2', 'ACTION', 'Статус заказа → CONFIRMED', o.createdAt),
          log('n1', 'NOTIFY', 'Письмо клиенту отправлено', o.createdAt), log('e1', 'END', 'Процесс завершён', o.createdAt)]
    });
  });
  instances.push({
    instance: { id: 35, definitionId: 2, definitionName: 'Автозаказ при низком остатке', definitionRevision: 1, status: 'COMPLETED', businessKey: 'FOD-002', startedAt: iso(1, 10, 39), finishedAt: iso(1, 10, 40), context: { sku: 'FOD-002', productName: 'Масло подсолнечное 5 л', available: 18, minStock: 40 } },
    log: [log('t1', 'TRIGGER', 'Запуск по событию stock.low', iso(1, 10, 39)), log('n1', 'NOTIFY', 'Telegram: ⚠ Низкий остаток: Масло подсолнечное 5 л (FOD-002) — 18 шт, минимум 40', iso(1, 10, 39)),
      log('a1', 'ACTION', `Создана заявка ${pr.number}`, iso(1, 10, 40)), log('e1', 'END', 'Процесс завершён', iso(1, 10, 40))]
  });

  const tasks: ProcessTask[] = [
    { id: 11, instanceId: 41, nodeId: 'p1', type: 'APPROVAL', title: `Согласовать заказ ${big.number} на ${fmt(big.total)} ₸`, description: `Клиент: ${big.clientName}. Позиций: ${big.items.length}.`, assigneeRole: 'MANAGER', status: 'OPEN', dueAt: iso(-1, 9), overdue: false, createdAt: big.createdAt, businessKey: big.number },
    { id: 12, instanceId: 44, nodeId: 'p1', type: 'APPROVAL', title: `Согласовать заявку ${pr.number} на ${fmt(pr.estimatedTotal)} ₸`, description: `Основание: ${pr.reason}`, assigneeRole: 'MANAGER', status: 'OPEN', dueAt: iso(0, 8), overdue: true, createdAt: pr.createdAt, businessKey: pr.number }
  ];
  return { instances, tasks };
}

export const fmt = (n: number): string => Math.round(n).toLocaleString('ru-RU').replace(/ /g, ' ');
