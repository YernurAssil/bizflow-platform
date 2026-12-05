package kz.bizflow.procurement.service;

import kz.bizflow.common.crypto.AesGcmEncryptor;
import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.procurement.client.InventoryClient;
import kz.bizflow.procurement.domain.PurchaseItem;
import kz.bizflow.procurement.domain.PurchaseOrder;
import kz.bizflow.procurement.domain.PurchaseRequest;
import kz.bizflow.procurement.repository.PurchaseOrderRepository;
import kz.bizflow.procurement.repository.PurchaseRequestRepository;
import kz.bizflow.procurement.repository.SupplierRepository;
import kz.bizflow.procurement.web.ProcurementDtos.PoDto;
import kz.bizflow.procurement.web.ProcurementDtos.ReceiveRequest;
import kz.bizflow.procurement.web.ProcurementDtos.ReceiveRequest.ReceiveLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Base64;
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

class ProcurementServiceTest {

    private InventoryClient inventory;
    private EventPublisher events;
    private ProcurementService service;
    private PurchaseOrder po;
    private PurchaseRequestRepository requests;

    @BeforeEach
    void setUp() {
        SupplierRepository suppliers = mock(SupplierRepository.class);
        requests = mock(PurchaseRequestRepository.class);
        PurchaseOrderRepository orders = mock(PurchaseOrderRepository.class);
        inventory = mock(InventoryClient.class);
        events = mock(EventPublisher.class);
        AesGcmEncryptor enc = new AesGcmEncryptor(Base64.getEncoder().encodeToString(new byte[32]));
        service = new ProcurementService(suppliers, requests, orders, inventory, enc, events, 1L);

        po = new PurchaseOrder();
        po.setId(1L);
        po.setNumber("PO-2026-00001");
        po.setWarehouseId(1L);
        PurchaseItem.OrderItem item = new PurchaseItem.OrderItem();
        ReflectionTestUtils.setField(item, "id", 11L);
        item.setProductId(5L);
        item.setSku("CHM-001");
        item.setName("Средство для посуды");
        item.setUnit("шт");
        item.setQuantity(new BigDecimal("100"));
        item.setPrice(new BigDecimal("500"));
        po.getItems().add(item);
        po.recalculate();
        when(orders.findById(1L)).thenReturn(Optional.of(po));
    }

    @Test
    void partialThenFullReceipt() {
        PoDto first = service.receive(1L, new ReceiveRequest(List.of(new ReceiveLine(11L, new BigDecimal("60")))));
        assertThat(first.status()).isEqualTo(PurchaseOrder.Status.PARTIALLY_RECEIVED);

        PoDto second = service.receive(1L, new ReceiveRequest(List.of(new ReceiveLine(11L, new BigDecimal("40")))));
        assertThat(second.status()).isEqualTo(PurchaseOrder.Status.RECEIVED);
        assertThat(second.receivedAt()).isNotNull();
        verify(inventory, times(2)).receive(any());
        verify(events, times(2)).publish(eq(EventTypes.PURCHASE_ORDER_RECEIVED), anyMap());
    }

    @Test
    void overReceiptIsRejected() {
        assertThatThrownBy(() -> service.receive(1L,
                new ReceiveRequest(List.of(new ReceiveLine(11L, new BigDecimal("101"))))))
                .isInstanceOf(ApiException.class);
        verify(inventory, never()).receive(any());
    }

    @Test
    void decisionOnlyForSubmittedRequests() {
        PurchaseRequest r = new PurchaseRequest();
        r.setId(3L);
        r.setStatus(PurchaseRequest.Status.DRAFT);
        when(requests.findById(3L)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.decide(3L, true, null)).isInstanceOf(ApiException.class);

        r.setStatus(PurchaseRequest.Status.SUBMITTED);
        assertThat(service.decide(3L, true, "ok").status()).isEqualTo(PurchaseRequest.Status.APPROVED);
    }
}
