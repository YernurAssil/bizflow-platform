package kz.bizflow.inventory.service;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.Stock;
import kz.bizflow.inventory.domain.StockMovement;
import kz.bizflow.inventory.repository.ProductRepository;
import kz.bizflow.inventory.repository.StockMovementRepository;
import kz.bizflow.inventory.repository.StockRepository;
import kz.bizflow.inventory.repository.WarehouseRepository;
import kz.bizflow.inventory.web.InventoryDtos.MovementRequest;
import kz.bizflow.inventory.web.InventoryDtos.ShortageDto;
import kz.bizflow.inventory.web.InventoryDtos.StockLine;
import kz.bizflow.inventory.web.InventoryDtos.StockOperationRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Ядро складского учёта. Все изменения остатков проходят через этот сервис:
 * каждая операция блокирует строку остатка, проверяет инварианты (остаток ≥ резерв ≥ 0),
 * пишет запись в журнал движений и проверяет порог минимального остатка.
 */
@Service
public class StockService {

    private final StockRepository stockRepo;
    private final ProductRepository products;
    private final WarehouseRepository warehouses;
    private final StockMovementRepository movements;
    private final EventPublisher events;

    public StockService(StockRepository stockRepo, ProductRepository products, WarehouseRepository warehouses,
                        StockMovementRepository movements, EventPublisher events) {
        this.stockRepo = stockRepo;
        this.products = products;
        this.warehouses = warehouses;
        this.movements = movements;
        this.events = events;
    }

    /** Ручная операция из интерфейса кладовщика. */
    @Transactional
    public StockMovement manual(MovementRequest req) {
        return switch (req.type()) {
            case RECEIPT, RETURN -> receive(req.type(), req.productId(), require(req.warehouseToId(), "склад-получатель"),
                    req.quantity(), req.unitCost(), req.documentRef(), req.comment());
            case ISSUE, WRITE_OFF -> issue(req.type(), req.productId(), require(req.warehouseFromId(), "склад-отправитель"),
                    req.quantity(), req.documentRef(), req.comment());
            case TRANSFER -> transfer(req.productId(), require(req.warehouseFromId(), "склад-отправитель"),
                    require(req.warehouseToId(), "склад-получатель"), req.quantity(), req.documentRef(), req.comment());
            case ADJUSTMENT, SALE -> throw ApiException.badRequest(
                    "Операции ADJUSTMENT и SALE создаются только документами (инвентаризация, отгрузка заказа)");
        };
    }

    /** Поступление: увеличивает остаток и пересчитывает средневзвешенную себестоимость. */
    @Transactional
    public StockMovement receive(StockMovement.Type type, Long productId, Long warehouseId, BigDecimal qty,
                                 BigDecimal unitCost, String docRef, String comment) {
        Product product = product(productId);
        checkWarehouse(warehouseId);
        Stock stock = lockOrCreate(productId, warehouseId);
        BigDecimal cost = unitCost != null ? unitCost : product.getPurchasePrice();
        if (type == StockMovement.Type.RECEIPT && unitCost != null) {
            BigDecimal totalBefore = stockRepo.totalQuantity(productId);
            product.setPurchasePrice(weightedAverage(totalBefore, product.getPurchasePrice(), qty, unitCost));
        }
        stock.setQuantity(stock.getQuantity().add(qty));
        StockMovement m = movements.save(new StockMovement(type, productId, null, warehouseId, qty, cost, docRef, comment));
        stockRepo.flush();
        checkLowStock(product, warehouseId);
        return m;
    }

    /** Расход (списание) из свободного, незарезервированного остатка. */
    @Transactional
    public StockMovement issue(StockMovement.Type type, Long productId, Long warehouseId, BigDecimal qty,
                               String docRef, String comment) {
        Product product = product(productId);
        Stock stock = lockOrCreate(productId, warehouseId);
        if (stock.available().compareTo(qty) < 0) {
            throw ApiException.business("INSUFFICIENT_STOCK", String.format(
                    "Недостаточно товара «%s»: требуется %s, доступно %s", product.getName(),
                    qty.stripTrailingZeros().toPlainString(), stock.available().stripTrailingZeros().toPlainString()));
        }
        stock.setQuantity(stock.getQuantity().subtract(qty));
        StockMovement m = movements.save(new StockMovement(type, productId, warehouseId, null, qty,
                product.getPurchasePrice(), docRef, comment));
        stockRepo.flush();
        checkLowStock(product, warehouseId);
        return m;
    }

