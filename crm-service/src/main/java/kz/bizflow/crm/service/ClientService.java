package kz.bizflow.crm.service;

import kz.bizflow.common.crypto.AesGcmEncryptor;
import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.common.web.PageResponse;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.domain.Interaction;
import kz.bizflow.crm.repository.ClientRepository;
import kz.bizflow.crm.repository.InteractionRepository;
import kz.bizflow.crm.web.CrmDtos.ClientDto;
import kz.bizflow.crm.web.CrmDtos.ClientRequest;
import kz.bizflow.crm.web.CrmDtos.InteractionDto;
import kz.bizflow.crm.web.CrmDtos.InteractionRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ClientService {

    private final ClientRepository clients;
    private final InteractionRepository interactions;
    private final AesGcmEncryptor encryptor;
    private final EventPublisher events;

    public ClientService(ClientRepository clients, InteractionRepository interactions, AesGcmEncryptor encryptor,
                         EventPublisher events) {
        this.clients = clients;
        this.interactions = interactions;
        this.encryptor = encryptor;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<ClientDto> search(String q, Client.Segment segment, Client.Status status, Pageable pageable) {
        return PageResponse.of(clients.findAll(ClientRepository.filter(q, segment, status), pageable), ClientDto::from);
    }

    @Transactional(readOnly = true)
    public Client get(Long id) {
        return clients.findById(id).orElseThrow(() -> ApiException.notFound("Клиент", id));
    }

    /** Поиск по ИИН/БИН через слепой индекс (значение в БД зашифровано). */
    @Transactional(readOnly = true)
    public ClientDto findByIinBin(String iinBin) {
        return clients.findByIinBinHash(encryptor.blindIndex(iinBin)).map(ClientDto::from)
                .orElseThrow(() -> ApiException.notFound("Клиент с ИИН/БИН", "***"));
    }

    @Transactional
    public ClientDto create(ClientRequest req) {
        Client c = new Client();
        apply(c, req);
        if (c.getManagerUsername() == null) {
            c.setManagerUsername(CurrentUser.username());
        }
        Client saved = clients.save(c);
        Map<String, Object> payload = new HashMap<>();
        payload.put("clientId", saved.getId());
        payload.put("clientName", saved.getName());
        payload.put("segment", saved.getSegment().name());
        payload.put("source", saved.getSource().name());
        payload.put("email", saved.getEmail());
        payload.put("manager", saved.getManagerUsername());
        events.publish(EventTypes.CLIENT_CREATED, payload);
        return ClientDto.from(saved);
    }

    @Transactional
    public ClientDto update(Long id, ClientRequest req) {
        Client c = get(id);
        apply(c, req);
        return ClientDto.from(c);
    }

    private void apply(Client c, ClientRequest req) {
        String iin = blankToNull(req.iinBin());
        String hash = encryptor.blindIndex(iin);
        if (hash != null && (c.getId() == null ? clients.findByIinBinHash(hash).isPresent()
                : clients.existsByIinBinHashAndIdNot(hash, c.getId()))) {
            throw ApiException.conflict("DUPLICATE_IIN_BIN", "Клиент с таким ИИН/БИН уже существует");
        }
        c.setType(req.type());
        c.setName(req.name().trim());
        c.setIinBin(iin);
        c.setIinBinHash(hash);
        c.setPhone(blankToNull(req.phone()));
        c.setEmail(blankToNull(req.email()));
        c.setAddress(blankToNull(req.address()));
        if (req.segment() != null) {
            c.setSegment(req.segment());
        }
        if (req.source() != null) {
            c.setSource(req.source());
        }
        if (req.status() != null) {
            c.setStatus(req.status());
        }
        if (req.managerUsername() != null) {
            c.setManagerUsername(blankToNull(req.managerUsername()));
        }
        c.setNotes(blankToNull(req.notes()));
    }

    @Transactional(readOnly = true)
    public List<InteractionDto> interactions(Long clientId) {
        get(clientId);
        return interactions.findByClientIdOrderByOccurredAtDesc(clientId).stream().map(InteractionDto::from).toList();
    }

    @Transactional
    public InteractionDto addInteraction(Long clientId, InteractionRequest req) {
        get(clientId);
        Interaction i = new Interaction();
        i.setClientId(clientId);
        i.setType(req.type());
        i.setSubject(req.subject());
        i.setContent(req.content());
        i.setOccurredAt(req.occurredAt() != null ? req.occurredAt() : Instant.now());
        return InteractionDto.from(interactions.save(i));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
