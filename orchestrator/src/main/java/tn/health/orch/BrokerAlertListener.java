package tn.health.orch;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Abonné RabbitMQ : à chaque alerte critique publiée par le service gRPC,
 * déclenche le workflow d'orchestration (SOAP -> REST -> GraphQL).
 * Le service de notification reçoit le MÊME événement en parallèle : producteur et consommateurs sont découplés.
 */
@Component
@ConditionalOnProperty(name = "alerts.transport", havingValue = "broker", matchIfMissing = true)
public class BrokerAlertListener {
    private final WorkflowService workflow;
    private final ObjectMapper json = new ObjectMapper();

    public BrokerAlertListener(WorkflowService workflow) { this.workflow = workflow; }

    @RabbitListener(queues = "orchestrator.alerts")
    @SuppressWarnings("unchecked")
    public void recevoir(String corps) {
        try {
            Map<String, Object> a = json.readValue(corps, Map.class);
            workflow.traiter(String.valueOf(a.get("patientId")), String.valueOf(a.get("type")), String.valueOf(a.get("valeur")));
        } catch (Exception e) {
            System.out.println("Alerte illisible : " + e.getMessage());
        }
    }
}
