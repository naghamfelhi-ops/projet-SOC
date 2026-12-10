package tn.health.notif;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Boîte de réception des notifications (en mémoire) : c'est ce que le patient voit dans son tableau de bord.
 * Chaque notification garde son statut d'envoi réel (ENVOYE, ECHEC, SIMULE, EN_COURS) et son état lu / non lu.
 */
@Component
public class NotificationStore {

    public enum Statut { EN_COURS, ENVOYE, SIMULE, ECHEC }

    public static final class Notification {
        private final int id;
        private final long ts;
        private final String date, evenement, canal, destinataire, patientId, sujet, message;
        private volatile Statut statut = Statut.EN_COURS;
        private volatile String detail = "";
        private volatile boolean lu;

        Notification(int id, String evenement, String canal, String destinataire, String patientId, String sujet, String message) {
            this.id = id;
            this.ts = System.currentTimeMillis();
            this.date = LocalDateTime.now().withNano(0).toString();
            this.evenement = evenement;
            this.canal = canal;
            this.destinataire = destinataire;
            this.patientId = patientId;
            this.sujet = sujet;
            this.message = message;
        }

        public int getId() { return id; }
        public long getTs() { return ts; }
        public String getDate() { return date; }
        public String getEvenement() { return evenement; }
        public String getCanal() { return canal; }
        public String getDestinataire() { return destinataire; }
        public String getPatientId() { return patientId; }
        public String getSujet() { return sujet; }
        public String getMessage() { return message; }
        public Statut getStatut() { return statut; }
        public String getDetail() { return detail; }
        public boolean isLu() { return lu; }

        void resultat(Statut s, String d) { statut = s; detail = d == null ? "" : d; }
    }

    private final List<Notification> liste = new CopyOnWriteArrayList<>();
    private final AtomicInteger ids = new AtomicInteger(1);

    public Notification ajouter(String evenement, String canal, String destinataire, String patientId, String sujet, String message) {
        Notification n = new Notification(ids.getAndIncrement(), evenement, canal, destinataire, patientId, sujet, message);
        liste.add(n);
        if (liste.size() > 1000) liste.remove(0);   // borne la mémoire
        return n;
    }

    /** Plus récentes d'abord ; patientId vide = toutes. */
    public List<Notification> recentes(String patientId, int max) {
        List<Notification> r = new ArrayList<>();
        for (Notification n : liste) if (concerne(n, patientId)) r.add(n);
        Collections.reverse(r);
        return r.size() > max ? r.subList(0, max) : r;
    }

    public long nonLues(String patientId) {
        return liste.stream().filter(n -> concerne(n, patientId) && !n.lu).count();
    }

    public Optional<Notification> parId(int id) {
        return liste.stream().filter(n -> n.id == id).findFirst();
    }

    public void marquerLue(Notification n) { n.lu = true; }

    public int toutMarquerLu(String patientId) {
        int c = 0;
        for (Notification n : liste) if (concerne(n, patientId) && !n.lu) { n.lu = true; c++; }
        return c;
    }

    private static boolean concerne(Notification n, String patientId) {
        return patientId == null || patientId.isBlank() || patientId.equals(n.patientId);
    }
}
