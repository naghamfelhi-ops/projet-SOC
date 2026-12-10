package tn.health.rest;

import org.springframework.stereotype.Component;
import tn.health.rest.Models.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** "Base de données" en mémoire, remplie au démarrage : 10 patients, 8 médecins. */
@Component
public class Store {
    public final Map<Integer, Slot> slots = new ConcurrentHashMap<>();
    public final Map<Integer, Appointment> appointments = new ConcurrentHashMap<>();
    public final Map<String, Patient> patients = new ConcurrentHashMap<>();
    public final List<Medecin> medecins = new CopyOnWriteArrayList<>();
    public final List<Prescription> prescriptions = new CopyOnWriteArrayList<>();
    public final Map<Integer, Ordonnance> ordonnances = new ConcurrentHashMap<>();
    public final Map<Integer, Certificat> certificats = new ConcurrentHashMap<>();
    public final List<Chirurgie> chirurgies = new CopyOnWriteArrayList<>();
    public final Map<String, DocMeta> documents = new ConcurrentHashMap<>();   // registre d'authenticité
    public final Map<String, byte[]> pdfs = new ConcurrentHashMap<>();         // PDF générés
    public final List<Ambulance> ambulances = new CopyOnWriteArrayList<>();
    public final Map<String, Urgence> urgences = new ConcurrentHashMap<>();

    private final AtomicInteger appointmentIds = new AtomicInteger(1);
    private final AtomicInteger ordonnanceIds = new AtomicInteger(1);
    private final AtomicInteger prescriptionIds = new AtomicInteger(1);
    private final AtomicInteger certificatIds = new AtomicInteger(1);
    private final AtomicInteger chirurgieIds = new AtomicInteger(1);

    private final AtomicInteger slotIds = new AtomicInteger(1);
    public int nextSlotId() { return slotIds.getAndIncrement(); }
    public int nextAppointmentId() { return appointmentIds.getAndIncrement(); }
    public int nextCertificatId() { return certificatIds.getAndIncrement(); }
    public int nextChirurgieId() { return chirurgieIds.getAndIncrement(); }

    /** Crée une ordonnance et ses lignes (utilisé au démarrage et par le médecin). */
    public synchronized Ordonnance creerOrdonnance(String patientId, String medecin, String note, List<LigneOrdonnance> lignes) {
        String date = LocalDate.now().toString();
        int id = ordonnanceIds.getAndIncrement();
        Ordonnance o = new Ordonnance(id, patientId, medecin, date, note == null ? "" : note);
        ordonnances.put(id, o);
        for (LigneOrdonnance l : lignes)
            prescriptions.add(new Prescription(prescriptionIds.getAndIncrement(), id, patientId, date, medecin,
                    l.medicament(), l.posologie(), l.heures() == null ? List.of() : l.heures()));
        return o;
    }

    private static LigneOrdonnance l(String med, String poso, String... heures) { return new LigneOrdonnance(med, poso, List.of(heures)); }

