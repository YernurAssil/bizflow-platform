package kz.bizflow.crm.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.service.ClientService;
import kz.bizflow.crm.web.CrmDtos.ClientBrief;
import kz.bizflow.crm.web.CrmDtos.ClientDto;
import kz.bizflow.crm.web.CrmDtos.ClientRequest;
import kz.bizflow.crm.web.CrmDtos.InteractionDto;
import kz.bizflow.crm.web.CrmDtos.InteractionRequest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
@Tag(name = "CRM: клиенты")
public class ClientController {

    private final ClientService service;

    public ClientController(ClientService service) {
        this.service = service;
    }

    @Operation(summary = "Поиск клиентов с фильтрами и пагинацией")
    @GetMapping("/api/clients")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public PageResponse<ClientDto> list(@RequestParam(required = false) String q,
                                        @RequestParam(required = false) Client.Segment segment,
                                        @RequestParam(required = false) Client.Status status,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size,
                                        @RequestParam(defaultValue = "createdAt,desc") String sort) {
        String[] parts = sort.split(",");
        Sort s = Sort.by(parts.length > 1 && "asc".equalsIgnoreCase(parts[1]) ? Sort.Direction.ASC : Sort.Direction.DESC,
                switch (parts[0]) {
                    case "name", "segment", "createdAt" -> parts[0];
                    default -> "createdAt";
                });
        return service.search(q, segment, status, PageRequest.of(page, Math.min(size, 100), s));
    }

    @GetMapping("/api/clients/{id}")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public ClientDto get(@PathVariable Long id) {
        return ClientDto.from(service.get(id));
    }

    @Operation(summary = "Поиск клиента по ИИН/БИН (через слепой индекс)")
    @GetMapping("/api/clients/by-iin/{iinBin}")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public ClientDto byIin(@PathVariable String iinBin) {
        return service.findByIinBin(iinBin);
    }

    @PostMapping("/api/clients")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public ClientDto create(@Valid @RequestBody ClientRequest req) {
        return service.create(req);
    }

    @PutMapping("/api/clients/{id}")
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public ClientDto update(@PathVariable Long id, @Valid @RequestBody ClientRequest req) {
        return service.update(id, req);
    }

    @GetMapping("/api/clients/{id}/interactions")
    @PreAuthorize("hasAuthority('CLIENT_READ')")
    public List<InteractionDto> interactions(@PathVariable Long id) {
        return service.interactions(id);
    }

    @PostMapping("/api/clients/{id}/interactions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLIENT_WRITE')")
    public InteractionDto addInteraction(@PathVariable Long id, @Valid @RequestBody InteractionRequest req) {
        return service.addInteraction(id, req);
    }

    /** Внутренний API для order-service: краткие данные клиента. */
    @GetMapping("/internal/clients/{id}")
    @PreAuthorize("hasRole('SYSTEM') or hasAuthority('CLIENT_READ')")
    public ClientBrief brief(@PathVariable Long id) {
        return ClientBrief.from(service.get(id));
    }
}
