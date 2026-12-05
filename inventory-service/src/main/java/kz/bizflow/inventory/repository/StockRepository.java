package kz.bizflow.inventory.repository;

import jakarta.persistence.LockModeType;
import kz.bizflow.inventory.domain.Stock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface StockRepository extends JpaRepository<Stock, Long> {

    /**
     * Блокировка строки остатка (SELECT ... FOR UPDATE) — исключает «гонку» при одновременном
     * резервировании одного товара несколькими заказами.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Stock s where s.productId = :productId and s.warehouseId = :warehouseId")
    Optional<Stock> findForUpdate(@Param("productId") Long productId, @Param("warehouseId") Long warehouseId);

    Optional<Stock> findByProductIdAndWarehouseId(Long productId, Long warehouseId);

    List<Stock> findByWarehouseId(Long warehouseId);

    List<Stock> findByProductId(Long productId);

    @Query("select coalesce(sum(s.quantity), 0) from Stock s where s.productId = :productId")
    BigDecimal totalQuantity(@Param("productId") Long productId);

    @Query("select coalesce(sum(s.quantity - s.reserved), 0) from Stock s where s.productId = :productId")
    BigDecimal totalAvailable(@Param("productId") Long productId);
}