    public Store() {
        // ----- 8 médecins -----
        String[][] docs = {{"Dr Ben Ali", "cardiologie"}, {"Dr Trabelsi", "dermatologie"}, {"Dr Gharbi", "generaliste"},
                {"Dr Mansour", "pneumologie"}, {"Dr Khelifi", "endocrinologie"}, {"Dr Jlassi", "neurologie"},
                {"Dr Hamdi", "ophtalmologie"}, {"Dr Sassi", "chirurgie"}};
        for (String[] d : docs) medecins.add(new Medecin(d[0], d[1]));

        // ----- Créneaux : 14 prochains jours (hors week-end), 2 créneaux par médecin et par jour -----
        for (int j = 1; j <= 14; j++) {
            LocalDate d = LocalDate.now().plusDays(j);
            if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
            for (String[] m : docs)
                for (String h : new String[]{"09:00", "10:30"}) { int id = nextSlotId(); slots.put(id, new Slot(id, m[0], m[1], d + " " + h, true)); }
        }

        // ----- 10 patients (lat/lng = domicile, utilisé pour la carte d'urgence) -----
        p("P001", "Ahmed Ben Salah", "26321268", "Tunis Centre", 36.8065, 10.1815);
        p("P002", "Sonia Mahjoub", "20333444", "Ariana", 36.8665, 10.1647);
        p("P003", "Youssef Bouzid", "20555666", "La Marsa", 36.8782, 10.3247);
        p("P004", "Leila Trabelsi", "20777888", "Ben Arous", 36.7531, 10.2189);
        p("P005", "Karim Jebali", "21111001", "La Manouba", 36.8089, 10.0863);
        p("P006", "Nadia Ferchichi", "21111002", "Carthage", 36.8528, 10.3233);
        p("P007", "Mohamed Khelifi", "21111003", "Bardo", 36.8092, 10.1342);
        p("P008", "Amel Zouari", "21111004", "Lac 2", 36.8420, 10.2700);
        p("P009", "Slim Chaouch", "21111005", "Ezzahra", 36.7437, 10.3072);
        p("P010", "Ines Mejri", "21111006", "El Menzah", 36.8379, 10.1790);
        // Patient de démonstration : coordonnées réelles qui reçoivent les SMS / e-mails
        Patient demo = patients.get("P001");
        patients.put("P001", new Patient("P001", demo.nom(), "felhinagham885@gmail.com", demo.telephone(), demo.adresse(), demo.lat(), demo.lng()));

        // ----- Ordonnances -----
        creerOrdonnance("P001", "Dr Ben Ali", "Contrôle tensionnel dans 3 mois", List.of(l("Aspirine 100 mg", "1 comprimé le matin", "08:00"), l("Bisoprolol 5 mg", "1 comprimé matin et soir", "08:00", "20:00")));
        creerOrdonnance("P002", "Dr Mansour", "", List.of(l("Ventoline", "2 bouffées 3 fois par jour", "08:00", "14:00", "20:00")));
        creerOrdonnance("P003", "Dr Khelifi", "Contrôle de la glycémie à jeun", List.of(l("Metformine 850 mg", "1 comprimé matin et soir", "08:00", "20:00")));
        creerOrdonnance("P004", "Dr Gharbi", "", List.of(l("Paracétamol 1 g", "1 comprimé si douleur")));
        creerOrdonnance("P005", "Dr Ben Ali", "Pesée quotidienne", List.of(l("Furosémide 40 mg", "1 comprimé le matin", "08:00"), l("Bisoprolol 2,5 mg", "1 comprimé le matin", "08:00")));
        creerOrdonnance("P006", "Dr Trabelsi", "", List.of(l("Crème dermocorticoïde", "1 application le soir sur les lésions", "21:00")));
        creerOrdonnance("P007", "Dr Mansour", "Arrêt du tabac conseillé", List.of(l("Tiotropium (inhalateur)", "1 inhalation par jour", "09:00")));
        creerOrdonnance("P008", "Dr Khelifi", "", List.of(l("Metformine 1000 mg", "1 comprimé matin et soir", "08:00", "20:00")));
        creerOrdonnance("P009", "Dr Sassi", "Avant l'opération", List.of(l("Paracétamol 1 g", "1 comprimé si douleur")));
        creerOrdonnance("P010", "Dr Jlassi", "", List.of(l("Sumatriptan 50 mg", "1 comprimé dès le début d'une crise")));

        // ----- Chirurgies programmées (rappels) -----
        chirurgies.add(new Chirurgie(nextChirurgieId(), "P009", "Dr Sassi", LocalDate.now().plusDays(6) + " 08:00",
                "Cure de hernie inguinale", "À jeun depuis minuit, douche antiseptique la veille, venir accompagné."));
        chirurgies.add(new Chirurgie(nextChirurgieId(), "P005", "Dr Ben Ali", LocalDate.now().plusDays(10) + " 07:30",
                "Pose d'un stimulateur cardiaque", "À jeun 8 heures avant, apporter le bilan sanguin et la liste des médicaments."));

        // ----- Ambulances -----
        ambulances.add(new Ambulance("A1", "SAMU Tunis Centre", 36.8002, 10.1858));
        ambulances.add(new Ambulance("A2", "SAMU La Marsa", 36.8850, 10.3300));
        ambulances.add(new Ambulance("A3", "SAMU Ariana", 36.8600, 10.1900));
        ambulances.add(new Ambulance("A4", "SAMU Ben Arous", 36.7531, 10.2189));
    }

    private void p(String id, String nom, String tel, String adresse, double lat, double lng) {
        String mail = nom.toLowerCase().replace(" ", ".") + "@mail.tn";
        patients.put(id, new Patient(id, nom, mail, tel, adresse, lat, lng));
    }
}
