package tn.health.rest;

import java.util.List;

/** Objets échangés par l'API REST (des "records" Java 17 : simples et immuables). */
public final class Models {
    private Models() {}

    public record Slot(int id, String medecin, String specialite, String date, boolean libre) {
        public Slot avecLibre(boolean l) { return new Slot(id, medecin, specialite, date, l); }
    }
    public record Appointment(int id, String patientId, String patientNom, int slotId, String medecin, String specialite, String date) {}
    public record BookRequest(String patientId, int slotId) {}
    public record MoveRequest(int slotId) {}
    public record SlotRequest(String medecin, String date) {}
    public record Patient(String id, String nom, String email, String telephone, String adresse, double lat, double lng) {}
    public record Medecin(String nom, String specialite) {}

    // Ordonnances : une ordonnance = plusieurs lignes (Prescription) partageant le même ordonnanceId
    public record Prescription(int id, int ordonnanceId, String patientId, String date, String medecin,
                               String medicament, String posologie, List<String> heures) {}
    public record LigneOrdonnance(String medicament, String posologie, List<String> heures) {}
    public record OrdonnanceRequest(String patientId, String note, List<LigneOrdonnance> lignes) {}
    public record Ordonnance(int id, String patientId, String medecin, String date, String note) {}

    public record CertificatRequest(String patientId, String type, int jours, String motif) {}
    public record Certificat(int id, String patientId, String medecin, String date, String type, int jours, String motif) {}

    public record ChirurgieRequest(String patientId, String date, String intitule, String consignes) {}
    public record Chirurgie(int id, String patientId, String medecin, String date, String intitule, String consignes) {}

    /** Document enregistré (registre d'authenticité) : le QR code du PDF pointe vers /api/verify/{code}. */
    public record DocMeta(String code, String type, String patientId, String patientNom, String medecin,
                          String date, String titre, String empreinte) {}

    public record Ambulance(String id, String nom, double lat, double lng) {}
    public record UrgenceRequest(String patientId, double lat, double lng, String motif) {}
    public record Urgence(String id, String patientId, double patientLat, double patientLng, String ambulance,
                          double startLat, double startLng, String motif, long createdAt, long dureeMs) {}
}
