package tn.health.orch;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * PARTIE A : orchestration du processus métier "prise en charge d'une alerte
 * médicale à domicile".
 * 1. gRPC : alerte critique reçue (déjà reçue quand cette méthode est appelée)
 * 2. SOAP : vérification du dossier / de la couverture CNAM
 * 3. REST : envoi de l'ambulance la plus proche
 * 4. GraphQL : fiche d'intervention visible sur le tableau de bord du médecin
 * 5-7. Suite de l'intervention : EN_ROUTE -> SUR_PLACE -> PRISE_EN_CHARGE
 * (statut poussé vers GraphQL)
 * 8. SOAP : émission de la feuille de soins à la clôture -> TERMINEE
 * Si une étape échoue, on le note et on continue : une urgence ne doit jamais
 * être bloquée.
 */
@Service
public class WorkflowService {

    private final SoapClient soap;
    private final RestClient http = RestClient.create();
    private final List<Intervention> interventions = new CopyOnWriteArrayList<>();
    private final AtomicLong prochainId = new AtomicLong();
    private final ScheduledExecutorService planif = Executors.newScheduledThreadPool(2);
    @Value("${urls.rest}")
    private String restUrl;
    @Value("${urls.graphql}")
    private String graphqlUrl;

    private final EventBus events;

    public WorkflowService(SoapClient soap, EventBus events) {
        this.soap = soap;
        this.events = events;
    }

    public List<Intervention> interventions() {
        return List.copyOf(interventions);
    }

    @SuppressWarnings("unchecked")
    public Intervention traiter(String patientId, String type, String valeur) {
        List<String> steps = new ArrayList<>();
        steps.add("1. gRPC : alerte " + type + " (" + valeur + ") reçue pour le patient " + patientId);

        // ---- Étape 2 : SOAP ----
        String droits = "INCONNUS";
        try {
            Map<String, String> r = soap
                    .appeler("verifierDroitsCNAM", SoapClient.params("idPatient", patientId, "codeActe", "AMB")).get(0);
            droits = "true".equals(r.get("droitsOuverts")) ? "OUVERTS (" + r.get("tauxRemboursement") + "%)"
                    : "NON OUVERTS";
            steps.add("2. SOAP : droits CNAM " + droits + " - " + r.get("message"));
        } catch (Exception e) {
            steps.add("2. SOAP : service indisponible (" + e.getMessage() + ")");
        }

        // ---- Étape 3 : REST (profil pour la position GPS, puis envoi de l'ambulance)
        // ----
        String nom = patientId, ambulance = "aucune", urgenceId = "";
        int eta = 0, etaSec = 0;
        try {
            Map<String, Object> p = http.get().uri(restUrl + "/api/patients/" + patientId).retrieve().body(Map.class);
            nom = (String) p.get("nom");
            Map<String, Object> u = http.post().uri(restUrl + "/api/urgences").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("patientId", patientId, "lat", p.get("lat"), "lng", p.get("lng"), "motif", type))
                    .retrieve().body(Map.class);
            urgenceId = (String) u.get("id");
            ambulance = (String) u.get("ambulance");
            etaSec = ((Number) u.get("etaSeconds")).intValue();
            eta = (int) Math.ceil(etaSec / 60.0);
            steps.add("3. REST : ambulance " + ambulance + " dépêchée, arrivée dans ~" + eta + " min");
        } catch (Exception e) {
            steps.add("3. REST : service indisponible (" + e.getMessage() + ")");
        }

