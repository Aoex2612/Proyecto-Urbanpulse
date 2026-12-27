package org.bulbaseros.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Configuración de RabbitMQ en el Core para la publicación asíncrona de eventos de auditoría.
 * <p>
 * Declara la topología completa (exchange, cola principal, binding, DLX y DLQ) con los mismos
 * nombres y argumentos que {@code audit-service} para evitar la pérdida de eventos si el
 * microservicio aún no ha arrancado, y configura {@link RabbitTemplate} con mensajes obligatorios
 * ({@code mandatory}) para detectar envíos no enrutables.
 * </p>
 */
@Configuration
@EnableScheduling
public class RabbitConfig {

    /** Nombre del exchange topic durable para eventos de auditoría. */
    public static final String AUDIT_EXCHANGE = "urbanpulse.audit.exchange";

    /** Prefijo de routing key para eventos de auditoría. */
    public static final String AUDIT_ROUTING_KEY_PREFIX = "audit.incident.";

    /** Nombre de la cola durable consumida por {@code audit-service}. */
    public static final String AUDIT_QUEUE = "urbanpulse.audit.queue";

    /** Patrón de enrutado para todos los eventos de incidencias. */
    public static final String AUDIT_ROUTING_KEY = "audit.incident.#";

    /** Nombre del Dead Letter Exchange para mensajes rechazados o malformados. */
    public static final String AUDIT_DLX = "urbanpulse.audit.dlx";

    /** Nombre de la Dead Letter Queue durable para inspección de mensajes fallidos. */
    public static final String AUDIT_DLQ = "urbanpulse.audit.dlq";

    /** Routing key hacia la Dead Letter Queue. */
    public static final String AUDIT_DLQ_ROUTING_KEY = "audit.incident.dlq";

    /**
     * Declara el exchange topic durable de auditoría.
     *
     * @return instancia de {@link TopicExchange}
     */
    @Bean
    public TopicExchange auditExchange() {
        return new TopicExchange(AUDIT_EXCHANGE, true, false);
    }

    /**
     * Declara el Dead Letter Exchange durable de auditoría.
     *
     * @return instancia de {@link DirectExchange}
     */
    @Bean
    public DirectExchange auditDeadLetterExchange() {
        return new DirectExchange(AUDIT_DLX, true, false);
    }

    /**
     * Declara la cola durable de auditoría con su Dead Letter Exchange asociado.
     *
     * @return instancia de {@link Queue}
     */
    @Bean
    public Queue auditQueue() {
        return QueueBuilder.durable(AUDIT_QUEUE)
                .withArgument("x-dead-letter-exchange", AUDIT_DLX)
                .withArgument("x-dead-letter-routing-key", AUDIT_DLQ_ROUTING_KEY)
                .build();
    }

    /**
     * Declara la Dead Letter Queue durable de auditoría.
     *
     * @return instancia de {@link Queue}
     */
    @Bean
    public Queue auditDeadLetterQueue() {
        return QueueBuilder.durable(AUDIT_DLQ).build();
    }

    /**
     * Enlaza la cola principal de auditoría al exchange topic.
     *
     * @param auditQueue cola principal de auditoría
     * @param auditExchange exchange topic de auditoría
     * @return binding entre cola y exchange
     */
    @Bean
    public Binding auditBinding(Queue auditQueue, TopicExchange auditExchange) {
        return BindingBuilder.bind(auditQueue).to(auditExchange).with(AUDIT_ROUTING_KEY);
    }

    /**
     * Enlaza la Dead Letter Queue a su exchange directo.
     *
     * @param auditDeadLetterQueue Dead Letter Queue de auditoría
     * @param auditDeadLetterExchange Dead Letter Exchange de auditoría
     * @return binding entre DLQ y DLX
     */
    @Bean
    public Binding auditDlqBinding(Queue auditDeadLetterQueue, DirectExchange auditDeadLetterExchange) {
        return BindingBuilder.bind(auditDeadLetterQueue).to(auditDeadLetterExchange).with(AUDIT_DLQ_ROUTING_KEY);
    }

    /**
     * Configura el conversor JSON para mensajes AMQP usando Jackson.
     *
     * @return conversor {@link MessageConverter}
     */
    @Bean
    public MessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * Configura {@link RabbitTemplate} con serialización JSON y publicación obligatoria
     * para que los mensajes no enrutables sean devueltos al publicador.
     *
     * @param connectionFactory fábrica de conexiones AMQP
     * @param messageConverter conversor JSON
     * @return instancia configurada de {@link RabbitTemplate}
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        template.setMandatory(true);
        return template;
    }
}
