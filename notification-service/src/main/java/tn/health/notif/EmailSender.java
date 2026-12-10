package tn.health.notif;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Canal E-MAIL : envoi réel par SMTP (Spring Mail / Jakarta Mail).
 * Sans identifiants SMTP (MAIL_USERNAME / MAIL_PASSWORD), l'e-mail est seulement simulé.
 */
@Component
public class EmailSender {
    private final JavaMailSender mail;
    @Value("${spring.mail.username:}") private String from;
    @Value("${spring.mail.password:}") private String password;
    @Value("${notif.email.to}") private String to;
    @Value("${notif.email.from-name}") private String fromName;

    public EmailSender(JavaMailSender mail) { this.mail = mail; }

    public boolean configure() { return !from.isBlank() && !password.isBlank(); }
    public String destinataire() { return to; }

    /** Envoie l'e-mail ; lève une exception en cas d'échec (le statut ECHEC est alors enregistré). */
    public void envoyer(String sujet, String message) throws Exception {
        MimeMessage m = mail.createMimeMessage();
        MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
        h.setFrom(new InternetAddress(from, fromName, "UTF-8"));
        h.setTo(to);
        h.setSubject("[Smart Healthcare] " + sujet);
        h.setText(message, html(sujet, message));   // texte brut + version HTML
        mail.send(m);
    }

    private static String html(String sujet, String message) {
        return "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:560px;margin:auto;border:1px solid #d9e1ec;border-radius:12px;overflow:hidden\">"
                + "<div style=\"background:#0b6b63;color:#fff;padding:16px 20px;font-size:18px;font-weight:700\">Smart Healthcare</div>"
                + "<div style=\"padding:20px;color:#10233a\"><h2 style=\"margin:0 0 12px;font-size:18px\">" + HtmlUtils.htmlEscape(sujet) + "</h2>"
                + "<p style=\"font-size:15px;line-height:1.5\">" + HtmlUtils.htmlEscape(message) + "</p></div>"
                + "<div style=\"padding:12px 20px;background:#f2f5f9;color:#4b5b70;font-size:12px\">Message automatique de la plateforme "
                + "Hôpital connecté &amp; suivi de santé à domicile. Retrouvez toutes vos notifications dans votre espace patient.</div></div>";
    }
}
