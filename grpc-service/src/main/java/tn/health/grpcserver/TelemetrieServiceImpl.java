package tn.health.grpcserver;

import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import tn.health.grpc.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * SERVICE 4 (gRPC) : implémentation du contrat telemetrie.proto.
 * - détecte les seuils critiques -> événement "alert.critical" dans RabbitMQ
 * - détecte les TENDANCES anormales (avant le seuil) -> événement
 * "alert.warning"
 */
public class TelemetrieServiceImpl extends TelemetrieServiceGrpc.TelemetrieServiceImplBase {

    // Seuils critiques
    static final int FC_MAX = 130, FC_MIN = 40, SPO2_MIN = 90;
    static final long ANTI_SPAM_MS = 60_000; // une même alerte au plus 1 fois par minute et par patient
    static final int FENETRE = 15; // nombre de mesures gardées pour calculer la tendance

    private final EventPublisher publisher = new EventPublisher();
    private final Map<String, Mesure> dernieres = new ConcurrentHashMap<>();
    private final Map<String, Deque<Mesure>> fenetres = new ConcurrentHashMap<>();
    private final Set<ServerCallStreamObserver<Alerte>> abonnes = ConcurrentHashMap.newKeySet();
    private final Map<String, Long> derniereAlerte = new ConcurrentHashMap<>();
    public final Set<String> crisesDemandees = ConcurrentHashMap.newKeySet(); // lus par le capteur virtuel
    public final Set<String> degradationsDemandees = ConcurrentHashMap.newKeySet();

    // ---- Client streaming : le capteur envoie des mesures en continu ----
    @Override
    public StreamObserver<Mesure> envoyerMesures(StreamObserver<Resume> responseObserver) {
        return new StreamObserver<>() {
            int recues = 0, alertes = 0;

            @Override
            public void onNext(Mesure m) {
                recues++;
                dernieres.put(m.getPatientId(), m);
                if (detecterSeuil(m))
                    alertes++;
                else
                    analyserTendance(m); // pas de seuil dépassé : on cherche une dérive
            }

            @Override
            public void onError(Throwable t) {
                System.err.println("Flux de mesures interrompu : " + t.getMessage());
            }

            @Override
            public void onCompleted() {
                responseObserver
                        .onNext(Resume.newBuilder().setMesuresRecues(recues).setAlertesGenerees(alertes).build());
                responseObserver.onCompleted();
            }
        };
    }

    // ---- Server streaming : alternative directe au broker (ALERT_TRANSPORT=grpc)
    // ----
    @Override
    public void surveillerAlertes(Abonnement request, StreamObserver<Alerte> responseObserver) {
        ServerCallStreamObserver<Alerte> s = (ServerCallStreamObserver<Alerte>) responseObserver;
        s.setOnCancelHandler(() -> abonnes.remove(s));
        abonnes.add(s);
    }

    // ---- Unary : état d'un capteur ----
    @Override
    public void obtenirEtatCapteur(CapteurRequest req, StreamObserver<EtatCapteur> responseObserver) {
        Mesure m = dernieres.get(req.getPatientId());
        boolean connecte = m != null && System.currentTimeMillis() - m.getTimestamp() < 5000;
        EtatCapteur.Builder b = EtatCapteur.newBuilder()
                .setPatientId(req.getPatientId()).setConnecte(connecte)
                .setBatterie(60 + Math.floorMod(req.getPatientId().hashCode(), 40));
        if (m != null)
            b.setDerniereMesure(m);
        responseObserver.onNext(b.build());
        responseObserver.onCompleted();
    }

    @Override
    public void simulerCrise(CapteurRequest req, StreamObserver<Resume> responseObserver) {
        crisesDemandees.add(req.getPatientId());
        responseObserver.onNext(Resume.newBuilder().build());
        responseObserver.onCompleted();
    }

    @Override
    public void simulerDegradation(CapteurRequest req, StreamObserver<Resume> responseObserver) {
        degradationsDemandees.add(req.getPatientId());
        responseObserver.onNext(Resume.newBuilder().build());
        responseObserver.onCompleted();
    }

