package tn.health.graphql;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SERVICE 3 (GraphQL). Chaque méthode annotée est un "résolveur" (cours, chap.
 * 6) :
 * 
 * @QueryMapping = query, @MutationMapping = mutation, @SubscriptionMapping =
 *               abonnement temps réel,
 * @SchemaMapping = champ imbriqué (calculé seulement si le client le demande).
 */
@Controller
public class PatientController {

    // ---------- Types (les records correspondent aux types du schéma) ----------
    public enum Risque {
        FAIBLE, MOYEN, ELEVE
    }

    public record Alerte(String date, String type, String gravite) {
    }

    public record Constante(String date, int frequenceCardiaque, int spo2, double temperature) {
    }

    public record Soin(String date, String acte, String medecin) {
    }

    // baseFc / baseSpo2 servent uniquement à générer des constantes réalistes (non
    // exposés)
    public record Patient(String id, String nom, int age, String service, String pathologie, Risque risque,
            int baseFc, int baseSpo2, List<String> traitement, List<Alerte> alertes) {
    }

    public record Fiche(String id, String patientId, String patientNom, String date, String type, String valeur,
            String couvertureCnam, String ambulance, int etaMinutes, String statut) {
    }

    public record FicheInput(String patientId, String type, String valeur, String couvertureCnam,
            String ambulance, int etaMinutes) {
    }

    public record Facteur(String code, int points, String detail) {
    }

    public record ScoreRisque(int score, Risque niveau, String tendanceFc, List<Facteur> facteurs) {
    }

    // ---------- Données simulées ----------
    private final Map<String, Patient> patients = new LinkedHashMap<>();
    private final List<Fiche> fiches = new CopyOnWriteArrayList<>();
    // Flux "chaud" : chaque nouvelle fiche est diffusée à tous les médecins abonnés
    private final Sinks.Many<Fiche> flux = Sinks.many().multicast().directBestEffort();
    // Flux des changements de statut (EN_ROUTE, SUR_PLACE, ...)
    private final Sinks.Many<Fiche> fluxMaj = Sinks.many().multicast().directBestEffort();
    // Dernière mesure critique reçue par patient : la fiche reste cohérente avec
    // l'alerte (SpO2=88% et non 96%)
    private final Map<String, Constante> mesureCritique = new ConcurrentHashMap<>();

    public PatientController() {
        add("P001", "Ahmed Ben Salah", 58, "Cardiologie", "Hypertension", Risque.ELEVE, 74, 97, "Aspirine 100 mg",
                "Bisoprolol 5 mg");
        add("P002", "Sonia Mahjoub", 45, "Pneumologie", "Asthme", Risque.MOYEN, 80, 95, "Ventoline");
        add("P003", "Youssef Bouzid", 63, "Endocrinologie", "Diabète", Risque.MOYEN, 70, 98, "Metformine 850 mg");
        add("P004", "Leila Trabelsi", 34, "Médecine générale", "Migraine", Risque.FAIBLE, 68, 99, "Paracétamol 1 g");
        add("P005", "Karim Jebali", 71, "Cardiologie", "Insuffisance cardiaque", Risque.ELEVE, 84, 94,
                "Furosémide 40 mg", "Bisoprolol 2,5 mg");
        add("P006", "Nadia Ferchichi", 29, "Dermatologie", "Eczéma", Risque.FAIBLE, 66, 99, "Crème dermocorticoïde");
        add("P007", "Mohamed Khelifi", 67, "Pneumologie", "BPCO", Risque.ELEVE, 82, 92, "Tiotropium (inhalateur)");
        add("P008", "Amel Zouari", 52, "Endocrinologie", "Diabète", Risque.MOYEN, 72, 97, "Metformine 1000 mg");
        add("P009", "Slim Chaouch", 41, "Chirurgie", "Hernie inguinale", Risque.FAIBLE, 70, 98, "Paracétamol 1 g");
        add("P010", "Ines Mejri", 38, "Neurologie", "Migraine chronique", Risque.MOYEN, 69, 98, "Sumatriptan 50 mg");
    }

    private void add(String id, String nom, int age, String service, String patho, Risque r, int fc, int spo2,
            String... ttt) {
        patients.put(id, new Patient(id, nom, age, service, patho, r, fc, spo2, List.of(ttt), new ArrayList<>()));
    }