        // ---- Étape 4 : GraphQL (mutation creerFiche) ----
        String ficheId = "";
        try {
            String query = "mutation($in: FicheInput!){ creerFiche(input:$in){ id } }";
            Map<String, Object> in = Map.of("patientId", patientId, "type", type, "valeur", valeur,
                    "couvertureCnam", droits, "ambulance", ambulance, "etaMinutes", eta);
            Map<String, Object> resp = http.post().uri(graphqlUrl).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("query", query, "variables", Map.of("in", in))).retrieve().body(Map.class);
            if (resp.containsKey("errors"))
                throw new RuntimeException(String.valueOf(resp.get("errors")));
            ficheId = String.valueOf(
                    ((Map<String, Object>) ((Map<String, Object>) resp.get("data")).get("creerFiche")).get("id"));
            steps.add("4. GraphQL : fiche d'intervention créée sur le tableau de bord du médecin");
        } catch (Exception e) {
            steps.add("4. GraphQL : service indisponible (" + e.getMessage() + ")");
        }

        Intervention iv = new Intervention("I" + prochainId.incrementAndGet(), patientId, nom, type, valeur, droits,
                urgenceId, ambulance, eta, "EN_COURS", steps, LocalDateTime.now().withNano(0).toString(),
                System.currentTimeMillis());
        interventions.add(iv);

        // Suite du processus : changements de statut planifiés, puis facturation SOAP
        planifier(iv.id(), patientId, ficheId, etaSec);

        // Événement : le service de notification prévient le patient (SMS + e-mail)
        events.publier("intervention.created", Map.of("patientId", patientId, "ambulance", iv.ambulance(),
                "etaMinutes", iv.etaMinutes(), "type", type));
        return iv;
    }

    /** Simule la suite de l'intervention : l'ambulance arrive après l'ETA réel. */
    private void planifier(String id, String patientId, String ficheId, int etaSec) {
        int d = Math.max(etaSec, 5);
        planif.schedule(() -> changer(id, ficheId, "EN_ROUTE", "5. REST : ambulance en route vers le patient"), 1,
                TimeUnit.SECONDS);
        planif.schedule(() -> changer(id, ficheId, "SUR_PLACE", "6. REST : ambulance arrivée sur place"), d,
                TimeUnit.SECONDS);
        planif.schedule(
                () -> changer(id, ficheId, "PRISE_EN_CHARGE", "7. Patient pris en charge par l'équipe médicale"),
                d + 15L, TimeUnit.SECONDS);
        planif.schedule(() -> facturer(id, ficheId, patientId), d + 30L, TimeUnit.SECONDS);
    }

    /**
     * Clôture : SOAP émet la feuille de soins certifiée, puis le statut passe à
     * TERMINEE.
     */
    private void facturer(String id, String ficheId, String patientId) {
        String etape;
        try {
            Map<String, String> r = soap.appeler("emettreFeuilleDeSoins",
                    SoapClient.params("idPatient", patientId, "codeActe", "AMB", "montant", "120")).get(0);
            etape = "8. SOAP : feuille de soins " + r.get("numero") + " émise, intervention clôturée";
        } catch (Exception e) {
            etape = "8. SOAP : facturation impossible (" + e.getMessage() + ")";
        }
        changer(id, ficheId, "TERMINEE", etape);
    }

    /**
     * Met à jour l'intervention locale, puis pousse le statut vers GraphQL (la
     * subscription prévient le médecin).
     */
    private synchronized void changer(String id, String ficheId, String statut, String etape) {
        for (int i = 0; i < interventions.size(); i++) {
            Intervention iv = interventions.get(i);
            if (iv.id().equals(id)) {
                interventions.set(i, iv.withStatut(statut, etape));
                if (statut.equals("SUR_PLACE") || statut.equals("TERMINEE"))   // étapes clés : le patient est prévenu
                    events.publier("intervention.updated", Map.of("patientId", iv.patientId(), "statut", statut,
                            "etape", statut.equals("SUR_PLACE") ? "l'ambulance " + iv.ambulance() + " est arrivée sur place."
                                    : "l'intervention est terminée, la feuille de soins CNAM a été émise."));
                break;
            }
        }
        if (ficheId == null || ficheId.isBlank())
            return;
        try {
            http.post().uri(graphqlUrl).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("query", "mutation($id:ID!,$s:String!){ mettreAJourStatut(id:$id, statut:$s){ id } }",
                            "variables", Map.of("id", ficheId, "s", statut)))
                    .retrieve().body(Map.class);
        } catch (Exception e) {
            System.out.println("GraphQL maj statut : " + e.getMessage());
        }
    }
}
