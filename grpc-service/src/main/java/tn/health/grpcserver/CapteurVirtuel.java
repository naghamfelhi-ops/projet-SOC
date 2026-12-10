package tn.health.grpcserver;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import tn.health.grpc.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * CAPTEURS IoT VIRTUELS : un simple script qui joue le rôle des capteurs portés
 * par les 10 patients.
 * Il ouvre UN flux (client streaming) et envoie une mesure par patient chaque
 * seconde.
 * Scénarios de démo : crise immédiate, ou dégradation progressive (détectée
 * avant le seuil critique).
 */
public class CapteurVirtuel implements Runnable {
    static final List<String> PATIENTS = List.of("P001", "P002", "P003", "P004", "P005", "P006", "P007", "P008", "P009",
            "P010");

    private final int port;
    private final TelemetrieServiceImpl service;
    private final Random rnd = new Random();
    private final Map<String, Integer> degradation = new HashMap<>(); // patient -> étape du scénario

    public CapteurVirtuel(int port, TelemetrieServiceImpl service) {
        this.port = port;
        this.service = service;
    }

    @Override
    public void run() {
        try {
            Thread.sleep(1500); // laisse le serveur démarrer
            ManagedChannel channel = ManagedChannelBuilder.forAddress("localhost", port).usePlaintext().build();
            var stub = TelemetrieServiceGrpc.newStub(channel); // stub asynchrone

            StreamObserver<Mesure> flux = stub.envoyerMesures(new StreamObserver<Resume>() {
                @Override
                public void onNext(Resume r) {
                    System.out.println("Capteur : fin d'envoi, " + r.getMesuresRecues() + " mesures");
                }

                @Override
                public void onError(Throwable t) {
                    System.out.println("Capteur : erreur " + t.getMessage());
                }

                @Override
                public void onCompleted() {
                }
            });

            int criseAuto = Integer.parseInt(System.getenv().getOrDefault("SIM_CRISE_INTERVAL", "0")); // secondes, 0 =
                                                                                                       // désactivé
            long tick = 0;
            while (true) {
                for (String id : PATIENTS) {
                    boolean crise = service.crisesDemandees.remove(id)
                            || (criseAuto > 0 && id.equals("P001") && tick > 0 && tick % criseAuto == 0);
                    if (service.degradationsDemandees.remove(id))
                        degradation.put(id, 0);
                    Integer etape = degradation.get(id);
                    if (etape != null) { // le scénario dure 40 secondes
                        etape++;
                        if (etape > 40) {
                            degradation.remove(id);
                            etape = null;
                        } else
                            degradation.put(id, etape);
                    }
                    flux.onNext(mesure(id, crise, etape));
                }
                tick++;
                Thread.sleep(1000);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Valeurs normales (légère variation), crise, ou dégradation progressive (FC +2
    // bpm/s, SpO2 qui baisse)
    private Mesure mesure(String id, boolean crise, Integer etape) {
        Mesure.Builder b = Mesure.newBuilder().setPatientId(id).setTimestamp(System.currentTimeMillis())
                .setTemperature(36.5 + rnd.nextDouble() * 0.8);
        if (crise)
            return b.setFrequenceCardiaque(150).setSpo2(88).build();
        if (etape != null)
            return b.setFrequenceCardiaque(78 + etape * 2).setSpo2((int) Math.max(86, 97 - etape * 0.35)).build();
        return b.setFrequenceCardiaque(68 + rnd.nextInt(12)).setSpo2(96 + rnd.nextInt(3)).build();
    }
}