    // ---- Seuils critiques ----
    private boolean detecterSeuil(Mesure m) {
        String type = null, valeur = null;
        if (m.getChute()) {
            type = "CHUTE";
            valeur = "chute détectée";
        } else if (m.getSpo2() < SPO2_MIN) {
            type = "DETRESSE_RESPIRATOIRE";
            valeur = "SpO2=" + m.getSpo2() + "%";
        } else if (m.getFrequenceCardiaque() > FC_MAX || m.getFrequenceCardiaque() < FC_MIN) {
            type = "CRISE_CARDIAQUE";
            valeur = "FC=" + m.getFrequenceCardiaque() + " bpm";
        }
        if (type == null)
            return false;
        if (!cooldownOk(m.getPatientId() + type))
            return false;

        long now = System.currentTimeMillis();
        String id = UUID.randomUUID().toString();
        // 1) le broker : l'orchestrateur ET le service de notification s'y abonnent
        publisher.publier("alert.critical", EventPublisher.json("id", id, "patientId", m.getPatientId(),
                "type", type, "gravite", "CRITIQUE", "valeur", valeur, "timestamp", String.valueOf(now)));
        // 2) les abonnés gRPC directs (mode ALERT_TRANSPORT=grpc)
        Alerte a = Alerte.newBuilder().setId(id).setPatientId(m.getPatientId()).setType(type)
                .setGravite("CRITIQUE").setValeur(valeur).setTimestamp(now).build();
        for (ServerCallStreamObserver<Alerte> s : abonnes) {
            try {
                synchronized (s) {
                    s.onNext(a);
                }
            } catch (RuntimeException e) {
                abonnes.remove(s);
                System.err.println("Abonné gRPC retiré après échec d'envoi : " + e.getMessage());
            }
        }
        return true;
    }

    // ---- Détection d'anomalie : tendance (régression linéaire sur les dernières
    // mesures) ----
    private void analyserTendance(Mesure m) {
        Deque<Mesure> w = fenetres.computeIfAbsent(m.getPatientId(), k -> new ArrayDeque<>());
        List<Mesure> l;
        synchronized (w) {
            w.addLast(m);
            while (w.size() > FENETRE)
                w.removeFirst();
            if (w.size() < 10)
                return;
            l = new ArrayList<>(w);
        }
        double penteFc = pente(l, Mesure::getFrequenceCardiaque); // bpm par seconde
        double penteSpo2 = pente(l, Mesure::getSpo2); // % par seconde
        int fc = m.getFrequenceCardiaque(), sp = m.getSpo2();

        String valeur = null;
        if (penteFc >= 0.8 && fc >= 95 && fc <= FC_MAX)
            valeur = String.format(Locale.ROOT, "FC en hausse (+%.1f bpm/s), actuellement %d bpm", penteFc, fc);
        else if (penteSpo2 <= -0.15 && sp <= 94 && sp >= SPO2_MIN)
            valeur = String.format(Locale.ROOT, "SpO2 en baisse (%.2f %%/s), actuellement %d%%", penteSpo2, sp);
        if (valeur == null || !cooldownOk(m.getPatientId() + "TENDANCE"))
            return;

        publisher.publier("alert.warning",
                EventPublisher.json("id", UUID.randomUUID().toString(), "patientId", m.getPatientId(),
                        "type", "TENDANCE_ANORMALE", "gravite", "AVERTISSEMENT", "valeur", valeur,
                        "timestamp", String.valueOf(System.currentTimeMillis())));
    }

    /** Pente des moindres carrés avec le temps réel (secondes) comme axe x. */
    static double pente(List<Mesure> mesures, java.util.function.ToDoubleFunction<Mesure> valeur) {
        int n = mesures.size();
        if (n < 2)
            return 0;
        double origine = mesures.get(0).getTimestamp() / 1000.0;
        double sx = 0, sy = 0, sxy = 0, sxx = 0;
        for (Mesure mesure : mesures) {
            double x = mesure.getTimestamp() / 1000.0 - origine;
            double y = valeur.applyAsDouble(mesure);
            sx += x;
            sy += y;
            sxy += x * y;
            sxx += x * x;
        }
        double d = n * sxx - sx * sx;
        return d == 0 ? 0 : (n * sxy - sx * sy) / d;
    }

    private boolean cooldownOk(String cle) {
        long now = System.currentTimeMillis();
        AtomicBoolean autorisee = new AtomicBoolean();
        derniereAlerte.compute(cle, (key, last) -> {
            if (last == null || now - last >= ANTI_SPAM_MS) {
                autorisee.set(true);
                return now;
            }
            return last;
        });
        return autorisee.get();
    }
}
