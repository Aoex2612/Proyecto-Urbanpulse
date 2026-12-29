package org.bulbaseros.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias de la topología RabbitMQ declarada por el Core.
 */
class RabbitConfigTest {

    @Test
    void topologia_coincideConColaBindingDlxYDlqDeAuditoria() {
        RabbitConfig config = new RabbitConfig();

        TopicExchange exchange = config.auditExchange();
        DirectExchange dlx = config.auditDeadLetterExchange();
        Queue queue = config.auditQueue();
        Queue dlq = config.auditDeadLetterQueue();
        Binding binding = config.auditBinding(queue, exchange);
        Binding dlqBinding = config.auditDlqBinding(dlq, dlx);

        assertEquals("urbanpulse.audit.exchange", exchange.getName());
        assertTrue(exchange.isDurable());
        assertEquals("urbanpulse.audit.queue", queue.getName());
        assertTrue(queue.isDurable());
        assertEquals("urbanpulse.audit.dlx", queue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("audit.incident.dlq", queue.getArguments().get("x-dead-letter-routing-key"));
        assertEquals("urbanpulse.audit.dlq", dlq.getName());
        assertTrue(dlq.isDurable());
        assertEquals("urbanpulse.audit.queue", binding.getDestination());
        assertEquals("urbanpulse.audit.exchange", binding.getExchange());
        assertEquals("audit.incident.#", binding.getRoutingKey());
        assertEquals("urbanpulse.audit.dlq", dlqBinding.getDestination());
        assertEquals("urbanpulse.audit.dlx", dlqBinding.getExchange());
        assertEquals("audit.incident.dlq", dlqBinding.getRoutingKey());
    }
}