    // ---------- Queries ----------
    @QueryMapping
    public List<Patient> patients(@Argument String service, @Argument String pathologie, @Argument Risque risque) {
        return patients.values().stream()
                .filter(p -> service == null || service.isBlank()
                        || p.service().toLowerCase().contains(service.toLowerCase()))
                .filter(p -> pathologie == null || pathologie.isBlank()
                        || p.pathologie().toLowerCase().contains(pathologie.toLowerCase()))
                .filter(p -> risque == null || p.risque() == risque)
                .toList();
    }

    @QueryMapping
    public Patient patient(@Argument String id) {
        return patients.get(id);
    }

    @QueryMapping
    public List<Fiche> fichesIntervention() {
        List<Fiche> r = new ArrayList<>(fiches);
        Collections.reverse(r); // la plus récente en premier
        return r;
    }

    // ---------- Mutation : créer la fiche d'intervention ----------
    @MutationMapping
    public synchronized Fiche creerFiche(@Argument FicheInput input) {
        Patient p = patients.get(input.patientId());
        String nom = p != null ? p.nom() : input.patientId();
        Fiche f = new Fiche("F" + (fiches.size() + 1), input.patientId(), nom,
                LocalDateTime.now().withNano(0).toString(),
                input.type(), input.valeur(), input.couvertureCnam(), input.ambulance(), input.etaMinutes(),
                "EN_COURS");
        fiches.add(f);
        if (p != null) {
            p.alertes().add(new Alerte(f.date(), input.type(), "CRITIQUE")); // enrichit le dossier
            // la mesure du jour reflète l'alerte (ex. "SpO2=88%")
            int fc = p.baseFc(), sp = p.baseSpo2();
            Matcher ms = Pattern.compile("SpO2\\s*=\\s*(\\d+)").matcher(input.valeur());
            if (ms.find())
                sp = Integer.parseInt(ms.group(1));
            Matcher mf = Pattern.compile("FC\\s*=\\s*(\\d+)").matcher(input.valeur());
            if (mf.find())
                fc = Integer.parseInt(mf.group(1));
            mesureCritique.put(p.id(), new Constante(LocalDate.now().toString(), fc, sp, 36.8));
        }
        flux.tryEmitNext(f); // diffusion temps réel
        return f;
    }

    // ---------- Mutation : changement de statut de l'intervention ----------
    @MutationMapping
    public synchronized Fiche mettreAJourStatut(@Argument String id, @Argument String statut) {
        for (int i = 0; i < fiches.size(); i++) {
            Fiche f = fiches.get(i);
            if (f.id().equals(id)) {
                Fiche maj = new Fiche(f.id(), f.patientId(), f.patientNom(), f.date(), f.type(), f.valeur(),
                        f.couvertureCnam(), f.ambulance(), f.etaMinutes(), statut);
                fiches.set(i, maj);
                if ("TERMINEE".equals(statut))
                    mesureCritique.remove(f.patientId()); // le patient revient à la normale
                fluxMaj.tryEmitNext(maj);
                return maj;
            }
        }
        throw new IllegalArgumentException("Fiche inconnue : " + id);
    }

    // ---------- Subscriptions : tableau de bord du médecin en direct ----------
    @SubscriptionMapping
    public Flux<Fiche> nouvelleFiche() {
        return flux.asFlux();
    }

    @SubscriptionMapping
    public Flux<Fiche> ficheMiseAJour() {
        return fluxMaj.asFlux();
    }

    // Enrichissement de la fiche : le dossier du patient est joint à la demande
    @SchemaMapping(typeName = "FicheIntervention", field = "patient")
    public Patient patientDeLaFiche(Fiche f) {
        return patients.get(f.patientId());
    }

    // ---------- Résolveurs de champs imbriqués ----------
    @SchemaMapping(typeName = "Patient")
    public List<Constante> constantes(Patient p, @Argument Integer limit) {
        return serie(p, limit == null ? 7 : Math.min(limit, 30));
    }

    @SchemaMapping(typeName = "Patient")
    public List<Soin> historique(Patient p, @Argument Integer limit) {
        List<Soin> tous = List.of(
                new Soin(LocalDate.now().minusDays(10).toString(), "Consultation " + p.service(), "Dr Ben Ali"),
                new Soin(LocalDate.now().minusDays(40).toString(), "Électrocardiogramme", "Dr Ben Ali"),
                new Soin(LocalDate.now().minusDays(90).toString(), "Bilan sanguin", "Dr Gharbi"),
                new Soin(LocalDate.now().minusDays(180).toString(), "Radiologie", "Dr Mansour"));
        return limit == null ? tous : tous.subList(0, Math.min(limit, tous.size()));
    }

