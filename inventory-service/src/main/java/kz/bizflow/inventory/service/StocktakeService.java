package kz.bizflow.inventory.service;

import kz.bizflow.common.web.ApiException;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.Stock;
import kz.bizflow.inventory.domain.Stocktake;
import kz.bizflow.inventory.domain.StocktakeLine;
import kz.bizflow.inventory.domain.Warehouse;
import kz.bizflow.inventory.repository.ProductRepository;
import kz.bizflow.inventory.repository.StockRepository;
import kz.bizflow.inventory.repository.StocktakeRepository;
import kz.bizflow.inventory.repository.WarehouseRepository;
import kz.bizflow.inventory.web.InventoryDtos.StocktakeCountRequest;
import kz.bizflow.inventory.web.InventoryDtos.StocktakeDto;
import kz.bizflow.inventory.web.InventoryDtos.StocktakeLineDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Инвентаризация: фиксация учётных остатков → ввод фактических → проведение
 * (автоматические корректировки ADJUSTMENT на величину расхождений).
 */
@Service
public class StocktakeService {

    private final StocktakeRepository stocktakes;
    private final StockRepository stock;
    private final ProductRepository products;
    private final WarehouseRepository warehouses;
    private final StockService stockService;

    public StocktakeService(StocktakeRepository stocktakes, StockRepository stock, ProductRepository products,
                            WarehouseRepository warehouses, StockService stockService) {
        this.stocktakes = stocktakes;
        this.stock = stock;
        this.products = products;
        this.warehouses = warehouses;
        this.stockService = stockService;
    }

    @Transactional(readOnly = true)
    public List<StocktakeDto> list() {
        return stocktakes.findAllByOrderByCreatedAtDesc().stream().map(s -> toDto(s, false)).toList();
    }

    @Transactional(readOnly = true)
    public StocktakeDto get(Long id) {
        return toDto(find(id), true);
    }

    @Transactional
    public StocktakeDto create(Long warehouseId, String comment) {
        warehouses.findById(warehouseId).orElseThrow(() -> ApiException.notFound("Склад", warehouseId));
        Stocktake st = new Stocktake();
        st.setNumber("STK-" + Year.now() + "-" + String.format("%05d", stocktakes.nextNumber()));
        st.setWarehouseId(warehouseId);
        st.setComment(comment);
        Map<Long, Stock> byProduct = stock.findByWarehouseId(warehouseId).stream()
                .collect(Collectors.toMap(Stock::getProductId, Function.identity()));
        for (Product p : products.findAll()) {
            if (!p.isActive() && !byProduct.containsKey(p.getId())) {
                continue;
            }
            Stock s = byProduct.get(p.getId());
            st.getLines().add(new StocktakeLine(p.getId(), s == null ? java.math.BigDecimal.ZERO : s.getQuantity()));
        }
        return toDto(stocktakes.save(st), true);
    }

    @Transactional
    public StocktakeDto count(Long id, StocktakeCountRequest req) {
        Stocktake st = draft(id);
        Map<Long, StocktakeLine> lines = st.getLines().stream()
                .collect(Collectors.toMap(StocktakeLine::getId, Function.identity()));
        for (StocktakeCountRequest.CountLine c : req.lines()) {
            StocktakeLine line = lines.get(c.lineId());
            if (line == null) {
                throw ApiException.badRequest("Строка " + c.lineId() + " не принадлежит документу");
            }
            line.setActualQty(c.actualQty());
        }
        return toDto(st, true);
    }

    /** Проведение: строки без введённого факта считаются совпавшими с учётом. */
    @Transactional
    public StocktakeDto complete(Long id) {
        Stocktake st = draft(id);
        for (StocktakeLine line : st.getLines()) {
            if (line.getActualQty() != null && line.difference().signum() != 0) {
                stockService.adjustTo(line.getProductId(), st.getWarehouseId(), line.getActualQty(), st.getNumber());
            }
        }
        st.setStatus(Stocktake.Status.COMPLETED);
        st.setCompletedAt(Instant.now());
        return toDto(st, true);
    }

    @Transactional
    public StocktakeDto cancel(Long id) {
        Stocktake st = draft(id);
        st.setStatus(Stocktake.Status.CANCELLED);
        return toDto(st, false);
    }

    private Stocktake draft(Long id) {
        Stocktake st = find(id);
        if (st.getStatus() != Stocktake.Status.DRAFT) {
            throw ApiException.business("STOCKTAKE_CLOSED", "Документ уже проведён или отменён");
        }
        return st;
    }

    private Stocktake find(Long id) {
        return stocktakes.findById(id).orElseThrow(() -> ApiException.notFound("Инвентаризация", id));
    }

    private StocktakeDto toDto(Stocktake st, boolean withLines) {
        String whName = warehouses.findById(st.getWarehouseId()).map(Warehouse::getName).orElse(null);
        List<StocktakeLineDto> lines = List.of();
        if (withLines) {
            Map<Long, Product> map = products.findAllById(st.getLines().stream().map(StocktakeLine::getProductId).toList())
                    .stream().collect(Collectors.toMap(Product::getId, Function.identity()));
            lines = st.getLines().stream().map(l -> {
                Product p = map.get(l.getProductId());
                return new StocktakeLineDto(l.getId(), l.getProductId(), p.getSku(), p.getName(), p.getUnit(),
                        l.getExpectedQty(), l.getActualQty(), l.difference());
            }).toList();
        }
        return new StocktakeDto(st.getId(), st.getNumber(), st.getWarehouseId(), whName, st.getStatus().name(),
                st.getComment(), st.getCreatedAt(), st.getCreatedBy(), st.getCompletedAt(), lines);
    }
}
