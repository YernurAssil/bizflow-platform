package kz.bizflow.order.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class OrderCalculationTest {

    private static OrderItem item(String qty, String price, String discount, String cost) {
        OrderItem i = new OrderItem();
        i.setProductId(1L);
        i.setSku("SKU");
        i.setName("Товар");
        i.setUnit("шт");
        i.setQuantity(new BigDecimal(qty));
        i.setPrice(new BigDecimal(price));
        i.setDiscountPercent(new BigDecimal(discount));
        i.setCostPrice(new BigDecimal(cost));
        return i;
    }

    @Test
    void totalsWithVatIncludedAndDiscount() {
        Order o = new Order();
        o.setVatRate(new BigDecimal("16"));
        o.getItems().add(item("10", "1160", "0", "700"));   // 11 600
        o.getItems().add(item("2", "5000", "10", "3000"));  // 10 000 − 10 % = 9 000
        o.recalculate();

        assertThat(o.getSubtotal()).isEqualByComparingTo("21600");
        assertThat(o.getDiscountTotal()).isEqualByComparingTo("1000");
        assertThat(o.getTotal()).isEqualByComparingTo("20600");
        // НДС «в том числе»: 11 600 × 16/116 = 1 600; 9 000 × 16/116 = 1 241,38
        assertThat(o.getVatTotal()).isEqualByComparingTo("2841.38");
        assertThat(o.getCostTotal()).isEqualByComparingTo("13000");
    }

    @ParameterizedTest
    @CsvSource({
            "DRAFT, CONFIRMED, true",
            "DRAFT, SHIPPED, false",
            "PENDING_APPROVAL, CONFIRMED, true",
            "CONFIRMED, SHIPPED, true",
            "CONFIRMED, DRAFT, false",
            "SHIPPED, CANCELLED, false",
            "COMPLETED, CANCELLED, false",
            "CANCELLED, CONFIRMED, false"
    })
    void stateMachineTransitions(OrderStatus from, OrderStatus to, boolean allowed) {
        assertThat(from.canMoveTo(to)).isEqualTo(allowed);
    }
}
