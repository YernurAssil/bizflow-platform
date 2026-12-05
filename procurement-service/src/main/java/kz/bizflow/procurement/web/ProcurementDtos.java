package kz.bizflow.procurement.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import kz.bizflow.procurement.domain.PurchaseItem;
import kz.bizflow.procurement.domain.PurchaseOrder;
import kz.bizflow.procurement.domain.PurchaseRequest;
import kz.bizflow.procurement.domain.Supplier;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ProcurementDtos {

    private ProcurementDtos() {
    }

    public record SupplierRequest(@NotBlank @Size(max = 200) String name,
                                  @Pattern(regexp = "^$|^\\d{12}$", message = "БИН — 12 цифр") String bin,
                                  @Size(max = 150) String contactPerson,
                                  @Size(max = 30) String phone,
                                  @Email String email,
                                  @Size(max = 300) String address,
                                  @Min(0) int paymentTermsDays,
                                  @Min(0) int leadTimeDays,
                                  @Min(1) @Max(5) int rating,
                                  Boolean active) {
    }

    public record SupplierDto(Long id, String name, String bin, String contactPerson, String phone, String email,
                              String address, int paymentTermsDays, int leadTimeDays, int rating, boolean active) {
        public static SupplierDto from(Supplier s) {
            return new SupplierDto(s.getId(), s.getName(), s.getBin(), s.getContactPerson(), s.getPhone(),
                    s.getEmail(), s.getAddress(), s.getPaymentTermsDays(), s.getLeadTimeDays(), s.getRating(),
                    s.isActive());
        }
    }

    public record ItemRequest(@NotNull Long productId, @NotNull @DecimalMin("0.001") BigDecimal quantity,
                              @DecimalMin("0") BigDecimal price) {
    }

    public record RequestCreate(@Size(max = 500) String reason, @NotEmpty List<@Valid ItemRequest> items) {
    }

    public record AutoRequestCreate(@NotNull Long productId, @NotNull @DecimalMin("0.001") BigDecimal quantity,
                                    @Size(max = 500) String reason) {
    }

    public record DecisionRequest(boolean approved, @Size(max = 300) String comment) {
    }

    public record CreatePoFromRequest(@NotNull Long supplierId, Long warehouseId, LocalDate expectedDate,
                                      @Size(max = 500) String comment) {
    }

    public record PoCreate(@NotNull Long supplierId, Long warehouseId, LocalDate expectedDate,
                           @Size(max = 500) String comment, @NotEmpty List<@Valid ItemRequest> items) {
    }

    public record ReceiveRequest(@NotEmpty List<@Valid ReceiveLine> lines) {
        public record ReceiveLine(@NotNull Long itemId, @NotNull @DecimalMin("0.001") BigDecimal quantity) {
        }
    }

    public record RequestItemDto(Long id, Long productId, String sku, String name, String unit, BigDecimal quantity,
                                 BigDecimal estimatedPrice) {
    }

    public record RequestDto(Long id, String number, PurchaseRequest.Status status, PurchaseRequest.Source source,
                             String reason, String createdBy, Instant createdAt, String decidedBy, Instant decidedAt,
                             String decisionComment, BigDecimal estimatedTotal, List<RequestItemDto> items) {
        public static RequestDto from(PurchaseRequest r) {
            return new RequestDto(r.getId(), r.getNumber(), r.getStatus(), r.getSource(), r.getReason(),
                    r.getCreatedBy(), r.getCreatedAt(), r.getDecidedBy(), r.getDecidedAt(), r.getDecisionComment(),
                    r.estimatedTotal(), r.getItems().stream().map(i -> new RequestItemDto(i.getId(), i.getProductId(),
                    i.getSku(), i.getName(), i.getUnit(), i.getQuantity(), i.getEstimatedPrice())).toList());
        }
    }

    public record PoItemDto(Long id, Long productId, String sku, String name, String unit, BigDecimal quantity,
                            BigDecimal receivedQuantity, BigDecimal price) {
        static PoItemDto from(PurchaseItem.OrderItem i) {
            return new PoItemDto(i.getId(), i.getProductId(), i.getSku(), i.getName(), i.getUnit(), i.getQuantity(),
                    i.getReceivedQuantity(), i.getPrice());
        }
    }

    public record PoDto(Long id, String number, Long supplierId, String supplierName, Long requestId,
                        Long warehouseId, PurchaseOrder.Status status, LocalDate expectedDate, BigDecimal total,
                        String comment, Instant createdAt, String createdBy, Instant receivedAt,
                        List<PoItemDto> items) {
        public static PoDto from(PurchaseOrder o) {
            return new PoDto(o.getId(), o.getNumber(), o.getSupplierId(), o.getSupplierName(), o.getRequestId(),
                    o.getWarehouseId(), o.getStatus(), o.getExpectedDate(), o.getTotal(), o.getComment(),
                    o.getCreatedAt(), o.getCreatedBy(), o.getReceivedAt(),
                    o.getItems().stream().map(PoItemDto::from).toList());
        }
    }
}
