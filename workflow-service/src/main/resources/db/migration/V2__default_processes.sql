-- Типовые бизнес-процессы, поставляемые «из коробки». Пользователь может изменить их в визуальном конструкторе.

INSERT INTO process_definitions (code, name, description, trigger_event, active, definition, created_by) VALUES
('ORDER_APPROVAL', 'Согласование крупных заказов',
 'Заказы свыше 1 000 000 ₸ направляются менеджеру на согласование, остальные подтверждаются автоматически (с резервированием товара).',
 'order.created', TRUE,
 '{
   "nodes": [
     {"id": "t1", "type": "TRIGGER",   "label": "Создан заказ", "x": 40,   "y": 200, "config": {}},
     {"id": "c1", "type": "CONDITION", "label": "Сумма > 1 000 000 ₸", "x": 280, "y": 200,
      "config": {"logic": "AND", "conditions": [{"field": "total", "operator": "GT", "value": "1000000"}]}},
     {"id": "a1", "type": "ACTION",    "label": "На согласование", "x": 520, "y": 80,
      "config": {"action": "SET_ORDER_STATUS", "status": "PENDING_APPROVAL", "comment": "Требуется согласование (сумма {{total}} ₸)"}},
     {"id": "p1", "type": "APPROVAL",  "label": "Согласование менеджером", "x": 760, "y": 80,
      "config": {"role": "MANAGER", "title": "Согласовать заказ {{orderNumber}} на {{total}} ₸", "description": "Клиент: {{clientName}}. Позиций: {{itemsCount}}.", "dueHours": 24}},
     {"id": "a2", "type": "ACTION",    "label": "Подтвердить заказ", "x": 1000, "y": 20,
      "config": {"action": "SET_ORDER_STATUS", "status": "CONFIRMED", "comment": "Согласовано: {{decidedBy}}"}},
     {"id": "n1", "type": "NOTIFY",    "label": "Письмо клиенту", "x": 1240, "y": 20,
      "config": {"channel": "EMAIL", "to": "{{clientEmail}}", "subject": "Заказ {{orderNumber}} подтверждён",
                 "message": "Здравствуйте! Ваш заказ {{orderNumber}} на сумму {{total}} ₸ подтверждён и передан в комплектацию."}},
     {"id": "a3", "type": "ACTION",    "label": "Отменить заказ", "x": 1000, "y": 160,
      "config": {"action": "SET_ORDER_STATUS", "status": "CANCELLED", "comment": "Отклонён при согласовании: {{decisionComment}}"}},
     {"id": "a4", "type": "ACTION",    "label": "Подтвердить автоматически", "x": 520, "y": 320,
      "config": {"action": "SET_ORDER_STATUS", "status": "CONFIRMED", "comment": "Автоподтверждение"}},
     {"id": "e1", "type": "END",       "label": "Конец", "x": 1480, "y": 200, "config": {}}
   ],
   "edges": [
     {"from": "t1", "to": "c1"},
     {"from": "c1", "to": "a1", "when": "true"},
     {"from": "c1", "to": "a4", "when": "false"},
     {"from": "a1", "to": "p1"},
     {"from": "p1", "to": "a2", "when": "approved"},
     {"from": "p1", "to": "a3", "when": "rejected"},
     {"from": "a2", "to": "n1"},
     {"from": "n1", "to": "e1"},
     {"from": "a3", "to": "e1"},
     {"from": "a4", "to": "e1"}
   ]
 }'::jsonb, 'system'),

('LOW_STOCK_REORDER', 'Автозаказ при низком остатке',
 'При снижении остатка ниже минимального уведомляет ответственных в Telegram и создаёт заявку на закупку.',
 'stock.low', TRUE,
 '{
   "nodes": [
     {"id": "t1", "type": "TRIGGER", "label": "Низкий остаток", "x": 40, "y": 160, "config": {}},
     {"id": "n1", "type": "NOTIFY",  "label": "Сообщение в Telegram", "x": 280, "y": 160,
      "config": {"channel": "TELEGRAM", "to": "", "subject": "Низкий остаток",
                 "message": "⚠ Низкий остаток: {{productName}} ({{sku}}) — {{available}} {{unit}}, минимум {{minStock}}. Создана заявка на закупку."}},
     {"id": "a1", "type": "ACTION",  "label": "Создать заявку на закупку", "x": 520, "y": 160,
      "config": {"action": "CREATE_PURCHASE_REQUEST", "productField": "productId", "quantityField": "suggestedQuantity",
                 "reason": "Автозаказ: остаток «{{productName}}» ниже минимального ({{available}} ≤ {{minStock}})"}},
     {"id": "e1", "type": "END",     "label": "Конец", "x": 760, "y": 160, "config": {}}
   ],
   "edges": [
     {"from": "t1", "to": "n1"},
     {"from": "n1", "to": "a1"},
     {"from": "a1", "to": "e1"}
   ]
 }'::jsonb, 'system'),

