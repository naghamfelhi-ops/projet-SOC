package tn.health.rest;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tn.health.rest.Models.*;

import java.util.*;

/**
 * SERVICE 2 (REST) : portail patient & rendez-vous.
 * Respecte les règles du cours : URI = ressource, verbes HTTP = actions (CRUD), codes HTTP, JSON.
 */
@RestController
@RequestMapping("/api")
public class ApiController {

    private final Store s;
    private final Events events;
    public ApiController(Store s, Events events) { this.s = s; this.events = events; }

    private static final String ROLE = "X-Role", PID = "X-Patient-Id", NOM = "X-Nom";

    // ===== Médecins =====
    @Operation(summary = "Liste des médecins")
    @GetMapping("/medecins")
    public List<Medecin> medecins() { return s.medecins; }

    // ===== Créneaux & rendez-vous (CRUD) =====
    @Operation(summary = "Lister les créneaux libres (filtres optionnels : spécialité, médecin)")
    @GetMapping("/slots")
    public List<Slot> slots(@RequestParam(required = false) String speciality,
                            @RequestParam(required = false) String medecin) {
        return s.slots.values().stream()
                .filter(Slot::libre)   // un créneau réservé disparaît pour TOUS les autres patients
                .filter(x -> speciality == null || speciality.isBlank() || x.specialite().equalsIgnoreCase(speciality))
                .filter(x -> medecin == null || medecin.isBlank() || x.medecin().equals(medecin))
                .sorted(Comparator.comparing(Slot::date).thenComparing(Slot::id)).toList();
    }