    /**
     * SCORE DE RISQUE EXPLICABLE (0-100) : somme de points, chaque facteur est
     * détaillé.
     * - risque de base lié à la pathologie : 30 / 15 / 5
     * - âge > 60 : +10, âge > 75 : +15
     * - alertes récentes : +10 chacune (max 30)
     * - SpO2 minimale sur 7 jours < 95 : +15, < 92 : +25
     * - fréquence cardiaque moyenne hors de 60-100 : +10
     * - tendance de la fréquence cardiaque en hausse (> 1,5 bpm/jour) : +10
     */
    @SchemaMapping(typeName = "Patient")
    public ScoreRisque scoreRisque(Patient p) {
        List<Constante> c = serie(p, 7);
        List<Facteur> f = new ArrayList<>();
        f.add(new Facteur("BASE", switch (p.risque()) {
            case ELEVE -> 30;
            case MOYEN -> 15;
            default -> 5;
        }, p.pathologie()));
        if (p.age() > 75)
            f.add(new Facteur("AGE", 15, p.age() + " ans"));
        else if (p.age() > 60)
            f.add(new Facteur("AGE", 10, p.age() + " ans"));
        if (!p.alertes().isEmpty())
            f.add(new Facteur("ALERTES", Math.min(30, 10 * p.alertes().size()), String.valueOf(p.alertes().size())));
        int spMin = c.stream().mapToInt(Constante::spo2).min().orElse(100);
        if (spMin < 92)
            f.add(new Facteur("SPO2", 25, spMin + "%"));
        else if (spMin < 95)
            f.add(new Facteur("SPO2", 15, spMin + "%"));
        double fcMoy = c.stream().mapToInt(Constante::frequenceCardiaque).average().orElse(0);
        if (fcMoy > 100 || fcMoy < 60)
            f.add(new Facteur("FC_MOYENNE", 10, Math.round(fcMoy) + " bpm"));
        // pente par jour (régression linéaire) : la liste est du plus récent au plus
        // ancien, on la remet dans l'ordre
        double[] y = new double[c.size()];
        for (int i = 0; i < c.size(); i++)
            y[i] = c.get(c.size() - 1 - i).frequenceCardiaque();
        double pente = pente(y);
        String tendance = pente > 1.5 ? "HAUSSE" : pente < -1.5 ? "BAISSE" : "STABLE";
        if (tendance.equals("HAUSSE"))
            f.add(new Facteur("TENDANCE_FC", 10, String.format(Locale.ROOT, "+%.1f bpm/jour", pente)));
        int score = Math.min(100, f.stream().mapToInt(Facteur::points).sum());
        return new ScoreRisque(score, score < 30 ? Risque.FAIBLE : score < 60 ? Risque.MOYEN : Risque.ELEVE, tendance,
                f);
    }

    // ---------- outils internes ----------
    private List<Constante> serie(Patient p, int n) {
        List<Constante> r = new ArrayList<>();
        for (int i = 0; i < n; i++) { // valeurs pseudo-aléatoires mais stables ; i = 0 : aujourd'hui
            if (i == 0 && mesureCritique.containsKey(p.id())) { // intervention en cours : mesure de l'alerte
                r.add(mesureCritique.get(p.id()));
                continue;
            }
            r.add(new Constante(LocalDate.now().minusDays(i).toString(),
                    p.baseFc() + ((i * 7 + 3) % 9) - 4,
                    p.baseSpo2() - (i % 3 == 0 ? 1 : 0),
                    36.6 + ((i * 3) % 5) / 10.0));
        }
        return r;
    }

    private static double pente(double[] y) {
        int n = y.length;
        if (n < 2)
            return 0;
        double sx = 0, sy = 0, sxy = 0, sxx = 0;
        for (int i = 0; i < n; i++) {
            sx += i;
            sy += y[i];
            sxy += i * y[i];
            sxx += (double) i * i;
        }
        double d = n * sxx - sx * sx;
        return d == 0 ? 0 : (n * sxy - sx * sy) / d;
    }

}
