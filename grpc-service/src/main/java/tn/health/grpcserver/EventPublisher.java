package tn.health.grpcserver;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Publie les événements dans le broker RabbitMQ (échange "topic" health.events).
 * L'envoi se fait dans un thread à part : si le broker est arrêté, la télémétrie n'est jamais bloquée.
 */
public class EventPublisher {
    static final String EXCHANGE = "health.events";
    private static final String NOTIF_URL = System.getenv().getOrDefault("NOTIF_URL", "http://localhost:8085");
    private static final String ORCH_URL = System.getenv().getOrDefault("ORCH_URL", "http://localhost:8084");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "publication-evenements");
        t.setDaemon(true);
        return t;
    });
    private Connection connection;
    private Channel channel;

    public void publier(String cleDeRoutage, String json) {
        executor.submit(() -> envoyer(cleDeRoutage, json));
    }

    private void envoyer(String cle, String json) {
        try {
            if (channel == null || !channel.isOpen()) {
                fermerConnexion();
                connecter();
            }
            AMQP.BasicProperties props = new AMQP.BasicProperties.Builder()
                    .contentType("text/plain").contentEncoding("UTF-8").deliveryMode(2).build();   // 2 = message persistant
            channel.basicPublish(EXCHANGE, cle, props, json.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            System.out.println("RabbitMQ indisponible (" + cle + ") : " + e.getMessage() + " -> secours HTTP");
            fermerConnexion();
            secoursHttp(cle, json);
        }
    }

    /**
     * Secours sans broker : l'événement est remis directement par HTTP
     * au service de notification et, pour une alerte critique, à l'orchestrateur (workflow d'urgence).
     */
    private void secoursHttp(String cle, String json) {
        String corps = "{\"cle\":\"" + cle + "\",\"donnees\":" + json + "}";
        poster(NOTIF_URL + "/api/notifications/events", corps);
        if (cle.equals("alert.critical")) poster(ORCH_URL + "/api/orchestrateur/alertes", json);
    }

    private void poster(String url, String corps) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(corps, StandardCharsets.UTF_8)).build();
            http.send(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception e) {
            System.out.println("Secours HTTP impossible (" + url + ") : " + e.getMessage());
        }
    }

    private void connecter() throws Exception {
        ConnectionFactory f = new ConnectionFactory();
        f.setHost(System.getenv().getOrDefault("RABBIT_HOST", "localhost"));
        f.setPort(5672);
        f.setUsername("guest");
        f.setPassword("guest");
        f.setConnectionTimeout(2000);
        Connection nouvelleConnexion = f.newConnection("grpc-service");
        try {
            Channel nouveauCanal = nouvelleConnexion.createChannel();
            nouveauCanal.exchangeDeclare(EXCHANGE, "topic", true);   // idempotent
            connection = nouvelleConnexion;
            channel = nouveauCanal;
        } catch (Exception e) {
            nouvelleConnexion.close();
            throw e;
        }
    }

    /** JSON minimal : json("cle","valeur","cle2","valeur2") */
    public static String json(String... kv) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (i > 0) sb.append(',');
            ajouterJsonString(sb, kv[i]);
            sb.append(':');
            ajouterJsonString(sb, kv[i + 1]);
        }
        return sb.append('}').toString();
    }

    private static void ajouterJsonString(StringBuilder sb, String value) {
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }

    private void fermerConnexion() {
        try {
            if (channel != null && channel.isOpen()) channel.close();
        } catch (Exception e) {
            System.out.println("Fermeture du canal RabbitMQ impossible : " + e.getMessage());
        } finally {
            channel = null;
        }
        try {
            if (connection != null && connection.isOpen()) connection.close();
        } catch (Exception e) {
            System.out.println("Fermeture de la connexion RabbitMQ impossible : " + e.getMessage());
        } finally {
            connection = null;
        }
    }
}
