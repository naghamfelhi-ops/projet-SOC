package tn.health.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Publie les événements métier dans RabbitMQ (rdv.booked, rdv.moved, rdv.cancelled, document.sent, chirurgie.scheduled).
 * Si le broker est arrêté, l'événement est remis directement au service de notification par HTTP (secours).
 */
@Component
public class Events {
    private final RabbitTemplate rabbit;
    private final ObjectMapper json = new ObjectMapper();
    private final RestClient http = RestClient.create();
    @Value("${notif.url:http://localhost:8085}") private String notifUrl;

    public Events(RabbitTemplate rabbit) { this.rabbit = rabbit; }

    @Bean TopicExchange healthEvents() { return new TopicExchange("health.events", true, false); }

    /** Envoi asynchrone : l'API REST ne dépend jamais du broker. */
    public void publier(String cle, Map<String, Object> donnees) {
        CompletableFuture.runAsync(() -> {
            try {
                rabbit.convertAndSend("health.events", cle, json.writeValueAsString(donnees));
            } catch (Exception e) {
                System.out.println("RabbitMQ indisponible (" + cle + ") -> secours HTTP : " + e.getMessage());
                try {
                    http.post().uri(notifUrl + "/api/notifications/events").contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("cle", cle, "donnees", donnees)).retrieve().toBodilessEntity();
                } catch (Exception e2) {
                    System.out.println("Service de notification injoignable : " + e2.getMessage());
                }
            }
        });
    }
}
