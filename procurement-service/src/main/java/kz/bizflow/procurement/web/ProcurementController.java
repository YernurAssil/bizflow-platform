package kz.bizflow.procurement.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.procurement.domain.PurchaseRequest;
import kz.bizflow.procurement.service.ProcurementService;
import kz.bizflow.procurement.web.ProcurementDtos.AutoRequestCreate;
import kz.bizflow.procurement.web.ProcurementDtos.CreatePoFromRequest;
import kz.bizflow.procurement.web.ProcurementDtos.DecisionRequest;
import kz.bizflow.procurement.web.ProcurementDtos.ItemRequest;
import kz.bizflow.procurement.web.ProcurementDtos.PoCreate;
import kz.bizflow.procurement.web.ProcurementDtos.PoDto;
import kz.bizflow.procurement.web.ProcurementDtos.ReceiveRequest;
import kz.bizflow.procurement.web.ProcurementDtos.RequestCreate;
import kz.bizflow.procurement.web.ProcurementDtos.RequestDto;
import kz.bizflow.procurement.web.ProcurementDtos.SupplierDto;
import kz.bizflow.procurement.web.ProcurementDtos.SupplierRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Закупки")
public class ProcurementController {

    private final ProcurementService service;

    public ProcurementController(ProcurementService service) {
        this.service = service;
    }

    // ---------- поставщики ----------

    @GetMapping("/api/suppliers")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public List<SupplierDto> suppliers() {
        return service.suppliers();
    }

    @PostMapping("/api/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PURCHASE_WRITE')")
    public SupplierDto createSupplier(@Valid @RequestBody SupplierRequest req) {
        return service.saveSupplier(null, req);
    }

    @PutMapping("/api/suppliers/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_WRITE')")
    public SupplierDto updateSupplier(@PathVariable Long id, @Valid @RequestBody SupplierRequest req) {
        return service.saveSupplier(id, req);
    }

    // ---------- заявки ----------

    @GetMapping("/api/purchase-requests")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public List<RequestDto> requests(@RequestParam(required = false) PurchaseRequest.Status status) {
        return service.requests(status);
    }

    @GetMapping("/api/purchase-requests/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public RequestDto request(@PathVariable Long id) {
        return service.request(id);
    }

    @PostMapping("/api/purchase-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PURCHASE_WRITE')")
    public RequestDto createRequest(@Valid @RequestBody RequestCreate req,
                                    @RequestParam(defaultValue = "false") boolean submit) {
        return service.createRequest(req.reason(), req.items(), PurchaseRequest.Source.MANUAL, submit);
    }

    @PostMapping("/api/purchase-requests/{id}/submit")
    @PreAuthorize("hasAuthority('PURCHASE_WRITE')")
    public RequestDto submit(@PathVariable Long id) {
        return service.submitRequest(id);
    }

    @Operation(summary = "Согласовать или отклонить заявку")
    @PostMapping("/api/purchase-requests/{id}/decision")
    @PreAuthorize("hasAuthority('PURCHASE_APPROVE')")
    public RequestDto decide(@PathVariable Long id, @Valid @RequestBody DecisionRequest req) {
        return service.decide(id, req.approved(), req.comment());
    }

    @Operation(summary = "Сформировать заказ поставщику по согласованной заявке")
    @PostMapping("/api/purchase-requests/{id}/order")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PURCHASE_WRITE')")
    public PoDto orderFromRequest(@PathVariable Long id, @Valid @RequestBody CreatePoFromRequest req) {
        return service.createPoFromRequest(id, req);
    }

    // ---------- заказы поставщикам ----------

    @GetMapping("/api/purchase-orders")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public List<PoDto> purchaseOrders() {
        return service.purchaseOrders();
    }

    @GetMapping("/api/purchase-orders/{id}")
    @PreAuthorize("hasAuthority('PURCHASE_READ')")
    public PoDto purchaseOrder(@PathVariable Long id) {
        return service.purchaseOrder(id);
    }

    @PostMapping("/api/purchase-orders")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PURCHASE_APPROVE')")
    public PoDto createPo(@Valid @RequestBody PoCreate req) {
        return service.createPo(req);
    }

    @Operation(summary = "Приёмка товара (частичная или полная) с оприходованием на склад")
    @PostMapping("/api/purchase-orders/{id}/receive")
    @PreAuthorize("hasAuthority('PURCHASE_WRITE') and hasAuthority('INVENTORY_WRITE')")
    public PoDto receive(@PathVariable Long id, @Valid @RequestBody ReceiveRequest req) {
        return service.receive(id, req);
    }

    @PostMapping("/api/purchase-orders/{id}/cancel")
    @PreAuthorize("hasAuthority('PURCHASE_APPROVE')")
    public PoDto cancel(@PathVariable Long id) {
        return service.cancelPo(id);
    }

    // ---------- внутренний API для движка процессов ----------

    @Operation(summary = "Автоматическая заявка на закупку (действие бизнес-процесса при низком остатке)")
    @PostMapping("/internal/purchase-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SYSTEM')")
    public RequestDto autoRequest(@Valid @RequestBody AutoRequestCreate req) {
        return service.createRequest(req.reason() != null ? req.reason() : "Автозаказ: остаток ниже минимального",
                List.of(new ItemRequest(req.productId(), req.quantity(), null)), PurchaseRequest.Source.AUTO_LOW_STOCK,
                true);
    }

    @PostMapping("/internal/purchase-requests/{id}/decision")
    @PreAuthorize("hasRole('SYSTEM')")
    public RequestDto autoDecision(@PathVariable Long id, @Valid @RequestBody DecisionRequest req) {
        return service.decide(id, req.approved(), req.comment());
    }
}
