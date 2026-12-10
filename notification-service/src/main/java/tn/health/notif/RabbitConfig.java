package tn.health.notif;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ : un échange "topic" (health.events) + une file propre à ce service.
 * Les producteurs publient avec une clé de routage (alert.critical, document.sent...).
 * "#" = ce service reçoit TOUS les événements.
 */
@Configuration
public class RabbitConfig {
    @Bean TopicExchange healthEvents() { return new TopicExchange("health.events", true, false); }
    @Bean Queue notificationQueue() { return new Queue("notification.queue", true); }
    @Bean Binding notificationBinding(Queue notificationQueue, TopicExchange healthEvents) {
        return BindingBuilder.bind(notificationQueue).to(healthEvents).with("#");
    }
}
