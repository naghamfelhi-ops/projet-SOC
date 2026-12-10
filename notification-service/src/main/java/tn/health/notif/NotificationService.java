package tn.health.notif;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tn.health.notif.NotificationStore.Notification;
import tn.health.notif.NotificationStore.Statut;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cœur du service : chaque notification est
 *  1. enregistrée dans la boîte de réception (visible immédiatement dans le tableau de bord du patient) ;
 *  2. envoyée RÉELLEMENT en arrière-plan par SMS et / ou e-mail si le canal est configuré, sinon marquée SIMULE.
 * L'envoi ne bloque jamais la consommation des événements RabbitMQ.
 */
@Service
public class NotificationService {
    public static final String SMS = "SMS", EMAIL = "E-MAIL";

    private final NotificationStore store;
    private final SmsSender sms;
    private final EmailSender email;
    private final ExecutorService envois = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "envoi-notifications");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, Long> derniersEnvois = new ConcurrentHashMap<>();
    private final Map<String, String> noms = new ConcurrentHashMap<>();
    private final RestClient rest;
    @Value("${notif.anti-spam-seconds}") private long antiSpam;

    public NotificationService(NotificationStore store, SmsSender sms, EmailSender email, @Value("${notif.rest-url}") String restUrl) {
        this.store = store;
        this.sms = sms;
        this.email = email;
        this.rest = RestClient.create(restUrl);
    }

    /** Crée la notification et lance son envoi réel. */
    public Notification notifier(String evenement, String canal, String patientId, String sujet, String message) {
        String dest = canal.equals(SMS) ? sms.destinataire() : email.destinataire();
        Notification n = store.ajouter(evenement, canal, dest, patientId, sujet, message);
        boolean configure = canal.equals(SMS) ? sms.configure() : email.configure();
        if (!configure) {
            n.resultat(Statut.SIMULE, "Canal non configuré : message conservé dans le tableau de bord");
            journal(n);
            return n;
        }
        String cle = canal + "|" + evenement + "|" + patientId;
        long maintenant = System.currentTimeMillis();
        Long dernier = derniersEnvois.get(cle);
        if (!evenement.equals("test") && dernier != null && maintenant - dernier < antiSpam * 1000) {
            n.resultat(Statut.SIMULE, "Anti-spam : même alerte déjà envoyée il y a moins de " + antiSpam + " s");
            journal(n);
            return n;
        }
        derniersEnvois.put(cle, maintenant);
        envois.submit(() -> envoyer(n));
        return n;
    }

    private void envoyer(Notification n) {
        try {
            if (n.getCanal().equals(SMS)) {
                String id = sms.envoyer(n.getSujet() + " : " + n.getMessage());
                n.resultat(Statut.ENVOYE, "SMS envoyé via " + sms.fournisseur() + " (id " + id + ")");
            } else {
                email.envoyer(n.getSujet(), n.getMessage());
                n.resultat(Statut.ENVOYE, "E-mail envoyé par SMTP");
            }
        } catch (Exception e) {
            n.resultat(Statut.ECHEC, e.getClass().getSimpleName() + " : " + e.getMessage());
        }
        journal(n);
    }

    /** Nom du patient (lu une fois dans le service REST, puis gardé en cache). */
    @SuppressWarnings("unchecked")
    public String nomPatient(String patientId) {
        if (patientId == null || patientId.isBlank()) return "";
        String connu = noms.get(patientId);
        if (connu != null) return connu;
        try {
            Map<String, Object> p = rest.get().uri("/api/patients/{id}", patientId).retrieve().body(Map.class);
            if (p != null && p.get("nom") != null) {
                noms.put(patientId, p.get("nom").toString());
                return p.get("nom").toString();
            }
        } catch (Exception e) {
            // REST indisponible : on affiche l'identifiant, sans le mettre en cache
        }
        return patientId;
    }

    /** État des canaux (page Services de l'administrateur). */
    public Map<String, Object> configuration() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sms", Map.of("actif", sms.configure(), "fournisseur", sms.fournisseur(), "destinataire", sms.destinataire()));
        m.put("email", Map.of("actif", email.configure(), "fournisseur", "SMTP", "destinataire", email.destinataire()));
        m.put("antiSpamSecondes", antiSpam);
        return m;
    }

    private static void journal(Notification n) {
        System.out.println("[" + n.getCanal() + " " + n.getStatut() + "] " + n.getDestinataire() + " : " + n.getSujet()
                + (n.getDetail().isBlank() ? "" : " (" + n.getDetail() + ")"));
    }
}
