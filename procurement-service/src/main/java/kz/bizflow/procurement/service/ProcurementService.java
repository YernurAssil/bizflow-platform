package kz.bizflow.procurement.service;

import kz.bizflow.common.crypto.AesGcmEncryptor;
import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.procurement.client.InventoryClient;
import kz.bizflow.procurement.client.InventoryClient.ProductInfo;
import kz.bizflow.procurement.client.InventoryClient.StockLine;
import kz.bizflow.procurement.client.InventoryClient.StockOperation;
import kz.bizflow.procurement.domain.PurchaseItem;
import kz.bizflow.procurement.domain.PurchaseOrder;
import kz.bizflow.procurement.domain.PurchaseRequest;
import kz.bizflow.procurement.domain.Supplier;
import kz.bizflow.procurement.repository.PurchaseOrderRepository;
import kz.bizflow.procurement.repository.PurchaseRequestRepository;
import kz.bizflow.procurement.repository.SupplierRepository;
import kz.bizflow.procurement.web.ProcurementDtos.CreatePoFromRequest;
import kz.bizflow.procurement.web.ProcurementDtos.ItemRequest;
import kz.bizflow.procurement.web.ProcurementDtos.PoCreate;
import kz.bizflow.procurement.web.ProcurementDtos.PoDto;
import kz.bizflow.procurement.web.ProcurementDtos.ReceiveRequest;
import kz.bizflow.procurement.web.ProcurementDtos.RequestDto;
import kz.bizflow.procurement.web.ProcurementDtos.SupplierDto;
import kz.bizflow.procurement.web.ProcurementDtos.SupplierRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Процесс закупки: заявка (DRAFT → SUBMITTED → APPROVED/REJECTED) → заказ поставщику (ORDERED)
 * → приёмка товара (частичная или полная) с оприходованием на склад.
 */
@Service
public class ProcurementService {

    private final SupplierRepository suppliers;
    private final PurchaseRequestRepository requests;
    private final PurchaseOrderRepository purchaseOrders;
    private final InventoryClient inventory;
    private final AesGcmEncryptor encryptor;
    private final EventPublisher events;
    private final Long defaultWarehouseId;

    public ProcurementService(SupplierRepository suppliers, PurchaseRequestRepository requests,
                              PurchaseOrderRepository purchaseOrders, InventoryClient inventory,
                              AesGcmEncryptor encryptor, EventPublisher events,
                              @Value("${bizflow.default-warehouse-id:1}") Long defaultWarehouseId) {
        this.suppliers = suppliers;
        this.requests = requests;
        this.purchaseOrders = purchaseOrders;
        this.inventory = inventory;
        this.encryptor = encryptor;
        this.events = events;
        this.defaultWarehouseId = defaultWarehouseId;
    }

    // ------------------------------ поставщики ------------------------------

    @Transactional(readOnly = true)
    public List<SupplierDto> suppliers() {
        return suppliers.findAllByOrderByNameAsc().stream().map(SupplierDto::from).toList();
    }

    @Transactional
    public SupplierDto saveSupplier(Long id, SupplierRequest req) {
        Supplier s = id == null ? new Supplier()
                : suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Поставщик", id));
        String bin = req.bin() == null || req.bin().isBlank() ? null : req.bin().trim();
        String hash = encryptor.blindIndex(bin);
        if (hash != null) {
            suppliers.findByBinHash(hash).filter(other -> !other.getId().equals(s.getId())).ifPresent(other -> {
                throw ApiException.conflict("DUPLICATE_BIN", "Поставщик с таким БИН уже существует");
            });
        }
        s.setName(req.name().trim());
        s.setBin(bin);
        s.setBinHash(hash);
        s.setContactPerson(req.contactPerson());
        s.setPhone(req.phone());
        s.setEmail(req.email());
        s.setAddress(req.address());
        s.setPaymentTermsDays(req.paymentTermsDays());
        s.setLeadTimeDays(req.leadTimeDays());
        s.setRating(req.rating());
        if (req.active() != null) {
            s.setActive(req.active());
        }
        return SupplierDto.from(suppliers.save(s));
    }

    // ------------------------------ заявки ------------------------------

    @Transactional(readOnly = true)
    public List<RequestDto> requests(PurchaseRequest.Status status) {
        List<PurchaseRequest> list = status == null ? requests.findAllByOrderByCreatedAtDesc()
                : requests.findByStatusOrderByCreatedAtDesc(status);
        return list.stream().map(RequestDto::from).toList();
    }

    @Transactional(readOnly = true)
    public RequestDto request(Long id) {
        return RequestDto.from(findRequest(id));
    }

