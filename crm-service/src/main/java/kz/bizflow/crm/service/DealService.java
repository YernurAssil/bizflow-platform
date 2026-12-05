package kz.bizflow.crm.service;

import kz.bizflow.common.events.EventPublisher;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.common.security.CurrentUser;
import kz.bizflow.common.web.ApiException;
import kz.bizflow.crm.domain.Client;
import kz.bizflow.crm.domain.Deal;
import kz.bizflow.crm.domain.DealStageHistory;
import kz.bizflow.crm.repository.ClientRepository;
import kz.bizflow.crm.repository.DealRepository;
import kz.bizflow.crm.repository.DealStageHistoryRepository;
import kz.bizflow.crm.web.CrmDtos.DealDto;
import kz.bizflow.crm.web.CrmDtos.DealRequest;
import kz.bizflow.crm.web.CrmDtos.FunnelStageDto;
import kz.bizflow.crm.web.CrmDtos.StageChangeRequest;
import kz.bizflow.crm.web.CrmDtos.StageHistoryDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Воронка продаж: сделки, переходы между этапами, сводная аналитика. */
@Service
public class DealService {

    private final DealRepository deals;
    private final DealStageHistoryRepository history;
    private final ClientRepository clients;
    private final EventPublisher events;

    public DealService(DealRepository deals, DealStageHistoryRepository history, ClientRepository clients,
                       EventPublisher events) {
        this.deals = deals;
        this.history = history;
        this.clients = clients;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<DealDto> list(Long clientId) {
        List<Deal> list = clientId != null ? deals.findByClientIdOrderByCreatedAtDesc(clientId)
                : deals.findAllByOrderByUpdatedAtDesc();
        Map<Long, String> names = clients.findAllById(list.stream().map(Deal::getClientId).distinct().toList())
                .stream().collect(Collectors.toMap(Client::getId, Client::getName));
        return list.stream().map(d -> DealDto.from(d, names.get(d.getClientId()))).toList();
    }

    @Transactional
    public DealDto create(DealRequest req) {
        Client client = clients.findById(req.clientId())
                .orElseThrow(() -> ApiException.notFound("Клиент", req.clientId()));
        Deal d = new Deal();
        d.setClientId(client.getId());
        d.setTitle(req.title());
        d.setAmount(req.amount());
        d.setExpectedCloseDate(req.expectedCloseDate());
        d.setOwnerUsername(req.ownerUsername() != null ? req.ownerUsername() : CurrentUser.username());
        Deal saved = deals.save(d);
        history.save(new DealStageHistory(saved.getId(), null, Deal.Stage.NEW, CurrentUser.username()));
        return DealDto.from(saved, client.getName());
    }

    @Transactional
    public DealDto update(Long id, DealRequest req) {
        Deal d = get(id);
        d.setTitle(req.title());
        d.setAmount(req.amount());
        d.setExpectedCloseDate(req.expectedCloseDate());
        if (req.ownerUsername() != null) {
            d.setOwnerUsername(req.ownerUsername());
        }
        return DealDto.from(d, clientName(d.getClientId()));
    }

    /**
     * Перевод сделки на другой этап воронки. Закрытая сделка (WON/LOST) может быть только переоткрыта
     * на этап NEGOTIATION; для LOST обязательна причина проигрыша.
     */
    @Transactional
    public DealDto changeStage(Long id, StageChangeRequest req) {
        Deal d = get(id);
        Deal.Stage from = d.getStage();
        Deal.Stage to = req.stage();
        if (from == to) {
            return DealDto.from(d, clientName(d.getClientId()));
        }
        if (from.isClosed() && to != Deal.Stage.NEGOTIATION) {
            throw ApiException.business("DEAL_CLOSED", "Закрытую сделку можно вернуть только на этап «Переговоры»");
        }
        if (to == Deal.Stage.LOST && (req.lostReason() == null || req.lostReason().isBlank())) {
            throw ApiException.business("LOST_REASON_REQUIRED", "Укажите причину проигрыша сделки");
        }
        d.setStage(to);
        d.setProbability(req.probability() != null && !to.isClosed() ? req.probability() : to.defaultProbability());
        d.setLostReason(to == Deal.Stage.LOST ? req.lostReason() : null);
        d.setClosedAt(to.isClosed() ? Instant.now() : null);
        history.save(new DealStageHistory(d.getId(), from, to, CurrentUser.username()));

        Map<String, Object> payload = new HashMap<>();
        payload.put("dealId", d.getId());
        payload.put("title", d.getTitle());
        payload.put("clientId", d.getClientId());
        payload.put("clientName", clientName(d.getClientId()));
        payload.put("amount", d.getAmount());
        payload.put("fromStage", from.name());
        payload.put("toStage", to.name());
        payload.put("owner", d.getOwnerUsername());
        events.publish(EventTypes.DEAL_STAGE_CHANGED, payload);
        return DealDto.from(d, clientName(d.getClientId()));
    }

    @Transactional(readOnly = true)
    public List<StageHistoryDto> history(Long dealId) {
        return history.findByDealIdOrderByChangedAtAsc(dealId).stream().map(StageHistoryDto::from).toList();
    }

    /** Сводка по воронке: количество, сумма и взвешенная по вероятности сумма для каждого этапа. */
    @Transactional(readOnly = true)
    public List<FunnelStageDto> funnel() {
        Map<Deal.Stage, Object[]> byStage = new EnumMap<>(Deal.Stage.class);
        for (Object[] row : deals.funnelSummary()) {
            byStage.put((Deal.Stage) row[0], row);
        }
        Map<Deal.Stage, BigDecimal> weighted = deals.findAll().stream().collect(Collectors.groupingBy(Deal::getStage,
                () -> new EnumMap<>(Deal.Stage.class),
                Collectors.reducing(BigDecimal.ZERO,
                        d -> d.getAmount().multiply(BigDecimal.valueOf(d.getProbability()))
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP),
                        BigDecimal::add)));
        List<FunnelStageDto> result = new ArrayList<>();
        for (Deal.Stage s : Deal.Stage.values()) {
            Object[] row = byStage.get(s);
            long count = row == null ? 0 : ((Number) row[1]).longValue();
            BigDecimal amount = row == null ? BigDecimal.ZERO : new BigDecimal(row[2].toString());
            result.add(new FunnelStageDto(s, count, amount, weighted.getOrDefault(s, BigDecimal.ZERO)));
        }
        return result;
    }

    private Deal get(Long id) {
        return deals.findById(id).orElseThrow(() -> ApiException.notFound("Сделка", id));
    }

    private String clientName(Long clientId) {
        return clients.findById(clientId).map(Client::getName).orElse("—");
    }
}
