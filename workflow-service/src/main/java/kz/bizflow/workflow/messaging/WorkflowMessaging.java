package kz.bizflow.workflow.messaging;

import kz.bizflow.common.events.DomainEvent;
import kz.bizflow.common.events.EventTypes;
import kz.bizflow.workflow.engine.WorkflowEngine;
import kz.bizflow.workflow.repository.ProcessInstanceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Подписка движка процессов на все доменные события шины.
 * Сообщения, которые не удалось обработать после повторных попыток, попадают в очередь недоставленных (DLQ).
 */
public final class WorkflowMessaging {

    public static final String QUEUE = "workflow.events";
    public static final String DLQ = "workflow.events.dlq";

    private WorkflowMessaging() {
    }

    @Configuration
    public static class Topology {

        @Bean
        public Queue workflowQueue() {
            return QueueBuilder.durable(QUEUE)
                    .withArgument("x-dead-letter-exchange", EventTypes.DLX)
                    .withArgument("x-dead-letter-routing-key", DLQ)
                    .build();
        }

        @Bean
        public Queue workflowDlq() {
            return QueueBuilder.durable(DLQ).build();
        }

        @Bean
        public Binding workflowBinding(Queue workflowQueue, TopicExchange eventsExchange) {
            // «#» — все события: набор триггеров определяется активными процессами в БД
            return BindingBuilder.bind(workflowQueue).to(eventsExchange).with("#");
        }

        @Bean
        public Binding workflowDlqBinding(Queue workflowDlq, DirectExchange deadLetterExchange) {
            return BindingBuilder.bind(workflowDlq).to(deadLetterExchange).with(DLQ);
        }
    }

    @Component
    public static class Listener {

        private static final Logger log = LoggerFactory.getLogger(Listener.class);
        private final WorkflowEngine engine;
        private final ProcessInstanceRepository instances;

        public Listener(WorkflowEngine engine, ProcessInstanceRepository instances) {
            this.engine = engine;
            this.instances = instances;
        }

        @RabbitListener(queues = QUEUE)
        public void onEvent(DomainEvent event) {
            List<Long> started = engine.onEvent(event);
            if (!started.isEmpty()) {
                log.info("Событие {} ({}) запустило процессы: {}", event.type(), event.id(), started);
            }
        }

        /** Таймер узлов «Задержка». */
        @Scheduled(fixedDelayString = "${bizflow.workflow.delay-poll-ms:30000}")
        public void wakeUpDelayed() {
            for (Long id : instances.findDueForWakeUp(Instant.now())) {
                try {
                    engine.wakeUp(id);
                } catch (Exception e) {
                    log.error("Не удалось продолжить процесс #{}: {}", id, e.getMessage());
                }
            }
        }
    }
}