    @Transactional
    public RequestDto createRequest(String reason, List<ItemRequest> items, PurchaseRequest.Source source,
                                    boolean submit) {
        PurchaseRequest r = new PurchaseRequest();
        r.setNumber("PR-" + Year.now() + "-" + String.format("%05d", requests.nextNumber()));
        r.setReason(reason);
        r.setSource(source);
        Map<Long, ProductInfo> products = products(items);
        for (ItemRequest i : items) {
            ProductInfo p = products.get(i.productId());
            PurchaseItem.RequestItem item = new PurchaseItem.RequestItem();
            item.setProductId(p.id());
            item.setSku(p.sku());
            item.setName(p.name());
            item.setUnit(p.unit());
            item.setQuantity(i.quantity());
            item.setEstimatedPrice(i.price() != null ? i.price() : p.purchasePrice());
            r.getItems().add(item);
        }
        PurchaseRequest saved = requests.save(r);
        if (submit) {
            submit(saved);
        }
        return RequestDto.from(saved);
    }

    @Transactional
    public RequestDto submitRequest(Long id) {
        PurchaseRequest r = findRequest(id);
        if (r.getStatus() != PurchaseRequest.Status.DRAFT) {
            throw ApiException.business("INVALID_STATUS", "Отправить на согласование можно только черновик");
        }
        submit(r);
        return RequestDto.from(r);
    }

    private void submit(PurchaseRequest r) {
        r.setStatus(PurchaseRequest.Status.SUBMITTED);
        Map<String, Object> payload = new HashMap<>();
        payload.put("requestId", r.getId());
        payload.put("requestNumber", r.getNumber());
        payload.put("estimatedTotal", r.estimatedTotal());
        payload.put("itemsCount", r.getItems().size());
        payload.put("source", r.getSource().name());
        payload.put("reason", r.getReason());
        payload.put("requestedBy", CurrentUser.username());
        events.publish(EventTypes.PURCHASE_REQUEST_SUBMITTED, payload);
    }

    /** Согласование заявки (вручную или действием бизнес-процесса). */
    @Transactional
    public RequestDto decide(Long id, boolean approved, String comment) {
        PurchaseRequest r = findRequest(id);
        if (r.getStatus() != PurchaseRequest.Status.SUBMITTED) {
            throw ApiException.business("INVALID_STATUS", "Решение принимается только по заявке на согласовании");
        }
        r.setStatus(approved ? PurchaseRequest.Status.APPROVED : PurchaseRequest.Status.REJECTED);
        r.setDecidedBy(CurrentUser.username());
        r.setDecidedAt(Instant.now());
        r.setDecisionComment(comment);
        return RequestDto.from(r);
    }

    // ------------------------------ заказы поставщикам ------------------------------

    @Transactional(readOnly = true)
    public List<PoDto> purchaseOrders() {
        return purchaseOrders.findAllByOrderByCreatedAtDesc().stream().map(PoDto::from).toList();
    }

    @Transactional(readOnly = true)
    public PoDto purchaseOrder(Long id) {
        return PoDto.from(findPo(id));
    }

    @Transactional
    public PoDto createPoFromRequest(Long requestId, CreatePoFromRequest req) {
        PurchaseRequest r = findRequest(requestId);
        if (r.getStatus() != PurchaseRequest.Status.APPROVED) {
            throw ApiException.business("NOT_APPROVED", "Заказ поставщику формируется только по согласованной заявке");
        }
        List<ItemRequest> items = r.getItems().stream()
                .map(i -> new ItemRequest(i.getProductId(), i.getQuantity(), i.getEstimatedPrice())).toList();
        PurchaseOrder po = buildPo(req.supplierId(), req.warehouseId(), req.expectedDate(), req.comment(), items);
        po.setRequestId(r.getId());
        r.setStatus(PurchaseRequest.Status.ORDERED);
        return PoDto.from(purchaseOrders.save(po));
    }

    @Transactional
    public PoDto createPo(PoCreate req) {
        return PoDto.from(purchaseOrders.save(buildPo(req.supplierId(), req.warehouseId(), req.expectedDate(),
                req.comment(), req.items())));
    }

