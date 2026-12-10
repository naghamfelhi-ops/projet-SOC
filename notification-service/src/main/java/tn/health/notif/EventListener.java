package tn.health.notif;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.util.Map;

import static tn.health.notif.NotificationService.EMAIL;
import static tn.health.notif.NotificationService.SMS;

/**
 * Abonné au broker : transforme chaque événement métier en SMS et / ou e-mail.
 * Architecture pilotée par les événements : le producteur ne sait pas qui l'écoute.
 * Les mêmes règles servent pour les événements reçus en secours par HTTP (broker arrêté).
 */
@Component
public class EventListener {
    private final NotificationService notif;
    private final ObjectMapper json = new ObjectMapper();

    public EventListener(NotificationService notif) { this.notif = notif; }

    @RabbitListener(queues = "notification.queue")
    @SuppressWarnings("unchecked")
    public void recevoir(String corps, @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String cle) {
        try {
            traiter(cle, json.readValue(corps, Map.class));
        } catch (Exception ex) {
            System.out.println("Événement ignoré (" + cle + ") : " + ex.getMessage());
        }
    }

    /** Règles de notification par type d'événement. */
    public void traiter(String cle, Map<String, Object> e) {
        String pid = s(e.get("patientId"));
        String nom = notif.nomPatient(pid);
        switch (cle) {
            case "alert.critical" -> {
                notif.notifier(cle, SMS, pid, "Alerte critique",
                        nom + " : " + lib(e.get("type")) + " (" + s(e.get("valeur")) + "). L'équipe médicale est prévenue, une ambulance va être dépêchée.");
                notif.notifier(cle, EMAIL, pid, "Alerte critique - " + nom,
                        "Le capteur connecté de " + nom + " (" + pid + ") a détecté : " + lib(e.get("type")) + " (" + s(e.get("valeur"))
                                + "). Le workflow d'urgence (CNAM, ambulance, fiche médecin) est lancé automatiquement.");
            }
            case "alert.warning" -> {
                notif.notifier(cle, SMS, pid, "Tendance anormale",
                        nom + " : évolution inhabituelle détectée (" + s(e.get("valeur")) + "). Restez au repos et surveillez vos symptômes.");
                notif.notifier(cle, EMAIL, pid, "Avertissement précoce - " + nom,
                        "Détection précoce avant le seuil critique pour " + nom + " : " + s(e.get("valeur")) + ".");
            }
            case "intervention.created" -> {
                notif.notifier(cle, SMS, pid, "Ambulance en route",
                        "L'ambulance " + s(e.get("ambulance")) + " est en route vers " + nom + ", arrivée estimée dans " + s(e.get("etaMinutes")) + " min.");
                notif.notifier(cle, EMAIL, pid, "Intervention d'urgence - " + nom,
                        "Une intervention a été ouverte pour " + nom + " (" + lib(e.get("type")) + "). Ambulance : " + s(e.get("ambulance"))
                                + ", arrivée estimée dans " + s(e.get("etaMinutes")) + " min.");
            }
            case "intervention.updated" -> notif.notifier(cle, SMS, pid, "Suivi de l'intervention",
                    nom + " : " + s(e.get("etape")));
            case "document.sent" -> {
                notif.notifier(cle, EMAIL, pid, "Nouveau document : " + s(e.get("titre")),
                        s(e.get("medecin")) + " a envoyé un document (" + s(e.get("titre")) + ", réf. " + s(e.get("code"))
                                + ") à " + nom + ". Il est disponible en PDF dans la rubrique Mes documents.");
                notif.notifier(cle, SMS, pid, "Nouveau document", s(e.get("titre")) + " de " + s(e.get("medecin")) + " disponible dans votre espace.");
            }
            case "rdv.booked" -> {
                notif.notifier(cle, SMS, pid, "Rendez-vous confirmé",
                        nom + ", votre rendez-vous avec " + s(e.get("medecin")) + " est confirmé le " + s(e.get("date")) + ".");
                notif.notifier(cle, EMAIL, pid, "Confirmation de rendez-vous",
                        "Rendez-vous confirmé pour " + nom + " avec " + s(e.get("medecin")) + " (" + s(e.get("specialite")) + ") le " + s(e.get("date")) + ".");
            }
            case "rdv.moved" -> notif.notifier(cle, SMS, pid, "Rendez-vous déplacé",
                    nom + ", votre rendez-vous avec " + s(e.get("medecin")) + " est déplacé au " + s(e.get("date")) + ".");
            case "rdv.cancelled" -> notif.notifier(cle, SMS, pid, "Rendez-vous annulé",
                    nom + ", votre rendez-vous avec " + s(e.get("medecin")) + " du " + s(e.get("date")) + " est annulé.");
            case "chirurgie.scheduled" -> {
                notif.notifier(cle, SMS, pid, "Chirurgie programmée",
                        s(e.get("intitule")) + " le " + s(e.get("date")) + " avec " + s(e.get("medecin")) + ".");
                notif.notifier(cle, EMAIL, pid, "Chirurgie programmée - consignes",
                        nom + " : " + s(e.get("intitule")) + " le " + s(e.get("date")) + " avec " + s(e.get("medecin"))
                                + ". Consignes : " + s(e.get("consignes")));
            }
            default -> notif.notifier(cle, EMAIL, pid, "Événement " + cle, e.toString());
        }
    }

    private static String s(Object o) { return o == null ? "" : o.toString(); }

    private static String lib(Object type) {
        return switch (s(type)) {
            case "CRISE_CARDIAQUE" -> "crise cardiaque";
            case "DETRESSE_RESPIRATOIRE" -> "détresse respiratoire";
            case "CHUTE" -> "chute détectée";
            case "SOS_PATIENT" -> "appel SOS du patient";
            case "TENDANCE_ANORMALE" -> "tendance anormale";
            default -> s(type);
        };
    }
}
