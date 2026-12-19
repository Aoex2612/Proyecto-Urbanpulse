package org.bulbaseros.config;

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
 */
@Configuration
@EnableScheduling
public class RabbitConfig {

    /** Nombre del exchange topic durable para eventos de auditoría. */
    public static final String AUDIT_EXCHANGE = "urbanpulse.audit.exchange";

    /** Prefijo de routing key para eventos de auditoría. */
    public static final String AUDIT_ROUTING_KEY_PREFIX = "audit.incident.";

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
     * Configura el conversor JSON para mensajes AMQP usando Jackson.
     *
     * @return conversor {@link MessageConverter}
     */
    @Bean
    public MessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * Configura {@link RabbitTemplate} con serialización JSON.
     *
     * @param connectionFactory fábrica de conexiones AMQP
     * @param messageConverter conversor JSON
     * @return instancia configurada de {@link RabbitTemplate}
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        return template;
    }
}
