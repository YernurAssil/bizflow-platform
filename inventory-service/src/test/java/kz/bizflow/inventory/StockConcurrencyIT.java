package kz.bizflow.inventory;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.inventory.domain.Product;
import kz.bizflow.inventory.domain.StockMovement;
import kz.bizflow.inventory.domain.Warehouse;
import kz.bizflow.inventory.repository.ProductRepository;
import kz.bizflow.inventory.repository.StockRepository;
import kz.bizflow.inventory.repository.WarehouseRepository;
import kz.bizflow.inventory.service.StockService;
import kz.bizflow.inventory.web.InventoryDtos.StockLine;
import kz.bizflow.inventory.web.InventoryDtos.StockOperationRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест на реальной PostgreSQL (Testcontainers): одновременное резервирование
 * одного товара из 10 потоков не должно приводить к «перепродаже» — блокировка строки остатка
 * (SELECT ... FOR UPDATE) гарантирует корректность. Тест пропускается, если Docker недоступен.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "bizflow.demo-data=false",
        "bizflow.security.jwt-secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ="
})
class StockConcurrencyIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl() + "&currentSchema=inventory");
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @MockBean
    EventPublisher events;

    @Autowired
    StockService stockService;
    @Autowired
    ProductRepository products;
    @Autowired
    WarehouseRepository warehouses;
    @Autowired
    StockRepository stock;

    @Test
    void concurrentReservationsNeverOversell() throws Exception {
        Warehouse w = new Warehouse();
        w.setCode("IT-" + System.nanoTime() % 100000);
        w.setName("Тестовый склад");
        warehouses.save(w);
        Product p = new Product();
        p.setSku("IT-" + System.nanoTime());
        p.setName("Тестовый товар");
        p.setPurchasePrice(new BigDecimal("100"));
        p.setSalePrice(new BigDecimal("150"));
        products.save(p);
        stockService.receive(StockMovement.Type.RECEIPT, p.getId(), w.getId(), new BigDecimal("100"),
                new BigDecimal("100"), "IT", null);

        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            final int n = i;
            Callable<Boolean> task = () -> {
                try {
                    stockService.reserve(new StockOperationRequest("ORD-IT-" + n, w.getId(),
                            List.of(new StockLine(p.getId(), new BigDecimal("15"), null))));
                    return true;
                } catch (ApiException e) {
                    return false;
                }
            };
            results.add(pool.submit(task));
        }
        int ok = 0;
        for (Future<Boolean> f : results) {
            if (f.get()) {
                ok++;
            }
        }
        pool.shutdown();

        assertThat(ok).isEqualTo(6); // 6 × 15 = 90 ≤ 100; седьмое резервирование превысило бы остаток
        var row = stock.findByProductIdAndWarehouseId(p.getId(), w.getId()).orElseThrow();
        assertThat(row.getReserved()).isEqualByComparingTo("90");
        assertThat(row.available()).isEqualByComparingTo("10");
    }
}
