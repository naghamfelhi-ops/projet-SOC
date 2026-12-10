package tn.health.orch;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** L'orchestrateur a SA file, liée à l'échange health.events pour les seules alertes critiques. */
@Configuration
public class RabbitConfig {
    @Bean TopicExchange healthEvents() { return new TopicExchange("health.events", true, false); }
    @Bean Queue orchestratorAlerts() { return new Queue("orchestrator.alerts", true); }
    @Bean Binding alertsBinding(Queue orchestratorAlerts, TopicExchange healthEvents) {
        return BindingBuilder.bind(orchestratorAlerts).to(healthEvents).with("alert.critical");
    }
}
