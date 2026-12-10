package tn.health.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Connexion : vérifie l'utilisateur et renvoie un JWT.
 * Démo : 10 patients (patient1..patient10 / mot de passe "patient"), 8 médecins (dr.xxx / "doctor"), 1 admin.
 */
@RestController
public class AuthController {
    private record User(String password, String role, String patientId, String nom) {}

    private static final Map<String, User> USERS = new LinkedHashMap<>();
    static {
        String[] patients = {"Ahmed Ben Salah", "Sonia Mahjoub", "Youssef Bouzid", "Leila Trabelsi", "Karim Jebali",
                "Nadia Ferchichi", "Mohamed Khelifi", "Amel Zouari", "Slim Chaouch", "Ines Mejri"};
        for (int i = 0; i < patients.length; i++)
            USERS.put("patient" + (i + 1), new User("patient", "patient", String.format("P%03d", i + 1), patients[i]));
        String[][] medecins = {{"dr.ben", "Dr Ben Ali"}, {"dr.trabelsi", "Dr Trabelsi"}, {"dr.gharbi", "Dr Gharbi"},
                {"dr.mansour", "Dr Mansour"}, {"dr.khelifi", "Dr Khelifi"}, {"dr.jlassi", "Dr Jlassi"},
                {"dr.hamdi", "Dr Hamdi"}, {"dr.sassi", "Dr Sassi"}};
        for (String[] m : medecins) USERS.put(m[0], new User("doctor", "doctor", "", m[1]));   // nom = nom du médecin dans les créneaux
        USERS.put("admin", new User("admin", "admin", "", "Administrateur"));
    }

    private final JwtService jwt;
    public AuthController(JwtService jwt) { this.jwt = jwt; }

    @PostMapping("/api/auth/login")
    public ResponseEntity<Map<String, String>> login(@RequestBody Map<String, String> body) {
        String login = body.getOrDefault("username", "");
        User u = USERS.get(login);
        if (u == null || !u.password().equals(body.get("password")))
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "bad credentials"));
        return ResponseEntity.ok(Map.of("token", jwt.creer(login, u.role(), u.patientId(), u.nom()), "role", u.role(),
                "patientId", u.patientId(), "nom", u.nom(), "username", login));
    }
}
