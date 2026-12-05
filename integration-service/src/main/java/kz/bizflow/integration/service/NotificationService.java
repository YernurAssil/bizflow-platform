package kz.bizflow.integration.service;

import kz.bizflow.common.web.ApiException;
import kz.bizflow.integration.adapter.ChannelAdapters.ChannelAdapter;
import kz.bizflow.integration.adapter.ChannelAdapters.Message;
import kz.bizflow.integration.adapter.ChannelAdapters.Result;
import kz.bizflow.integration.domain.Connector;
import kz.bizflow.integration.domain.IntegrationLog;
import kz.bizflow.integration.repository.ConnectorRepository;
import kz.bizflow.integration.repository.IntegrationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Диспетчер исходящих уведомлений: выбирает адаптер по каналу, проверяет, что подключение включено,
 * отправляет сообщение и фиксирует результат в журнале интеграций.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final Map<Connector.Type, ChannelAdapter> adapters = new EnumMap<>(Connector.Type.class);
    private final ConnectorRepository connectors;
    private final IntegrationLogRepository logs;

    public NotificationService(List<ChannelAdapter> adapterList, ConnectorRepository connectors,
                               IntegrationLogRepository logs) {
        adapterList.forEach(a -> adapters.put(a.type(), a));
        this.connectors = connectors;
        this.logs = logs;
    }

    @Transactional
    public IntegrationLog send(String channel, Message message, String reference) {
        Connector.Type type;
        try {
            type = Connector.Type.valueOf(channel.toUpperCase());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ApiException.badRequest("Неизвестный канал: " + channel);
        }
        ChannelAdapter adapter = adapters.get(type);
        if (adapter == null) {
            throw ApiException.badRequest("Канал " + channel + " не поддерживает отправку сообщений");
        }
        Connector connector = connectors.findByType(type)
                .orElseThrow(() -> ApiException.notFound("Подключение", type));
        String request = "to=" + message.to() + "; subject=" + message.subject() + "; text=" + message.text();
        if (!connector.isEnabled()) {
            return logs.save(new IntegrationLog(type.name(), "OUT", "send", IntegrationLog.Status.SKIPPED, reference,
                    request, null, "Подключение отключено", 0L));
        }
        long start = System.nanoTime();
        IntegrationLog entry;
        try {
            Result result = adapter.send(connector, message);
            entry = new IntegrationLog(type.name(), "OUT", "send",
                    result.simulated() ? IntegrationLog.Status.SIMULATED : IntegrationLog.Status.SUCCESS,
                    reference, request, result.response(), null, elapsed(start));
        } catch (Exception e) {
            log.warn("Ошибка отправки через {}: {}", type, e.getMessage());
            entry = new IntegrationLog(type.name(), "OUT", "send", IntegrationLog.Status.FAILED, reference, request,
                    null, e.getMessage(), elapsed(start));
        }
        connector.setLastStatus(entry.getStatus());
        connector.setLastUsedAt(Instant.now());
        return logs.save(entry);
    }

    private static long elapsed(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
