package tn.health.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Expose l'adresse de l'API Gateway au navigateur (variable GATEWAY_URL, défaut http://localhost:8080/api). */
@RestController
public class ConfigController {
    @Value("${gateway.url:http://localhost:8080/api}")
    private String gateway;

    @GetMapping(value = "/config.js", produces = "application/javascript")
    public ResponseEntity<String> config() {
        String safe = gateway.replace("\\", "").replace("\"", "");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.valueOf("application/javascript"))
                .body("window.API = \"" + safe + "\";\n");
    }
}
