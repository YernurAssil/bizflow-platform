package kz.bizflow.common.events;

import kz.bizflow.common.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;

/**
 * Публикация доменных событий. Если вызов происходит внутри транзакции,
 * событие отправляется только ПОСЛЕ успешного коммита — так подписчики
 * никогда не увидят событие об откаченных изменениях.
 */
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final String serviceName;

    public EventPublisher(RabbitTemplate rabbitTemplate, String serviceName) {
        this.rabbitTemplate = rabbitTemplate;
        this.serviceName = serviceName;
    }

    public void publish(String type, Map<String, Object> payload) {
        DomainEvent event = DomainEvent.of(type, serviceName, CurrentUser.username(), payload);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(EventTypes.EXCHANGE, event.type(), event);
                }
            });
        } else {
            send(EventTypes.EXCHANGE, event.type(), event);
        }
    }

    /** Отправка команды (например, notification.send) в обменник команд. */
    public void sendCommand(String routingKey, Object command) {
        send(EventTypes.COMMANDS_EXCHANGE, routingKey, command);
    }

    private void send(String exchange, String routingKey, Object message) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, message);
            log.debug("Опубликовано {} -> {}", routingKey, exchange);
        } catch (AmqpException e) {
            // Брокер недоступен: бизнес-операция уже зафиксирована, событие фиксируем в журнале.
            // Для гарантированной доставки в промышленной эксплуатации рекомендуется паттерн Transactional Outbox.
            log.error("Не удалось опубликовать {}: {}", routingKey, e.getMessage());
        }
    }
}
