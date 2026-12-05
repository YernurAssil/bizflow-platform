package kz.bizflow.inventory.service;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.Stock;
import kz.bizflow.inventory.repository.ProductRepository;
import kz.bizflow.inventory.repository.StockMovementRepository;
import kz.bizflow.inventory.repository.StockRepository;
import kz.bizflow.inventory.repository.WarehouseRepository;
import kz.bizflow.inventory.web.InventoryDtos.StockLine;
import kz.bizflow.inventory.web.InventoryDtos.StockOperationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockServiceTest {

    private StockRepository stockRepo;
    private EventPublisher events;
    private StockService service;
    private Product product;
    private Stock stock;

    @BeforeEach
    void setUp() {
        stockRepo = mock(StockRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        WarehouseRepository warehouses = mock(WarehouseRepository.class);
        StockMovementRepository movements = mock(StockMovementRepository.class);
        events = mock(EventPublisher.class);
        service = new StockService(stockRepo, products, warehouses, movements, events);

        product = new Product();
        product.setId(1L);
        product.setSku("FOD-001");
        product.setName("Рис 5 кг");
        product.setPurchasePrice(new BigDecimal("2400"));
        product.setMinStock(new BigDecimal("30"));
        stock = new Stock(1L, 1L);
        stock.setQuantity(new BigDecimal("100"));

        when(products.findById(1L)).thenReturn(Optional.of(product));
        when(warehouses.existsById(1L)).thenReturn(true);
        when(stockRepo.findForUpdate(1L, 1L)).thenReturn(Optional.of(stock));
        when(stockRepo.totalAvailable(1L)).thenAnswer(i -> stock.available());
        when(stockRepo.totalQuantity(1L)).thenAnswer(i -> stock.getQuantity());
        when(movements.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private static StockOperationRequest op(String qty) {
        return new StockOperationRequest("ORD-1", 1L, List.of(new StockLine(1L, new BigDecimal(qty), null)));
    }

    @Test
    void reserveDecreasesAvailableButNotQuantity() {
        service.reserve(op("40"));
        assertThat(stock.getQuantity()).isEqualByComparingTo("100");
        assertThat(stock.getReserved()).isEqualByComparingTo("40");
        assertThat(stock.available()).isEqualByComparingTo("60");
    }

    @Test
    void reserveIsAllOrNothing() {
        assertThatThrownBy(() -> service.reserve(op("150")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("FOD-001");
        assertThat(stock.getReserved()).isEqualByComparingTo("0");
    }

    @Test
    void shipWritesOffReservedAndRaisesLowStockOnce() {
        service.reserve(op("75"));
        service.ship(op("75"));
        assertThat(stock.getQuantity()).isEqualByComparingTo("25");
        assertThat(stock.getReserved()).isEqualByComparingTo("0");
        assertThat(product.isLowStockAlerted()).isTrue();
        verify(events, times(1)).publish(eq(EventTypes.STOCK_LOW), anyMap());
    }

    @Test
    void lowStockAlertResetsAfterReplenishment() {
        product.setLowStockAlerted(true);
        service.receive(kz.bizflow.inventory.domain.StockMovement.Type.RECEIPT, 1L, 1L, new BigDecimal("10"),
                new BigDecimal("2500"), "PO-1", null);
        assertThat(product.isLowStockAlerted()).isFalse();
        verify(events, never()).publish(eq(EventTypes.STOCK_LOW), anyMap());
    }

    @Test
    void receiptRecalculatesWeightedAverageCost() {
        service.receive(kz.bizflow.inventory.domain.StockMovement.Type.RECEIPT, 1L, 1L, new BigDecimal("100"),
                new BigDecimal("2600"), "PO-1", null);
        // (100 × 2400 + 100 × 2600) / 200 = 2500
        assertThat(product.getPurchasePrice()).isEqualByComparingTo("2500");
        assertThat(stock.getQuantity()).isEqualByComparingTo("200");
    }

    @Test
    void cannotIssueReservedGoods() {
        service.reserve(op("90"));
        assertThatThrownBy(() -> service.issue(kz.bizflow.inventory.domain.StockMovement.Type.WRITE_OFF, 1L, 1L,
                new BigDecimal("20"), null, "брак")).isInstanceOf(ApiException.class);
    }

    @Test
    void weightedAverageHandlesEmptyStock() {
        assertThat(StockService.weightedAverage(BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("5"),
                new BigDecimal("100"))).isEqualByComparingTo("100");
    }
}
