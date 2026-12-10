package tn.health.gateway;

import io.jsonwebtoken.Claims;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Filtre exécuté sur CHAQUE requête :
 *  1. vérifie le JWT (en-tête Authorization, ou paramètre ?token= pour les WebSocket) ;
 *  2. applique les droits par rôle ;
 *  3. empêche un patient d'accéder aux données d'un autre patient ;
 *  4. transmet l'identité aux services (X-User, X-Role, X-Patient-Id, X-Nom).
 */
@Component
public class JwtFilter implements GlobalFilter, Ordered {
    // URL de la forme /api/.../{patientId} : un patient ne peut viser que son propre identifiant
    private static final Pattern CHEMIN_PATIENT = Pattern.compile(
            "^/api/(?:rest/patients|orchestrateur/capteur|orchestrateur/simuler-crise|orchestrateur/simuler-degradation)/([^/]+)$");

    private final JwtService jwt;
    public JwtFilter(JwtService jwt) { this.jwt = jwt; }

    @Override
    public Mono<Void> filter(ServerWebExchange ex, GatewayFilterChain chain) {
        ServerHttpRequest req = ex.getRequest();
        String path = req.getURI().getPath();
        // Publics : pré-requêtes CORS, connexion, vérification des documents par QR code
        if (req.getMethod() == HttpMethod.OPTIONS || path.startsWith("/api/auth/") || path.startsWith("/api/verify/")) return chain.filter(ex);

        String auth = req.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        String token = auth != null && auth.startsWith("Bearer ") ? auth.substring(7) : req.getQueryParams().getFirst("token");
        if (token == null) return refuser(ex, HttpStatus.UNAUTHORIZED);
        Claims c = jwt.lire(token);
        if (c == null) return refuser(ex, HttpStatus.UNAUTHORIZED);

        String role = c.get("role", String.class);
        String user = c.getSubject();
        String pid = String.valueOf(c.get("patientId"));
        String nom = String.valueOf(c.get("nom"));
        if (!autorise(path, req.getMethod(), role)) return refuser(ex, HttpStatus.FORBIDDEN);
        if (role.equals("patient") && !sesDonnees(req, path, pid)) return refuser(ex, HttpStatus.FORBIDDEN);

        // On efface d'abord d'éventuels faux en-têtes envoyés par le client, puis on pose les vrais
        ServerHttpRequest r2 = req.mutate().headers(h -> {
            h.remove("X-User"); h.remove("X-Role"); h.remove("X-Patient-Id"); h.remove("X-Nom");
            h.add("X-User", user); h.add("X-Role", role); h.add("X-Patient-Id", pid); h.add("X-Nom", nom);
        }).build();
        return chain.filter(ex.mutate().request(r2).build());
    }

    // Droits par rôle
    private boolean autorise(String path, HttpMethod methode, String role) {
        boolean medecinOuAdmin = role.equals("doctor") || role.equals("admin");
        if (path.equals("/api/graphql") || path.equals("/api/graphql-ws")) return medecinOuAdmin;   // le patient passe par /orchestrateur/ma-sante
        if (path.startsWith("/api/orchestrateur/interventions") || path.startsWith("/api/orchestrateur/feuille-de-soins")) return medecinOuAdmin;
        if (path.startsWith("/api/orchestrateur/services") || path.startsWith("/api/orchestrateur/stats")) return role.equals("admin");
        if (path.startsWith("/api/assistant") || path.startsWith("/api/orchestrateur/ma-sante")) return role.equals("patient");
        if (path.equals("/api/rest/stats")) return role.equals("admin");
        if (path.equals("/api/rest/appointments/all") || path.equals("/api/rest/appointments/agenda") || path.equals("/api/rest/urgences")) return medecinOuAdmin;
        if (path.equals("/api/rest/documents/feuille")) return false;   // interne : réservé à l'orchestrateur (anti-falsification)
        // internes : secours HTTP entre services quand RabbitMQ est arrêté (jamais appelables depuis le navigateur)
        if (path.equals("/api/notifications/events") || path.equals("/api/orchestrateur/alertes")) return false;
        if (path.equals("/api/notifications/test") || path.equals("/api/notifications/config")) return role.equals("admin");
        if (path.equals("/api/rest/patients")) return medecinOuAdmin;
        if (path.startsWith("/api/rest/slots") && (methode == HttpMethod.POST || methode == HttpMethod.DELETE)) return medecinOuAdmin;
        if (methode == HttpMethod.POST && (path.equals("/api/rest/ordonnances") || path.equals("/api/rest/certificats") || path.equals("/api/rest/chirurgies")))
            return medecinOuAdmin;   // seul un médecin rédige ordonnances, certificats et programme des chirurgies
        return true;   // les autres routes : tout utilisateur authentifié
    }

    // Un patient ne peut viser que son propre identifiant (paramètre ?patientId= / ?patient= ou fin de chemin)
    private boolean sesDonnees(ServerHttpRequest req, String path, String pid) {
        for (String param : new String[]{"patientId", "patient"}) {
            String q = req.getQueryParams().getFirst(param);
            if (q != null && !q.equals(pid)) return false;
        }
        Matcher m = CHEMIN_PATIENT.matcher(path);
        return !m.find() || m.group(1).equals(pid);
    }

    private Mono<Void> refuser(ServerWebExchange ex, HttpStatus status) {
        ex.getResponse().setStatusCode(status);
        return ex.getResponse().setComplete();
    }

    @Override public int getOrder() { return -1; }
}
