package tn.health.notif;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tn.health.notif.NotificationStore.Notification;

import java.util.List;
import java.util.Map;

/**
 * API des notifications (via la Gateway : /api/notifications/...).
 * Un patient ne voit que SES notifications ; médecin / administrateur voient tout (ou filtrent par patientId).
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private static final String ROLE = "X-Role", PID = "X-Patient-Id";

    private final NotificationStore store;
    private final NotificationService service;
    private final EventListener regles;

    public NotificationController(NotificationStore store, NotificationService service, EventListener regles) {
        this.store = store;
        this.service = service;
        this.regles = regles;
    }

    @GetMapping
    public List<Notification> liste(@RequestHeader(value = ROLE, defaultValue = "") String role,
                                    @RequestHeader(value = PID, defaultValue = "") String pid,
                                    @RequestParam(required = false) String patientId,
                                    @RequestParam(defaultValue = "100") int max) {
        return store.recentes(cible(role, pid, patientId), Math.min(Math.max(max, 1), 300));
    }

    @GetMapping("/non-lues")
    public Map<String, Long> nonLues(@RequestHeader(value = ROLE, defaultValue = "") String role,
                                     @RequestHeader(value = PID, defaultValue = "") String pid) {
        return Map.of("count", store.nonLues(cible(role, pid, null)));
    }

    @PutMapping("/{id}/lue")
    public Notification marquerLue(@PathVariable int id, @RequestHeader(value = ROLE, defaultValue = "") String role,
                                   @RequestHeader(value = PID, defaultValue = "") String pid) {
        Notification n = store.parId(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification inconnue"));
        if (role.equals("patient") && !pid.equals(n.getPatientId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Notification d'un autre patient");
        store.marquerLue(n);
        return n;
    }

    @PutMapping("/lues")
    public Map<String, Integer> toutLire(@RequestHeader(value = ROLE, defaultValue = "") String role,
                                         @RequestHeader(value = PID, defaultValue = "") String pid) {
        return Map.of("marquees", store.toutMarquerLu(cible(role, pid, null)));
    }

    /** Administrateur : état des canaux SMS / e-mail. */
    @GetMapping("/config")
    public Map<String, Object> config() { return service.configuration(); }

    /** Administrateur : envoie un SMS et un e-mail de test aux destinataires configurés. */
    @PostMapping("/test")
    public List<Notification> test(@RequestBody(required = false) Map<String, String> body) {
        String texte = body == null ? "" : body.getOrDefault("message", "");
        if (texte.isBlank()) texte = "Ceci est un message de test de la plateforme Smart Healthcare.";
        return List.of(service.notifier("test", NotificationService.SMS, "", "Test SMS", texte),
                service.notifier("test", NotificationService.EMAIL, "", "Test e-mail", texte));
    }

    /**
     * INTERNE (bloqué par la Gateway) : secours HTTP utilisé par les autres services
     * quand le broker RabbitMQ est indisponible. Corps : {"cle": "rdv.booked", "donnees": {...}}.
     */
    @PostMapping("/events")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @SuppressWarnings("unchecked")
    public Map<String, String> evenement(@RequestBody Map<String, Object> body) {
        String cle = String.valueOf(body.get("cle"));
        Object donnees = body.get("donnees");
        regles.traiter(cle, donnees instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of());
        return Map.of("status", "accepted", "cle", cle);
    }

    private static String cible(String role, String pid, String patientId) {
        return role.equals("patient") ? pid : patientId;
    }
}
