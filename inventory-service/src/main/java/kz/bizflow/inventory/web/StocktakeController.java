package kz.bizflow.inventory.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.inventory.service.StocktakeService;
import kz.bizflow.inventory.web.InventoryDtos.StocktakeCountRequest;
import kz.bizflow.inventory.web.InventoryDtos.StocktakeCreateRequest;
import kz.bizflow.inventory.web.InventoryDtos.StocktakeDto;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/stocktakes")
@Tag(name = "Склад: инвентаризация")
public class StocktakeController {

    private final StocktakeService service;

    public StocktakeController(StocktakeService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public List<StocktakeDto> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_READ')")
    public StocktakeDto get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public StocktakeDto create(@Valid @RequestBody StocktakeCreateRequest req) {
        return service.create(req.warehouseId(), req.comment());
    }

    @PutMapping("/{id}/count")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public StocktakeDto count(@PathVariable Long id, @Valid @RequestBody StocktakeCountRequest req) {
        return service.count(id, req);
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public StocktakeDto complete(@PathVariable Long id) {
        return service.complete(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('INVENTORY_WRITE')")
    public StocktakeDto cancel(@PathVariable Long id) {
        return service.cancel(id);
    }
}
