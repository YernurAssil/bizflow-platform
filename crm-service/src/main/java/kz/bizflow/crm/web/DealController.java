package kz.bizflow.crm.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.crm.service.DealService;
import kz.bizflow.crm.web.CrmDtos.DealDto;
import kz.bizflow.crm.web.CrmDtos.DealRequest;
import kz.bizflow.crm.web.CrmDtos.FunnelStageDto;
import kz.bizflow.crm.web.CrmDtos.StageChangeRequest;
import kz.bizflow.crm.web.CrmDtos.StageHistoryDto;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/deals")
@Tag(name = "CRM: воронка продаж")
public class DealController {

    private final DealService service;

    public DealController(DealService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public List<DealDto> list(@RequestParam(required = false) Long clientId) {
        return service.list(clientId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public DealDto create(@Valid @RequestBody DealRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public DealDto update(@PathVariable Long id, @Valid @RequestBody DealRequest req) {
        return service.update(id, req);
    }

    @Operation(summary = "Перевод сделки на другой этап воронки")
    @PatchMapping("/{id}/stage")
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public DealDto changeStage(@PathVariable Long id, @Valid @RequestBody StageChangeRequest req) {
        return service.changeStage(id, req);
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public List<StageHistoryDto> history(@PathVariable Long id) {
        return service.history(id);
    }

    @Operation(summary = "Сводка воронки продаж по этапам")
    @GetMapping("/funnel")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public List<FunnelStageDto> funnel() {
        return service.funnel();
    }
}
