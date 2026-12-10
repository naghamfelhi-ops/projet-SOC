package tn.health.notif;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Canal SMS : deux fournisseurs réels au choix (variable SMS_PROVIDER) :
 *  - twilio  : API REST Twilio (compte d'essai gratuit, numéro destinataire à vérifier dans la console Twilio) ;
 *  - smsgate : application Android "SMS Gateway" (sms-gate.app) : votre propre téléphone envoie le SMS ;
 *  - none    : SMS simulé (enregistré dans le tableau de bord uniquement).
 */
@Component
public class SmsSender {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final ObjectMapper json = new ObjectMapper();

    @Value("${notif.sms.to}") private String to;
    @Value("${notif.sms.provider}") private String provider;
    @Value("${notif.sms.twilio.account-sid}") private String twilioSid;
    @Value("${notif.sms.twilio.auth-token}") private String twilioToken;
    @Value("${notif.sms.twilio.from}") private String twilioFrom;
    @Value("${notif.sms.smsgate.url}") private String gateUrl;
    @Value("${notif.sms.smsgate.username}") private String gateUser;
    @Value("${notif.sms.smsgate.password}") private String gatePassword;

    public String destinataire() { return to; }
    public String fournisseur() { return configure() ? provider.toLowerCase() : "none"; }

    public boolean configure() {
        return switch (provider.toLowerCase()) {
            case "twilio" -> !twilioSid.isBlank() && !twilioToken.isBlank() && !twilioFrom.isBlank();
            case "smsgate" -> !gateUser.isBlank() && !gatePassword.isBlank();
            default -> false;
        };
    }

    /** Envoie le SMS ; renvoie l'identifiant du fournisseur, lève une exception en cas d'échec. */
    public String envoyer(String texte) throws Exception {
        String corps = texte.length() > 300 ? texte.substring(0, 297) + "..." : texte;   // un SMS reste court
        return provider.equalsIgnoreCase("twilio") ? twilio(corps) : smsGate(corps);
    }

    private String twilio(String texte) throws Exception {
        String form = "To=" + enc(to) + "&From=" + enc(twilioFrom) + "&Body=" + enc(texte);
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.twilio.com/2010-04-01/Accounts/" + twilioSid + "/Messages.json"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", basic(twilioSid, twilioToken))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        return verifier(http.send(req, HttpResponse.BodyHandlers.ofString()), "sid");
    }

    private String smsGate(String texte) throws Exception {
        String body = json.writeValueAsString(Map.of("message", texte, "phoneNumbers", List.of(to)));
        HttpRequest req = HttpRequest.newBuilder(URI.create(gateUrl))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", basic(gateUser, gatePassword))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return verifier(http.send(req, HttpResponse.BodyHandlers.ofString()), "id");
    }

    @SuppressWarnings("unchecked")
    private String verifier(HttpResponse<String> r, String champId) throws Exception {
        if (r.statusCode() / 100 != 2) throw new IllegalStateException("HTTP " + r.statusCode() + " : " + r.body());
        try {
            Object id = json.readValue(r.body(), Map.class).get(champId);
            return id == null ? "OK" : id.toString();
        } catch (Exception e) {
            return "OK";
        }
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String basic(String u, String p) {
        return "Basic " + Base64.getEncoder().encodeToString((u + ":" + p).getBytes(StandardCharsets.UTF_8));
    }
}