    @Transactional
    public StockMovement transfer(Long productId, Long fromId, Long toId, BigDecimal qty, String docRef, String comment) {
        if (fromId.equals(toId)) {
            throw ApiException.badRequest("Склады отправителя и получателя совпадают");
        }
        Product product = product(productId);
        checkWarehouse(toId);
        // блокируем в порядке возрастания id склада — защита от взаимоблокировок
        Stock first = lockOrCreate(productId, Math.min(fromId, toId));
        Stock second = lockOrCreate(productId, Math.max(fromId, toId));
        Stock from = fromId < toId ? first : second;
        Stock to = fromId < toId ? second : first;
        if (from.available().compareTo(qty) < 0) {
            throw ApiException.business("INSUFFICIENT_STOCK", "Недостаточно свободного остатка для перемещения");
        }
        from.setQuantity(from.getQuantity().subtract(qty));
        to.setQuantity(to.getQuantity().add(qty));
        return movements.save(new StockMovement(StockMovement.Type.TRANSFER, productId, fromId, toId, qty,
                product.getPurchasePrice(), docRef, comment));
    }

    /** Корректировка остатка до фактического значения (по результатам инвентаризации). */
    @Transactional
    public void adjustTo(Long productId, Long warehouseId, BigDecimal actual, String docRef) {
        Product product = product(productId);
        Stock stock = lockOrCreate(productId, warehouseId);
        BigDecimal diff = actual.subtract(stock.getQuantity());
        if (diff.signum() == 0) {
            return;
        }
        if (actual.compareTo(stock.getReserved()) < 0) {
            throw ApiException.business("RESERVED_EXCEEDS_ACTUAL", "Фактический остаток «" + product.getName()
                    + "» меньше зарезервированного под заказы; сначала скорректируйте заказы");
        }
        stock.setQuantity(actual);
        movements.save(new StockMovement(StockMovement.Type.ADJUSTMENT, productId,
                diff.signum() < 0 ? warehouseId : null, diff.signum() > 0 ? warehouseId : null, diff.abs(),
                product.getPurchasePrice(), docRef, diff.signum() > 0 ? "Излишек" : "Недостача"));
        stockRepo.flush();
        checkLowStock(product, warehouseId);
    }

    // ------------------- операции по документам (внутренний API) -------------------

    /** Резервирование под заказ по принципу «всё или ничего». */
    @Transactional
    public void reserve(StockOperationRequest req) {
        checkWarehouse(req.warehouseId());
        List<StockLine> lines = merged(req.lines());
        List<ShortageDto> shortages = new ArrayList<>();
        Map<Long, Stock> locked = new HashMap<>();
        for (StockLine line : lines) {
            Stock s = lockOrCreate(line.productId(), req.warehouseId());
            locked.put(line.productId(), s);
            if (s.available().compareTo(line.quantity()) < 0) {
                Product p = product(line.productId());
                shortages.add(new ShortageDto(p.getId(), p.getSku(), p.getName(), line.quantity(), s.available()));
            }
        }
        if (!shortages.isEmpty()) {
            String text = shortages.stream().map(sh -> String.format("%s «%s»: нужно %s, доступно %s", sh.sku(),
                            sh.name(), sh.requested().stripTrailingZeros().toPlainString(),
                            sh.available().stripTrailingZeros().toPlainString()))
                    .collect(Collectors.joining("; "));
            throw ApiException.business("INSUFFICIENT_STOCK", "Недостаточно товара на складе: " + text);
        }
        for (StockLine line : lines) {
            Stock s = locked.get(line.productId());
            s.setReserved(s.getReserved().add(line.quantity()));
        }
        stockRepo.flush();
        lines.forEach(l -> checkLowStock(product(l.productId()), req.warehouseId()));
    }

    /** Снятие резерва (отмена заказа). Идемпотентно: резерв не может стать отрицательным. */
    @Transactional
    public void release(StockOperationRequest req) {
        for (StockLine line : merged(req.lines())) {
            Stock s = lockOrCreate(line.productId(), req.warehouseId());
            s.setReserved(s.getReserved().subtract(line.quantity()).max(BigDecimal.ZERO));
        }
    }

