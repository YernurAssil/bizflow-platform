package kz.bizflow.order.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.order.service.OrderService;
import kz.bizflow.order.web.OrderDtos.OrderDto;
import kz.bizflow.order.web.OrderDtos.OrderRequest;
import kz.bizflow.order.web.OrderDtos.StatusRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Внутренний API для workflow-service (действия процессов) и integration-service (импорт с маркетплейса). */
@RestController
@RequestMapping("/internal/orders")
@PreAuthorize("hasRole('SYSTEM')")
@Tag(name = "Внутренний API заказов")
public class InternalOrderController {

    private final OrderService orders;

    public InternalOrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/{id}")
    public OrderDto get(@PathVariable Long id) {
        return orders.get(id);
    }

    @Operation(summary = "Смена статуса заказа действием бизнес-процесса")
    @PostMapping("/{id}/status")
    public OrderDto status(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        return orders.changeStatus(id, req.status(), req.comment());
    }

    @Operation(summary = "Создание заказа из внешнего канала (маркетплейс)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto create(@Valid @RequestBody OrderRequest req) {
        return orders.create(req);
    }
}