    @Operation(summary = "Ouvrir un nouveau créneau (le médecin ouvre les siens, l'administrateur pour tout médecin)")
    @PostMapping("/slots")
    @ResponseStatus(HttpStatus.CREATED)
    public synchronized Slot ouvrirCreneau(@RequestBody SlotRequest r,
                                           @RequestHeader(value = ROLE, defaultValue = "") String role,
                                           @RequestHeader(value = NOM, defaultValue = "") String nom) {
        String medecin = role.equals("doctor") ? nom : r.medecin();
        Medecin m = s.medecins.stream().filter(x -> x.nom().equals(medecin)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Médecin inconnu"));
        if (r.date() == null || !r.date().matches("\\d{4}-\\d{2}-\\d{2}[ T]\\d{2}:\\d{2}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date attendue au format AAAA-MM-JJ HH:mm");
        String date = r.date().replace("T", " ");
        boolean existe = s.slots.values().stream().anyMatch(x -> x.medecin().equals(medecin) && x.date().equals(date));
        if (existe) throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce créneau existe déjà");
        Slot sl = new Slot(s.nextSlotId(), m.nom(), m.specialite(), date, true);
        s.slots.put(sl.id(), sl);
        return sl;
    }

    @Operation(summary = "Supprimer un créneau libre")
    @DeleteMapping("/slots/{id}")
    public synchronized Map<String, Object> supprimerCreneau(@PathVariable int id,
                                                             @RequestHeader(value = ROLE, defaultValue = "") String role,
                                                             @RequestHeader(value = NOM, defaultValue = "") String nom) {
        Slot sl = s.slots.get(id);
        if (sl == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Créneau inconnu");
        if (role.equals("doctor") && !sl.medecin().equals(nom)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Créneau d'un autre médecin");
        if (!sl.libre()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Créneau réservé : annulez d'abord le rendez-vous");
        s.slots.remove(id);
        return Map.of("deleted", true, "id", id);
    }

    @Operation(summary = "Rendez-vous d'un patient")
    @GetMapping("/appointments")
    public List<Appointment> appointments(@RequestParam String patientId) {
        return s.appointments.values().stream().filter(a -> a.patientId().equals(patientId))
                .sorted(Comparator.comparing(Appointment::date)).toList();
    }

    @Operation(summary = "Tous les rendez-vous (médecin / administrateur)")
    @GetMapping("/appointments/all")
    public List<Appointment> allAppointments() {
        return s.appointments.values().stream().sorted(Comparator.comparing(Appointment::date)).toList();
    }

    @Operation(summary = "Agenda d'un médecin (le médecin connecté voit le sien)")
    @GetMapping("/appointments/agenda")
    public List<Appointment> agenda(@RequestHeader(value = ROLE, defaultValue = "") String role,
                                    @RequestHeader(value = NOM, defaultValue = "") String nom,
                                    @RequestParam(required = false) String medecin) {
        String m = role.equals("doctor") ? nom : (medecin == null ? "" : medecin);
        return s.appointments.values().stream().filter(a -> m.isEmpty() || a.medecin().equals(m))
                .sorted(Comparator.comparing(Appointment::date)).toList();
    }

    @Operation(summary = "Prendre un rendez-vous (réserve le créneau)")
    @PostMapping("/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    public synchronized Appointment book(@RequestBody BookRequest r,
                                         @RequestHeader(value = ROLE, defaultValue = "") String role,
                                         @RequestHeader(value = PID, defaultValue = "") String pid) {
        String patientId = role.equals("patient") ? pid : r.patientId();   // un patient ne réserve que pour lui
        Slot sl = s.slots.get(r.slotId());
        if (sl == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Créneau inconnu");
        if (!sl.libre()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Créneau déjà pris");
        s.slots.put(sl.id(), sl.avecLibre(false));
        Patient p = s.patients.get(patientId);
        Appointment a = new Appointment(s.nextAppointmentId(), patientId, p == null ? patientId : p.nom(), sl.id(), sl.medecin(), sl.specialite(), sl.date());
        s.appointments.put(a.id(), a);
        events.publier("rdv.booked", Map.of("patientId", patientId, "patientNom", a.patientNom(), "medecin", a.medecin(),
                "specialite", a.specialite(), "date", a.date(), "rdvId", a.id()));
        return a;
    }

    @Operation(summary = "Modifier un rendez-vous (changer de créneau)")
    @PutMapping("/appointments/{id}")
    public synchronized Appointment move(@PathVariable int id, @RequestBody MoveRequest r,
                                         @RequestHeader(value = ROLE, defaultValue = "") String role,
                                         @RequestHeader(value = PID, defaultValue = "") String pid) {
        Appointment old = s.appointments.get(id);
        if (old == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Rendez-vous inconnu");
        if (role.equals("patient") && !old.patientId().equals(pid)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rendez-vous d'un autre patient");
        Slot nouveau = s.slots.get(r.slotId());
        if (nouveau == null || !nouveau.libre()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Créneau indisponible");
        s.slots.computeIfPresent(old.slotId(), (k, v) -> v.avecLibre(true));   // libère l'ancien
        s.slots.put(nouveau.id(), nouveau.avecLibre(false));                   // prend le nouveau
        Appointment a = new Appointment(id, old.patientId(), old.patientNom(), nouveau.id(), nouveau.medecin(), nouveau.specialite(), nouveau.date());
        s.appointments.put(id, a);
        events.publier("rdv.moved", Map.of("patientId", a.patientId(), "medecin", a.medecin(), "date", a.date(), "rdvId", id));
        return a;
    }

    @Operation(summary = "Annuler un rendez-vous")
    @DeleteMapping("/appointments/{id}")
    public synchronized Map<String, Object> cancel(@PathVariable int id,
                                                   @RequestHeader(value = ROLE, defaultValue = "") String role,
                                                   @RequestHeader(value = PID, defaultValue = "") String pid) {
        Appointment a = s.appointments.get(id);
        if (a == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Rendez-vous inconnu");
        if (role.equals("patient") && !a.patientId().equals(pid)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rendez-vous d'un autre patient");
        s.appointments.remove(id);
        s.slots.computeIfPresent(a.slotId(), (k, v) -> v.avecLibre(true));
        events.publier("rdv.cancelled", Map.of("patientId", a.patientId(), "medecin", a.medecin(), "date", a.date(), "rdvId", id));
        return Map.of("deleted", true, "id", id);
    }

    // ===== Ordonnances (lecture) =====
    @Operation(summary = "Historique des prescriptions d'un patient")
    @GetMapping("/prescriptions")
    public List<Prescription> prescriptions(@RequestParam String patientId) {
        return s.prescriptions.stream().filter(p -> p.patientId().equals(patientId)).toList();
    }

    // ===== Chirurgies programmées =====
    @Operation(summary = "Chirurgies programmées (un patient voit les siennes)")
    @GetMapping("/chirurgies")
    public List<Chirurgie> chirurgies(@RequestHeader(value = ROLE, defaultValue = "") String role,
                                      @RequestHeader(value = PID, defaultValue = "") String pid,
                                      @RequestParam(required = false) String patientId) {
        String cible = role.equals("patient") ? pid : patientId;
        return s.chirurgies.stream().filter(c -> cible == null || cible.isBlank() || c.patientId().equals(cible))
                .sorted(Comparator.comparing(Chirurgie::date)).toList();
    }

    @Operation(summary = "Programmer une chirurgie (médecin)")
    @PostMapping("/chirurgies")
    @ResponseStatus(HttpStatus.CREATED)
    public Chirurgie programmer(@RequestBody ChirurgieRequest r, @RequestHeader(value = NOM, defaultValue = "Médecin") String medecin) {
        Patient p = s.patients.get(r.patientId());
        if (p == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient inconnu");
        Chirurgie c = new Chirurgie(s.nextChirurgieId(), r.patientId(), medecin, r.date().replace("T", " "), r.intitule(), r.consignes() == null ? "" : r.consignes());
        s.chirurgies.add(c);
        events.publier("chirurgie.scheduled", Map.of("patientId", c.patientId(), "patientNom", p.nom(), "medecin", medecin,
                "date", c.date(), "intitule", c.intitule(), "consignes", c.consignes()));
        return c;
    }

    // ===== Profil patient =====
    @Operation(summary = "Liste des patients (médecin / administrateur)")
    @GetMapping("/patients")
    public List<Patient> patients() {
        return s.patients.values().stream().sorted(Comparator.comparing(Patient::id)).toList();
    }

    @Operation(summary = "Consulter le profil")
    @GetMapping("/patients/{id}")
    public Patient patient(@PathVariable String id) {
        Patient p = s.patients.get(id);
        if (p == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient inconnu");
        return p;
    }

    @Operation(summary = "Mettre à jour le profil et les coordonnées")
    @PutMapping("/patients/{id}")
    public Patient updatePatient(@PathVariable String id, @RequestBody Patient p) {
        Patient old = patient(id);
        if (p.email() == null || !p.email().matches("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Adresse e-mail invalide");
        if (p.telephone() == null || !p.telephone().replace(" ", "").matches("^\\+?\\d{8,15}$"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Numéro de téléphone invalide (8 à 15 chiffres)");
        if (p.adresse() == null || p.adresse().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Adresse obligatoire");
        Patient maj = new Patient(id, old.nom(), p.email(), p.telephone(), p.adresse(), old.lat(), old.lng());
        s.patients.put(id, maj);
        return maj;
    }

    // ===== Rappels : médicaments, rendez-vous, chirurgies =====
    @Operation(summary = "Rappels de prise de médicaments, de rendez-vous et de chirurgies")
    @GetMapping("/rappels")
    public List<Map<String, String>> rappels(@RequestParam String patientId) {
        List<Map<String, String>> r = new ArrayList<>();
        for (Prescription p : s.prescriptions) {
            if (!p.patientId().equals(patientId)) continue;
            for (String h : p.heures()) r.add(Map.of("type", "med", "heure", h, "texte", p.medicament()));
        }
        for (Appointment a : appointments(patientId))
            r.add(Map.of("type", "rdv", "heure", a.date(), "texte", a.specialite() + " - " + a.medecin()));
        for (Chirurgie c : s.chirurgies)
            if (c.patientId().equals(patientId)) r.add(Map.of("type", "chir", "heure", c.date(), "texte", c.intitule(), "consignes", c.consignes()));
        return r;
    }

    // ===== Ambulances & urgences =====
    @Operation(summary = "Liste des ambulances")
    @GetMapping("/ambulances")
    public List<Ambulance> ambulances() { return s.ambulances; }

    @Operation(summary = "Déclencher une urgence : envoie l'ambulance la plus proche")
    @PostMapping("/urgences")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> urgence(@RequestBody UrgenceRequest r) {
        Ambulance proche = Collections.min(s.ambulances,
                Comparator.comparingDouble(a -> distanceKm(a.lat(), a.lng(), r.lat(), r.lng())));
        double km = distanceKm(proche.lat(), proche.lng(), r.lat(), r.lng());
        long duree = (long) Math.max(90, km * 30) * 1000;   // ~30 s/km, minimum 90 s (démo)
        Urgence u = new Urgence("U" + (s.urgences.size() + 1), r.patientId(), r.lat(), r.lng(), proche.nom(),
                proche.lat(), proche.lng(), r.motif(), System.currentTimeMillis(), duree);
        s.urgences.put(u.id(), u);
        return vue(u);
    }

    @Operation(summary = "Suivi d'une urgence (position actuelle de l'ambulance)")
    @GetMapping("/urgences/{id}")
    public Map<String, Object> urgenceById(@PathVariable String id,
                                           @RequestHeader(value = ROLE, defaultValue = "") String role,
                                           @RequestHeader(value = PID, defaultValue = "") String pid) {
        Urgence u = s.urgences.get(id);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Urgence inconnue");
        if (role.equals("patient") && !u.patientId().equals(pid)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Urgence d'un autre patient");
        return vue(u);
    }

    @GetMapping("/urgences")
    public List<Map<String, Object>> urgences() { return s.urgences.values().stream().map(this::vue).toList(); }

    @Operation(summary = "Statistiques")
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return Map.of("rendezVous", s.appointments.size(),
                "creneauxLibres", s.slots.values().stream().filter(Slot::libre).count(),
                "urgences", s.urgences.size(), "patients", s.patients.size());
    }

    // ---- outils internes ----
    // Position de l'ambulance = interpolation linéaire entre son départ et le patient
    private Map<String, Object> vue(Urgence u) {
        double prog = Math.min(1.0, (System.currentTimeMillis() - u.createdAt()) / (double) u.dureeMs());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.id());
        m.put("patientId", u.patientId());
        m.put("patientLat", u.patientLat());
        m.put("patientLng", u.patientLng());
        m.put("ambulance", u.ambulance());
        m.put("currentLat", u.startLat() + (u.patientLat() - u.startLat()) * prog);
        m.put("currentLng", u.startLng() + (u.patientLng() - u.startLng()) * prog);
        m.put("etaSeconds", Math.round((1 - prog) * u.dureeMs() / 1000.0));
        m.put("statut", prog >= 1 ? "ARRIVEE" : "EN_ROUTE");
        return m;
    }

    // Formule de haversine : distance en km entre 2 points GPS
    private static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1), dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