('PURCHASE_APPROVAL', 'Согласование заявок на закупку',
 'Заявки свыше 500 000 ₸ согласует менеджер, заявки в пределах лимита согласуются автоматически.',
 'purchase_request.submitted', TRUE,
 '{
   "nodes": [
     {"id": "t1", "type": "TRIGGER",   "label": "Заявка отправлена", "x": 40, "y": 200, "config": {}},
     {"id": "c1", "type": "CONDITION", "label": "Сумма > 500 000 ₸", "x": 280, "y": 200,
      "config": {"logic": "AND", "conditions": [{"field": "estimatedTotal", "operator": "GT", "value": "500000"}]}},
     {"id": "p1", "type": "APPROVAL",  "label": "Согласование менеджером", "x": 520, "y": 80,
      "config": {"role": "MANAGER", "title": "Согласовать заявку {{requestNumber}} на {{estimatedTotal}} ₸", "description": "Основание: {{reason}}", "dueHours": 48}},
     {"id": "a1", "type": "ACTION",    "label": "Утвердить заявку", "x": 760, "y": 20,
      "config": {"action": "DECIDE_PURCHASE_REQUEST", "approved": true, "comment": "Согласовано: {{decidedBy}}"}},
     {"id": "a2", "type": "ACTION",    "label": "Отклонить заявку", "x": 760, "y": 160,
      "config": {"action": "DECIDE_PURCHASE_REQUEST", "approved": false, "comment": "{{decisionComment}}"}},
     {"id": "a3", "type": "ACTION",    "label": "Автосогласование", "x": 520, "y": 320,
      "config": {"action": "DECIDE_PURCHASE_REQUEST", "approved": true, "comment": "Автосогласование: сумма в пределах лимита"}},
     {"id": "e1", "type": "END",       "label": "Конец", "x": 1000, "y": 200, "config": {}}
   ],
   "edges": [
     {"from": "t1", "to": "c1"},
     {"from": "c1", "to": "p1", "when": "true"},
     {"from": "c1", "to": "a3", "when": "false"},
     {"from": "p1", "to": "a1", "when": "approved"},
     {"from": "p1", "to": "a2", "when": "rejected"},
     {"from": "a1", "to": "e1"},
     {"from": "a2", "to": "e1"},
     {"from": "a3", "to": "e1"}
   ]
 }'::jsonb, 'system'),

('PAYMENT_NOTICE', 'Уведомление бухгалтерии о полной оплате',
 'При полной оплате счёта отправляет сообщение в рабочий чат бухгалтерии.',
 'payment.received', TRUE,
 '{
   "nodes": [
     {"id": "t1", "type": "TRIGGER",   "label": "Поступила оплата", "x": 40, "y": 120, "config": {}},
     {"id": "c1", "type": "CONDITION", "label": "Счёт оплачен полностью", "x": 280, "y": 120,
      "config": {"logic": "AND", "conditions": [{"field": "fullyPaid", "operator": "EQ", "value": "true"}]}},
     {"id": "n1", "type": "NOTIFY",    "label": "Сообщение бухгалтерии", "x": 520, "y": 60,
      "config": {"channel": "TELEGRAM", "to": "", "subject": "Оплата",
                 "message": "💰 Счёт {{invoiceNumber}} по заказу {{orderNumber}} ({{clientName}}) оплачен полностью: {{total}} ₸."}},
     {"id": "e1", "type": "END",       "label": "Конец", "x": 760, "y": 120, "config": {}}
   ],
   "edges": [
     {"from": "t1", "to": "c1"},
     {"from": "c1", "to": "n1", "when": "true"},
     {"from": "c1", "to": "e1", "when": "false"},
     {"from": "n1", "to": "e1"}
   ]
 }'::jsonb, 'system'),

('CLIENT_WELCOME', 'Приветственное письмо новому клиенту',
 'Через 1 минуту после регистрации клиента с e-mail отправляет приветственное письмо (пример узла «Задержка»).',
 'client.created', TRUE,
 '{
   "nodes": [
     {"id": "t1", "type": "TRIGGER",   "label": "Новый клиент", "x": 40, "y": 120, "config": {}},
     {"id": "c1", "type": "CONDITION", "label": "Указан e-mail", "x": 280, "y": 120,
      "config": {"logic": "AND", "conditions": [{"field": "email", "operator": "IS_NOT_EMPTY", "value": ""}]}},
     {"id": "d1", "type": "DELAY",     "label": "Подождать 1 мин", "x": 520, "y": 60, "config": {"minutes": 1}},
     {"id": "n1", "type": "NOTIFY",    "label": "Приветственное письмо", "x": 760, "y": 60,
      "config": {"channel": "EMAIL", "to": "{{email}}", "subject": "Добро пожаловать!",
                 "message": "Здравствуйте, {{clientName}}! Благодарим за сотрудничество. Ваш персональный менеджер: {{manager}}."}},
     {"id": "e1", "type": "END",       "label": "Конец", "x": 1000, "y": 120, "config": {}}
   ],
   "edges": [
     {"from": "t1", "to": "c1"},
     {"from": "c1", "to": "d1", "when": "true"},
     {"from": "c1", "to": "e1", "when": "false"},
     {"from": "d1", "to": "n1"},
     {"from": "n1", "to": "e1"}
   ]
 }'::jsonb, 'system');
