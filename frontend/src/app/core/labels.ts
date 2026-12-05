// Справочники отображаемых названий (локализация статусов и типов)

export const ORDER_STATUS: Record<string, string> = {
  DRAFT: 'Черновик', PENDING_APPROVAL: 'На согласовании', CONFIRMED: 'Подтверждён', SHIPPED: 'Отгружен',
  COMPLETED: 'Завершён', CANCELLED: 'Отменён'
};
export const PAYMENT_STATUS: Record<string, string> = { UNPAID: 'Не оплачен', PARTIALLY_PAID: 'Частично', PAID: 'Оплачен' };
export const INVOICE_STATUS: Record<string, string> = { ISSUED: 'Выставлен', PARTIALLY_PAID: 'Частично оплачен', PAID: 'Оплачен', CANCELLED: 'Аннулирован' };
export const CHANNEL: Record<string, string> = { OFFICE: 'Офис', PHONE: 'Телефон', WEBSITE: 'Сайт', MARKETPLACE: 'Маркетплейс' };
export const PAYMENT_METHOD: Record<string, string> = { CASH: 'Наличные', CARD: 'Карта', BANK_TRANSFER: 'Безналичный перевод', KASPI_QR: 'Kaspi QR' };
export const DEAL_STAGE: Record<string, string> = {
  NEW: 'Новая', QUALIFIED: 'Квалифицирована', PROPOSAL: 'Предложение', NEGOTIATION: 'Переговоры', WON: 'Выиграна', LOST: 'Проиграна'
};
export const SEGMENT: Record<string, string> = { RETAIL: 'Розница', WHOLESALE: 'Опт', VIP: 'VIP' };
export const SOURCE: Record<string, string> = {
  WEBSITE: 'Сайт', REFERRAL: 'Рекомендация', MARKETPLACE: 'Маркетплейс', COLD_CALL: 'Холодный звонок', SOCIAL: 'Соцсети', OTHER: 'Другое'
};
export const INTERACTION_TYPE: Record<string, string> = { CALL: 'Звонок', MEETING: 'Встреча', EMAIL: 'Письмо', MESSAGE: 'Сообщение', NOTE: 'Заметка' };
export const MOVEMENT_TYPE: Record<string, string> = {
  RECEIPT: 'Приход', ISSUE: 'Расход', TRANSFER: 'Перемещение', ADJUSTMENT: 'Корректировка', SALE: 'Продажа', RETURN: 'Возврат', WRITE_OFF: 'Списание'
};
export const PR_STATUS: Record<string, string> = { DRAFT: 'Черновик', SUBMITTED: 'На согласовании', APPROVED: 'Согласована', REJECTED: 'Отклонена', ORDERED: 'Заказано' };
export const PO_STATUS: Record<string, string> = { ORDERED: 'Заказано', PARTIALLY_RECEIVED: 'Частично принято', RECEIVED: 'Принято', CANCELLED: 'Отменён' };
export const INSTANCE_STATUS: Record<string, string> = { RUNNING: 'Выполняется', WAITING: 'Ожидает', COMPLETED: 'Завершён', FAILED: 'Ошибка', CANCELLED: 'Отменён' };
export const TASK_STATUS: Record<string, string> = { OPEN: 'Открыта', APPROVED: 'Согласовано', REJECTED: 'Отклонено', DONE: 'Выполнено', CANCELLED: 'Отменена' };
export const ROLE: Record<string, string> = { ADMIN: 'Администратор', MANAGER: 'Менеджер', ACCOUNTANT: 'Бухгалтер', EMPLOYEE: 'Сотрудник' };
export const PERMISSION: Record<string, string> = {
  CLIENT_READ: 'Клиенты: просмотр', CLIENT_WRITE: 'Клиенты: изменение', ORDER_READ: 'Заказы: просмотр',
  ORDER_WRITE: 'Заказы: изменение', ORDER_APPROVE: 'Заказы: согласование', PAYMENT_WRITE: 'Оплаты: регистрация',
  INVENTORY_READ: 'Склад: просмотр', INVENTORY_WRITE: 'Склад: операции', PURCHASE_READ: 'Закупки: просмотр',
  PURCHASE_WRITE: 'Закупки: изменение', PURCHASE_APPROVE: 'Закупки: согласование', REPORT_READ: 'Отчёты: просмотр',
  REPORT_ADMIN: 'Отчёты: шаблоны и KPI', WORKFLOW_READ: 'Процессы: просмотр', WORKFLOW_ADMIN: 'Процессы: конструктор',
  INTEGRATION_ADMIN: 'Интеграции: настройка', USER_ADMIN: 'Пользователи и роли'
};
export const NODE_TYPE: Record<string, string> = {
  TRIGGER: 'Старт', CONDITION: 'Условие', ACTION: 'Действие', NOTIFY: 'Уведомление', APPROVAL: 'Согласование',
  TASK: 'Задача', DELAY: 'Задержка', END: 'Конец'
};

/** CSS-класс цветной метки по статусу. */
export function statusClass(status: string | undefined | null): string {
  switch (status) {
    case 'COMPLETED': case 'PAID': case 'APPROVED': case 'RECEIVED': case 'WON': case 'GOOD': case 'SUCCESS':
    case 'DONE': case 'FISCALIZED': case 'ACTIVE':
      return 'good';
    case 'PENDING_APPROVAL': case 'PARTIALLY_PAID': case 'SUBMITTED': case 'WAITING': case 'PARTIALLY_RECEIVED':
    case 'WARN': case 'SIMULATED': case 'OPEN':
      return 'warn';
    case 'CANCELLED': case 'REJECTED': case 'FAILED': case 'LOST': case 'BAD': case 'INACTIVE':
      return 'bad';
    case 'CONFIRMED': case 'SHIPPED': case 'ISSUED': case 'ORDERED': case 'RUNNING':
      return 'info';
    default:
      return '';
  }
}
