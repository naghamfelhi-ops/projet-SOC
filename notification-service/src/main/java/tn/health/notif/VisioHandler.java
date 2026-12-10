package tn.health.notif;

import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serveur de SIGNALISATION pour la téléconsultation (WebRTC).
 * Il ne transporte PAS la vidéo (elle circule directement entre les navigateurs) :
 * il relaie seulement les messages offer / answer / candidate entre les participants d'une même salle.
 */
public class VisioHandler extends TextWebSocketHandler {
    private final Map<String, Set<WebSocketSession>> salles = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession s) throws IOException {
        String room = parametre(s, "room");
        if (room == null) { s.close(CloseStatus.BAD_DATA); return; }
        s.getAttributes().put("room", room);
        Set<WebSocketSession> membres = salles.computeIfAbsent(room, k -> ConcurrentHashMap.newKeySet());
        membres.add(s);
        envoyerAuxAutres(s, "{\"type\":\"peer-joined\"}");   // le participant déjà présent lancera l'offre
    }

    @Override
    protected void handleTextMessage(WebSocketSession s, TextMessage m) throws IOException {
        envoyerAuxAutres(s, m.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession s, CloseStatus status) throws IOException {
        Object room = s.getAttributes().get("room");
        if (room == null) return;
        Set<WebSocketSession> membres = salles.get(room.toString());
        if (membres != null) { membres.remove(s); envoyerAuxAutres(s, "{\"type\":\"peer-left\"}"); if (membres.isEmpty()) salles.remove(room.toString()); }
    }

    private void envoyerAuxAutres(WebSocketSession expediteur, String texte) throws IOException {
        Set<WebSocketSession> membres = salles.get(String.valueOf(expediteur.getAttributes().get("room")));
        if (membres == null) return;
        for (WebSocketSession autre : membres) {
            if (autre.equals(expediteur) || !autre.isOpen()) continue;
            synchronized (autre) { autre.sendMessage(new TextMessage(texte)); }   // une session n'est pas thread-safe
        }
    }

    private static String parametre(WebSocketSession s, String nom) {
        String q = s.getUri() == null ? null : s.getUri().getQuery();
        if (q == null) return null;
        for (String kv : q.split("&")) {
            String[] p = kv.split("=", 2);
            if (p.length == 2 && p[0].equals(nom)) return java.net.URLDecoder.decode(p[1], java.nio.charset.StandardCharsets.UTF_8);
        }
        return null;
    }
}
