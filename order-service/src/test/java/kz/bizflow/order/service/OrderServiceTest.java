package kz.bizflow.order.service;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.order.client.RemoteClients.ClientBrief;
import kz.bizflow.order.client.RemoteClients.CrmClient;
import kz.bizflow.order.client.RemoteClients.InventoryClient;
import kz.bizflow.order.client.RemoteClients.ProductInfo;
import kz.bizflow.order.domain.Order;
import kz.bizflow.order.domain.OrderStatus;
import kz.bizflow.order.repository.OrderRepository;
import kz.bizflow.order.repository.OrderStatusHistoryRepository;
import kz.bizflow.order.web.OrderDtos.ItemRequest;
import kz.bizflow.order.web.OrderDtos.OrderDto;
import kz.bizflow.order.web.OrderDtos.OrderRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceTest {

    private OrderRepository orders;
    private InventoryClient inventory;
    private EventPublisher events;
    private OrderService service;
    private Order saved;

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepository.class);
        OrderStatusHistoryRepository history = mock(OrderStatusHistoryRepository.class);
        inventory = mock(InventoryClient.class);
        CrmClient crm = mock(CrmClient.class);
        events = mock(EventPublisher.class);
        service = new OrderService(orders, history, inventory, crm, events, new BigDecimal("16"), 1L);

        when(crm.client(5L)).thenReturn(new ClientBrief(5L, "ТОО «Клиент»", "WHOLESALE", "c@x.kz"));
        when(inventory.products(any())).thenReturn(List.of(new ProductInfo(1L, "FOD-001", "Рис", "упак",
                new BigDecimal("3450"), new BigDecimal("2400"), new BigDecimal("100"), true)));
        when(orders.nextNumber()).thenReturn(42L);
        when(orders.save(any())).thenAnswer(inv -> {
            saved = inv.getArgument(0);
            saved.setId(100L);
            return saved;
        });
        when(orders.findById(100L)).thenAnswer(inv -> Optional.ofNullable(saved));
        when(history.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private OrderDto createDraft() {
        return service.create(new OrderRequest(5L, null, null, null, null,
                List.of(new ItemRequest(1L, new BigDecimal("3"), null, null))));
    }

    @Test
    void createUsesCatalogPriceAndPublishesEvent() {
        OrderDto dto = createDraft();
        assertThat(dto.number()).endsWith("-000042");
        assertThat(dto.status()).isEqualTo(OrderStatus.DRAFT);
        assertThat(dto.total()).isEqualByComparingTo("10350");
        verify(events).publish(eq(EventTypes.ORDER_CREATED), anyMap());
    }

    @Test
    void confirmReservesStock() {
        createDraft();
        OrderDto dto = service.changeStatus(100L, OrderStatus.CONFIRMED, null);
        assertThat(dto.status()).isEqualTo(OrderStatus.CONFIRMED);
        verify(inventory).reserve(any());
    }

    @Test
    void insufficientStockKeepsOrderInDraft() {
        createDraft();
        doThrow(new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_STOCK", "Недостаточно"))
                .when(inventory).reserve(any());
        assertThatThrownBy(() -> service.changeStatus(100L, OrderStatus.CONFIRMED, null))
                .isInstanceOf(ApiException.class);
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.DRAFT);
    }

    @Test
    void cancelConfirmedOrderReleasesReservation() {
        createDraft();
        service.changeStatus(100L, OrderStatus.CONFIRMED, null);
        service.changeStatus(100L, OrderStatus.CANCELLED, "Клиент отказался");
        verify(inventory).release(any());
        assertThat(saved.getCancelReason()).isEqualTo("Клиент отказался");
    }

    @Test
    void cancelDraftDoesNotTouchInventory() {
        createDraft();
        service.changeStatus(100L, OrderStatus.CANCELLED, null);
        verify(inventory, never()).release(any());
    }

    @Test
    void invalidTransitionIsRejected() {
        createDraft();
        assertThatThrownBy(() -> service.changeStatus(100L, OrderStatus.SHIPPED, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("недопустим");
    }

    @Test
    void paidAndShippedOrderIsCompletedAutomatically() {
        createDraft();
        service.changeStatus(100L, OrderStatus.CONFIRMED, null);
        service.onFullyPaid(100L);
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        service.changeStatus(100L, OrderStatus.SHIPPED, null);
        assertThat(saved.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        verify(inventory).ship(any());
    }
}
