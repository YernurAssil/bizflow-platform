// Модели данных REST API BizFlow

export interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number; }

export interface User {
  id: number; username: string; fullName: string; email?: string; position?: string; active: boolean;
  locked: boolean; lastLoginAt?: string; roles: string[]; permissions: string[];
}
export interface TokenResponse { accessToken: string; refreshToken: string; expiresInSeconds: number; user: User; }
export interface Role { id: number; code: string; name: string; description?: string; permissions: string[]; }

export interface Client {
  id: number; type: 'PERSON' | 'COMPANY'; name: string; iinBin?: string; phone?: string; email?: string;
  address?: string; segment: string; source: string; status: string; managerUsername?: string; notes?: string;
  createdAt: string; version: number;
}
export interface Interaction { id: number; clientId: number; type: string; subject: string; content?: string; occurredAt: string; createdBy: string; }
export interface Deal {
  id: number; clientId: number; clientName: string; title: string; amount: number; stage: string; probability: number;
  expectedCloseDate?: string; ownerUsername?: string; lostReason?: string; closedAt?: string; createdAt: string;
}
export interface FunnelStage { stage: string; count: number; amount: number; weightedAmount: number; }

export interface Product {
  id: number; sku: string; name: string; categoryId?: number; categoryName?: string; unit: string; barcode?: string;
  purchasePrice: number; salePrice: number; minStock: number; totalQuantity: number; available: number;
  lowStock: boolean; active: boolean; description?: string;
}
export interface Category { id: number; name: string; parentId?: number; }
export interface Warehouse { id: number; code: string; name: string; address?: string; active: boolean; }
export interface StockRow {
  productId: number; sku: string; productName: string; unit: string; warehouseId: number; warehouseName: string;
  quantity: number; reserved: number; available: number; minStock: number; stockValue: number;
}
export interface Movement {
  id: number; type: string; productId: number; sku: string; productName: string; warehouseFromId?: number;
  warehouseToId?: number; quantity: number; unitCost?: number; documentRef?: string; comment?: string;
  createdAt: string; createdBy: string;
}
export interface StocktakeLine { id: number; productId: number; sku: string; name: string; unit: string; expectedQty: number; actualQty?: number; difference: number; }
export interface Stocktake {
  id: number; number: string; warehouseId: number; warehouseName: string; status: string; comment?: string;
  createdAt: string; createdBy: string; completedAt?: string; lines: StocktakeLine[];
}

export interface OrderItem {
  id?: number; productId: number; sku: string; name: string; unit: string; quantity: number; price: number;
  discountPercent: number; lineTotal: number; vatAmount: number;
}
export interface Order {
  id: number; number: string; clientId: number; clientName: string; status: string; paymentStatus: string;
  channel: string; warehouseId: number; subtotal: number; discountTotal: number; vatRate: number; vatTotal: number;
  total: number; comment?: string; externalRef?: string; approvedBy?: string; createdAt: string; createdBy: string;
  shippedAt?: string; cancelReason?: string; allowedTransitions: string[]; items: OrderItem[]; version: number;
}
export interface OrderListItem {
  id: number; number: string; clientName: string; status: string; paymentStatus: string; channel: string;
  total: number; itemsCount: number; createdAt: string; createdBy: string;
}
export interface HistoryEntry { fromStatus?: string; toStatus: string; comment?: string; changedAt: string; changedBy: string; }
export interface PaymentEntry { id: number; amount: number; method: string; paidAt: string; reference?: string; createdBy: string; }
export interface Invoice {
  id: number; number: string; orderId: number; orderNumber: string; clientId: number; clientName: string;
  amount: number; vatAmount: number; paidAmount: number; outstanding: number; status: string; issueDate: string;
  dueDate: string; overdue: boolean; payments: PaymentEntry[];
}

export interface Supplier {
  id: number; name: string; bin?: string; contactPerson?: string; phone?: string; email?: string; address?: string;
  paymentTermsDays: number; leadTimeDays: number; rating: number; active: boolean;
}
export interface PurchaseRequest {
  id: number; number: string; status: string; source: string; reason?: string; createdBy: string; createdAt: string;
  decidedBy?: string; decidedAt?: string; decisionComment?: string; estimatedTotal: number;
  items: { id: number; productId: number; sku: string; name: string; unit: string; quantity: number; estimatedPrice: number }[];
}
export interface PurchaseOrder {
  id: number; number: string; supplierId: number; supplierName: string; requestId?: number; warehouseId: number;
  status: string; expectedDate?: string; total: number; comment?: string; createdAt: string; createdBy: string;
  receivedAt?: string;
  items: { id: number; productId: number; sku: string; name: string; unit: string; quantity: number; receivedQuantity: number; price: number }[];
}

