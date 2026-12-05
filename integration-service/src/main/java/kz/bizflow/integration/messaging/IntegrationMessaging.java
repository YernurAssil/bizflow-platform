package kz.bizflow.integration.messaging;

import kz.bizflow.common.events.DomainEvent;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.integration.adapter.ChannelAdapters.Message;
import kz.bizflow.integration.domain.Connector;
import kz.bizflow.integration.domain.IntegrationLog;
import kz.bizflow.integration.repository.ConnectorRepository;
import kz.bizflow.integration.service.KassaService;
import kz.bizflow.integration.service.NotificationService;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Асинхронный обмен: команды отправки уведомлений (от движка процессов) и доменные события,
 * требующие реакции внешних систем (оплата → онлайн-касса; любые события → исходящий webhook).
 */
public final class IntegrationMessaging {

    public static final String NOTIFY_QUEUE = "integration.notifications";
    public static final String EVENTS_QUEUE = "integration.events";
    public static final String DLQ = "integration.dlq";

    /** Команда, формат которой совпадает с ActionExecutor.NotificationCommand в workflow-service. */
    public record NotificationCommand(String channel, String to, String subject, String message, String source,
                                      Long processInstanceId) {
    }

    private IntegrationMessaging() {
    }

    @Configuration
    public static class Topology {

        @Bean
        public Queue notifyQueue() {
            return QueueBuilder.durable(NOTIFY_QUEUE).withArgument("x-dead-letter-exchange", EventTypes.DLX)
                    .withArgument("x-dead-letter-routing-key", DLQ).build();
        }

        @Bean
        public Queue integrationEventsQueue() {
            return QueueBuilder.durable(EVENTS_QUEUE).withArgument("x-dead-letter-exchange", EventTypes.DLX)
                    .withArgument("x-dead-letter-routing-key", DLQ).build();
        }

        @Bean
        public Queue integrationDlq() {
            return QueueBuilder.durable(DLQ).build();
        }

        @Bean
        public Binding notifyBinding(Queue notifyQueue, TopicExchange commandsExchange) {
            return BindingBuilder.bind(notifyQueue).to(commandsExchange).with(EventTypes.CMD_SEND_NOTIFICATION);
        }

        @Bean
        public Binding eventsBinding(Queue integrationEventsQueue, TopicExchange eventsExchange) {
            return BindingBuilder.bind(integrationEventsQueue).to(eventsExchange).with("#");
        }

        @Bean
        public Binding integrationDlqBinding(Queue integrationDlq, DirectExchange deadLetterExchange) {
            return BindingBuilder.bind(integrationDlq).to(deadLetterExchange).with(DLQ);
        }
    }

    @Component
    public static class Listener {

        private final NotificationService notifications;
        private final KassaService kassa;
        private final ConnectorRepository connectors;

        public Listener(NotificationService notifications, KassaService kassa, ConnectorRepository connectors) {
            this.notifications = notifications;
            this.kassa = kassa;
            this.connectors = connectors;
        }

        @RabbitListener(queues = NOTIFY_QUEUE)
        public void onNotification(NotificationCommand cmd) {
            String ref = cmd.processInstanceId() == null ? cmd.source() : "process#" + cmd.processInstanceId();
            IntegrationLog result = notifications.send(cmd.channel(),
                    new Message(cmd.to(), cmd.subject(), cmd.message(), Map.of()), ref);
            if (IntegrationLog.Status.FAILED.name().equals(result.getStatus())) {
                // исключение инициирует повторную доставку; после исчерпания попыток сообщение уйдёт в DLQ
                throw new IllegalStateException("Не удалось отправить уведомление: " + result.getError());
            }
        }

        @RabbitListener(queues = EVENTS_QUEUE)
        public void onEvent(DomainEvent event) {
            if (EventTypes.PAYMENT_RECEIVED.equals(event.type())) {
                kassa.onPayment(event);
            }
            connectors.findByType(Connector.Type.WEBHOOK)
                    .filter(Connector::isEnabled)
                    .filter(c -> c.getSettings().get("events") instanceof List<?> list && list.contains(event.type()))
                    .ifPresent(c -> notifications.send("WEBHOOK", new Message(null, event.type(),
                            "Событие " + event.type(), Map.of("event", event)), event.id()));
        }
    }
}
