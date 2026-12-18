package org.bulbaseros.audit.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declaración de la topología RabbitMQ para el microservicio de auditoría,
 * incluyendo Dead Letter Exchange (DLX) y Dead Letter Queue (DLQ).
 */
@Configuration
public class RabbitTopologyConfig {

    /** Exchange principal de eventos de auditoría. */
    public static final String AUDIT_EXCHANGE = "urbanpulse.audit.exchange";
    /** Cola principal durable consumida por {@code audit-service}. */
    public static final String AUDIT_QUEUE = "urbanpulse.audit.queue";
    /** Patrón de enrutado para todos los eventos de incidencias. */
    public static final String AUDIT_ROUTING_KEY = "audit.incident.#";

    /** Dead Letter Exchange para mensajes rechazados o malformados. */
    public static final String AUDIT_DLX = "urbanpulse.audit.dlx";
    /** Dead Letter Queue durable para inspección de mensajes fallidos. */
    public static final String AUDIT_DLQ = "urbanpulse.audit.dlq";
    /** Routing key hacia la DLQ. */
    public static final String AUDIT_DLQ_ROUTING_KEY = "audit.incident.dlq";

    @Bean
    public TopicExchange auditExchange() {
        return new TopicExchange(AUDIT_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange auditDeadLetterExchange() {
        return new DirectExchange(AUDIT_DLX, true, false);
    }

    @Bean
    public Queue auditQueue() {
        return QueueBuilder.durable(AUDIT_QUEUE)
                .withArgument("x-dead-letter-exchange", AUDIT_DLX)
                .withArgument("x-dead-letter-routing-key", AUDIT_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue auditDeadLetterQueue() {
        return QueueBuilder.durable(AUDIT_DLQ).build();
    }

    @Bean
    public Binding auditBinding(Queue auditQueue, TopicExchange auditExchange) {
        return BindingBuilder.bind(auditQueue).to(auditExchange).with(AUDIT_ROUTING_KEY);
    }

    @Bean
    public Binding auditDlqBinding(Queue auditDeadLetterQueue, DirectExchange auditDeadLetterExchange) {
        return BindingBuilder.bind(auditDeadLetterQueue).to(auditDeadLetterExchange).with(AUDIT_DLQ_ROUTING_KEY);
    }

    @Bean
    public MessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