    /**
     * Отгрузка заказа: списывает зарезервированный товар (движение SALE).
     * Идемпотентно по номеру документа — повторный вызов не приводит к двойному списанию.
     */
    @Transactional
    public void ship(StockOperationRequest req) {
        if (movements.exists(StockMovementRepository.filter(null, StockMovement.Type.SALE, null, null, null)
                .and((r, q, cb) -> cb.equal(r.get("documentRef"), req.documentRef())))) {
            return;
        }
        for (StockLine line : merged(req.lines())) {
            Product p = product(line.productId());
            Stock s = lockOrCreate(line.productId(), req.warehouseId());
            if (s.getQuantity().compareTo(line.quantity()) < 0) {
                throw ApiException.business("INSUFFICIENT_STOCK", "Недостаточно товара «" + p.getName() + "» для отгрузки");
            }
            s.setQuantity(s.getQuantity().subtract(line.quantity()));
            s.setReserved(s.getReserved().subtract(line.quantity()).max(BigDecimal.ZERO));
            movements.save(new StockMovement(StockMovement.Type.SALE, p.getId(), req.warehouseId(), null,
                    line.quantity(), p.getPurchasePrice(), req.documentRef(), "Отгрузка по заказу"));
        }
        stockRepo.flush();
        merged(req.lines()).forEach(l -> checkLowStock(product(l.productId()), req.warehouseId()));
    }

    /** Поступление по документу закупки. */
    @Transactional
    public void receiveDocument(StockOperationRequest req) {
        for (StockLine line : req.lines()) {
            receive(StockMovement.Type.RECEIPT, line.productId(), req.warehouseId(), line.quantity(), line.unitCost(),
                    req.documentRef(), "Поступление от поставщика");
        }
    }

    // ------------------- вспомогательные методы -------------------

    /**
     * Контроль минимального остатка. Событие stock.low публикуется один раз при пересечении порога вниз
     * (флаг low_stock_alerted) и сбрасывается, когда остаток восстановлен.
     */
    void checkLowStock(Product product, Long warehouseId) {
        BigDecimal available = stockRepo.totalAvailable(product.getId());
        boolean low = product.getMinStock().signum() > 0 && available.compareTo(product.getMinStock()) <= 0;
        if (low && !product.isLowStockAlerted()) {
            product.setLowStockAlerted(true);
            Map<String, Object> payload = new HashMap<>();
            payload.put("productId", product.getId());
            payload.put("sku", product.getSku());
            payload.put("productName", product.getName());
            payload.put("available", available);
            payload.put("minStock", product.getMinStock());
            payload.put("warehouseId", warehouseId);
            // рекомендуемое количество к заказу: довести остаток до двойного минимума
            payload.put("suggestedQuantity", product.getMinStock().multiply(BigDecimal.valueOf(2)).subtract(available)
                    .max(BigDecimal.ONE));
            payload.put("unit", product.getUnit());
            payload.put("purchasePrice", product.getPurchasePrice());
            events.publish(EventTypes.STOCK_LOW, payload);
        } else if (!low && product.isLowStockAlerted()) {
            product.setLowStockAlerted(false);
        }
    }

    static BigDecimal weightedAverage(BigDecimal qtyBefore, BigDecimal costBefore, BigDecimal qtyIn, BigDecimal costIn) {
        BigDecimal before = qtyBefore.max(BigDecimal.ZERO);
        BigDecimal totalQty = before.add(qtyIn);
        if (totalQty.signum() == 0) {
            return costIn;
        }
        return before.multiply(costBefore).add(qtyIn.multiply(costIn)).divide(totalQty, 2, RoundingMode.HALF_UP);
    }

    private Stock lockOrCreate(Long productId, Long warehouseId) {
        return stockRepo.findForUpdate(productId, warehouseId)
                .orElseGet(() -> stockRepo.saveAndFlush(new Stock(productId, warehouseId)));
    }

    /** Объединяет повторяющиеся позиции и сортирует по id товара (единый порядок блокировок). */
    private static List<StockLine> merged(List<StockLine> lines) {
        Map<Long, BigDecimal> qty = new HashMap<>();
        for (StockLine l : lines) {
            qty.merge(l.productId(), l.quantity(), BigDecimal::add);
        }
        return qty.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new StockLine(e.getKey(), e.getValue(), null))
                .sorted(Comparator.comparing(StockLine::productId)).toList();
    }

    private Product product(Long id) {
        return products.findById(id).orElseThrow(() -> ApiException.notFound("Товар", id));
    }

    private void checkWarehouse(Long id) {
        if (!warehouses.existsById(id)) {
            throw ApiException.notFound("Склад", id);
        }
    }

    private static Long require(Long value, String name) {
        if (value == null) {
            throw ApiException.badRequest("Не указан " + name);
        }
        return value;
    }
}
