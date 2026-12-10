package tn.health.orch;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Publication des événements de l'orchestrateur (intervention.created, intervention.updated) dans RabbitMQ.
 * Broker arrêté : remise directe au service de notification par HTTP (secours).
 */
@Component
public class EventBus {
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;
    private final RestClient http = RestClient.create();
    @Value("${urls.notifications}") private String notifUrl;

    public EventBus(RabbitTemplate rabbit, ObjectMapper json) {
        this.rabbit = rabbit;
        this.json = json;
    }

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
