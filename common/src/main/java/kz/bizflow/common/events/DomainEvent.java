package kz.bizflow.common.events;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Доменное событие, публикуемое в шину RabbitMQ (topic exchange {@code bizflow.events}).
 * Ключ маршрутизации = {@link #type()}, например {@code order.created}.
 *
 * @param id         уникальный идентификатор (для идемпотентной обработки)
 * @param type       тип события
 * @param source     сервис-источник
 * @param occurredAt время возникновения
 * @param actor      пользователь, инициировавший событие
 * @param payload    данные события (плоская структура для удобства условий в конструкторе процессов)
 */
public record DomainEvent(String id, String type, String source, Instant occurredAt, String actor,
                          Map<String, Object> payload) {

    public static DomainEvent of(String type, String source, String actor, Map<String, Object> payload) {
        return new DomainEvent(UUID.randomUUID().toString(), type, source, Instant.now(), actor, payload);
    }
}