    private PurchaseOrder buildPo(Long supplierId, Long warehouseId, LocalDate expected, String comment,
                                  List<ItemRequest> items) {
        Supplier s = suppliers.findById(supplierId).orElseThrow(() -> ApiException.notFound("Поставщик", supplierId));
        if (!s.isActive()) {
            throw ApiException.business("SUPPLIER_INACTIVE", "Поставщик неактивен");
        }
        PurchaseOrder po = new PurchaseOrder();
        po.setNumber("PO-" + Year.now() + "-" + String.format("%05d", purchaseOrders.nextNumber()));
        po.setSupplierId(s.getId());
        po.setSupplierName(s.getName());
        po.setWarehouseId(warehouseId != null ? warehouseId : defaultWarehouseId);
        po.setExpectedDate(expected != null ? expected : LocalDate.now().plusDays(s.getLeadTimeDays()));
        po.setComment(comment);
        Map<Long, ProductInfo> products = products(items);
        for (ItemRequest i : items) {
            ProductInfo p = products.get(i.productId());
            PurchaseItem.OrderItem item = new PurchaseItem.OrderItem();
            item.setProductId(p.id());
            item.setSku(p.sku());
            item.setName(p.name());
            item.setUnit(p.unit());
            item.setQuantity(i.quantity());
            item.setPrice(i.price() != null ? i.price() : p.purchasePrice());
            po.getItems().add(item);
        }
        po.recalculate();
        return po;
    }

    /**
     * Приёмка товара по заказу поставщику: оприходование на склад по цене закупки
     * (склад пересчитывает средневзвешенную себестоимость), обновление статуса заказа.
     */
    @Transactional
    public PoDto receive(Long poId, ReceiveRequest req) {
        PurchaseOrder po = findPo(poId);
        if (po.getStatus() == PurchaseOrder.Status.RECEIVED || po.getStatus() == PurchaseOrder.Status.CANCELLED) {
            throw ApiException.business("PO_CLOSED", "Заказ поставщику закрыт");
        }
        Map<Long, PurchaseItem.OrderItem> byId = po.getItems().stream()
                .collect(Collectors.toMap(PurchaseItem.OrderItem::getId, Function.identity()));
        List<StockLine> lines = new ArrayList<>();
        for (ReceiveRequest.ReceiveLine line : req.lines()) {
            PurchaseItem.OrderItem item = byId.get(line.itemId());
            if (item == null) {
                throw ApiException.badRequest("Строка " + line.itemId() + " не принадлежит заказу");
            }
            if (line.quantity().compareTo(item.remaining()) > 0) {
                throw ApiException.business("OVER_RECEIPT", "По позиции «" + item.getName()
                        + "» принимается больше, чем заказано (осталось " + item.remaining().stripTrailingZeros().toPlainString() + ")");
            }
            item.setReceivedQuantity(item.getReceivedQuantity().add(line.quantity()));
            lines.add(new StockLine(item.getProductId(), line.quantity(), item.getPrice()));
        }
        inventory.receive(new StockOperation(po.getNumber(), po.getWarehouseId(), lines));
        boolean complete = po.getItems().stream().allMatch(i -> i.remaining().signum() == 0);
        po.setStatus(complete ? PurchaseOrder.Status.RECEIVED : PurchaseOrder.Status.PARTIALLY_RECEIVED);
        if (complete) {
            po.setReceivedAt(Instant.now());
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("purchaseOrderId", po.getId());
        payload.put("purchaseOrderNumber", po.getNumber());
        payload.put("supplierName", po.getSupplierName());
        payload.put("total", po.getTotal());
        payload.put("complete", complete);
        events.publish(EventTypes.PURCHASE_ORDER_RECEIVED, payload);
        return PoDto.from(po);
    }

    @Transactional
    public PoDto cancelPo(Long id) {
        PurchaseOrder po = findPo(id);
        if (po.getStatus() != PurchaseOrder.Status.ORDERED) {
            throw ApiException.business("PO_RECEIVING", "Отменить можно только заказ без принятого товара");
        }
        po.setStatus(PurchaseOrder.Status.CANCELLED);
        return PoDto.from(po);
    }

    private Map<Long, ProductInfo> products(List<ItemRequest> items) {
        Map<Long, ProductInfo> map = inventory.products(items.stream().map(ItemRequest::productId).distinct().toList())
                .stream().collect(Collectors.toMap(ProductInfo::id, Function.identity()));
        for (ItemRequest i : items) {
            if (!map.containsKey(i.productId())) {
                throw ApiException.notFound("Товар", i.productId());
            }
        }
        return map;
    }

    private PurchaseRequest findRequest(Long id) {
        return requests.findById(id).orElseThrow(() -> ApiException.notFound("Заявка", id));
    }

    private PurchaseOrder findPo(Long id) {
        return purchaseOrders.findById(id).orElseThrow(() -> ApiException.notFound("Заказ поставщику", id));
    }
}