// ---------- конструктор бизнес-процессов ----------
export type NodeType = 'TRIGGER' | 'CONDITION' | 'ACTION' | 'NOTIFY' | 'APPROVAL' | 'TASK' | 'DELAY' | 'END';
export interface GraphNode { id: string; type: NodeType; label: string; x: number; y: number; config: Record<string, any>; }
export interface GraphEdge { from: string; to: string; when?: string | null; }
export interface ProcessGraph { nodes: GraphNode[]; edges: GraphEdge[]; }
export interface ProcessDefinition {
  id: number; code: string; name: string; description?: string; triggerEvent: string; active: boolean;
  revision: number; definition: ProcessGraph; updatedAt?: string; updatedBy?: string;
}
export interface CatalogItem { code: string; name: string; }
export interface WorkflowCatalog {
  triggers: { code: string; name: string; fields: string[] }[];
  nodeTypes: CatalogItem[]; actions: CatalogItem[]; operators: CatalogItem[]; channels: CatalogItem[];
  roles: string[]; orderStatuses: CatalogItem[];
}
export interface ValidationResult { errors: string[]; warnings: string[]; valid?: boolean; }
export interface SimulationStep { nodeId: string; type: string; label: string; message: string; }
export interface ProcessInstance {
  id: number; definitionId: number; definitionName?: string; definitionRevision: number; status: string;
  businessKey?: string; currentNodeId?: string; error?: string; startedAt: string; finishedAt?: string;
  wakeAt?: string; context: Record<string, any>;
}
export interface LogEntry { id: number; nodeId?: string; nodeType?: string; level: string; message: string; createdAt: string; }
export interface ProcessTask {
  id: number; instanceId: number; nodeId: string; type: string; title: string; description?: string;
  assigneeRole?: string; assigneeUsername?: string; status: string; dueAt?: string; overdue: boolean;
  decidedBy?: string; decidedAt?: string; decisionComment?: string; createdAt: string; businessKey?: string;
}
export interface InstanceDetails { instance: ProcessInstance; definition: ProcessGraph; log: LogEntry[]; tasks: ProcessTask[]; }

// ---------- отчёты, KPI, интеграции ----------
export interface ReportInfo { code: string; name: string; description: string; params: string[]; formats: string[]; }
export interface KpiDefinition {
  id?: number; code: string; name: string; metric: string; period: string; target?: number | null; unit?: string;
  higherIsBetter: boolean; active: boolean; sortOrder: number;
}
export interface KpiValue {
  definition: KpiDefinition; value: number; previous?: number | null; changePct?: number | null;
  targetProgressPct?: number | null; status: 'GOOD' | 'WARN' | 'BAD' | 'NEUTRAL'; periodLabel: string;
}
export interface Dashboard {
  kpis: KpiValue[]; salesByDay: { day: string; revenue: number; orders: number }[];
  topProducts: { name: string; quantity: number; revenue: number }[];
  ordersByStatus: { status: string; count: number }[];
  funnel: { stage: string; count: number; amount: number }[];
  lowStock: { sku: string; name: string; unit: string; min_stock: number; available: number }[];
  openTasks: number;
}
export interface Connector {
  id: number; type: string; name: string; enabled: boolean; settings: Record<string, any>; hasSecret: boolean;
  lastStatus?: string; lastUsedAt?: string;
}
export interface IntegrationLog {
  id: number; connectorType: string; direction: string; operation: string; status: string; reference?: string;
  request?: string; response?: string; error?: string; durationMs?: number; createdAt: string;
}
export interface FiscalReceipt {
  id: number; orderNumber: string; invoiceNumber?: string; paymentMethod: string; amount: number;
  fiscalNumber?: string; status: string; ticketUrl?: string; error?: string; createdAt: string;
}
export interface RoiInput {
  implementationCost: number; monthlyCost: number; employees: number; hoursSavedPerEmployee: number; hourlyCost: number;
  monthlyRevenue: number; errorLossPct: number; errorReductionPct: number; inventoryValue: number;
  inventoryReductionPct: number; holdingCostPctAnnual: number; horizonMonths: number; discountRateAnnual: number;
}
export interface RoiResult {
  laborSavings: number; errorSavings: number; inventorySavings: number; monthlyBenefit: number; monthlyNetBenefit: number;
  totalBenefit: number; totalCost: number; netGain: number; roiPct: number | null; paybackMonths: number | null;
  npv: number; cashFlow: { month: number; cumulativeCashFlow: number }[];
}
