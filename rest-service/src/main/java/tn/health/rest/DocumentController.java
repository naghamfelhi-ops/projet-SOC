package tn.health.rest;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;
import tn.health.rest.Models.*;

import java.time.LocalDate;
import java.util.*;

/**
 * Documents du patient (PDF) : ordonnances et certificats rédigés par le médecin,
 * feuilles de soins exportées depuis le service SOAP, et vérification d'authenticité par QR code.
 */
@RestController
@RequestMapping("/api")
public class DocumentController {
    private final Store s;
    private final DocumentService docs;
    private final Events events;

    public DocumentController(Store s, DocumentService docs, Events events) { this.s = s; this.docs = docs; this.events = events; }

    @Operation(summary = "Documents d'un patient (le médecin voit tous les documents)")
    @GetMapping("/documents")
    public List<DocMeta> liste(@RequestHeader(value = "X-Role", defaultValue = "") String role,
                               @RequestHeader(value = "X-Patient-Id", defaultValue = "") String pid,
                               @RequestParam(required = false) String patientId) {
        String cible = role.equals("patient") ? pid : patientId;
        return s.documents.values().stream()
                .filter(d -> cible == null || cible.isBlank() || d.patientId().equals(cible))
                .sorted(Comparator.comparing(DocMeta::date).reversed()).toList();
    }

    @Operation(summary = "Télécharger le PDF d'un document")
    @GetMapping("/documents/{code}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable String code,
                                      @RequestHeader(value = "X-Role", defaultValue = "") String role,
                                      @RequestHeader(value = "X-Patient-Id", defaultValue = "") String pid) {
        DocMeta d = s.documents.get(code);
        if (d == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document inconnu");
        if (role.equals("patient") && !d.patientId().equals(pid)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Document d'un autre patient");
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + code + ".pdf\"").body(s.pdfs.get(code));
    }

    // ---------- Le médecin rédige une ordonnance : elle est envoyée au patient en PDF ----------
    @Operation(summary = "Rédiger une ordonnance et l'envoyer au patient (PDF)")
    @PostMapping("/ordonnances")
    @ResponseStatus(HttpStatus.CREATED)
    public DocMeta ordonnance(@RequestBody OrdonnanceRequest r, @RequestHeader(value = "X-Nom", defaultValue = "Médecin") String medecin) {
        if (r.lignes() == null || r.lignes().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Au moins un médicament");
        if (!s.patients.containsKey(r.patientId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient inconnu");
        Ordonnance o = s.creerOrdonnance(r.patientId(), medecin, r.note(), r.lignes());
        DocMeta d = docs.enregistrerOrdonnance(o);
        notifier(d);
        return d;
    }

    @Operation(summary = "Rédiger un certificat médical et l'envoyer au patient (PDF)")
    @PostMapping("/certificats")
    @ResponseStatus(HttpStatus.CREATED)
    public DocMeta certificat(@RequestBody CertificatRequest r, @RequestHeader(value = "X-Nom", defaultValue = "Médecin") String medecin) {
        if (!s.patients.containsKey(r.patientId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient inconnu");
        Certificat c = new Certificat(s.nextCertificatId(), r.patientId(), medecin, LocalDate.now().toString(), r.type(), r.jours(), r.motif());
        s.certificats.put(c.id(), c);
        DocMeta d = docs.enregistrerCertificat(c);
        notifier(d);
        return d;
    }

    /** Appelé UNIQUEMENT par l'orchestrateur (bloqué par la Gateway) : feuille de soins SOAP -> PDF + registre. */
    @PostMapping("/documents/feuille")
    public ResponseEntity<byte[]> feuille(@RequestBody Map<String, Object> f) {
        DocMeta d = docs.enregistrerFeuille(f);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + d.code() + ".pdf\"").body(s.pdfs.get(d.code()));
    }

    // ---------- Vérification publique (QR code) ----------
    @GetMapping(value = "/verify/{code}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> verifier(@PathVariable String code) {
        DocMeta d = s.documents.get(code);
        if (d == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(page("#dc2626", "Document inconnu ou falsifié",
                "Aucun document enregistré sous la référence " + HtmlUtils.htmlEscape(code) + "."));
        String corps = "<table>" + ligne("Référence", d.code()) + ligne("Type", d.titre()) + ligne("Patient", d.patientNom())
                + ligne("Émis par", d.medecin()) + ligne("Date", d.date()) + ligne("Empreinte", d.empreinte().substring(0, 24) + "...") + "</table>";
        return ResponseEntity.ok(page("#16a34a", "Document authentique", corps));
    }

    private static String ligne(String a, String b) { return "<tr><td><b>" + a + "</b></td><td>" + HtmlUtils.htmlEscape(b) + "</td></tr>"; }
    private static String page(String couleur, String titre, String corps) {
        return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Vérification</title>"
                + "<style>body{font-family:sans-serif;max-width:520px;margin:40px auto;padding:0 16px}h1{color:" + couleur + "}td{padding:6px 12px 6px 0}</style></head>"
                + "<body><h1>" + titre + "</h1>" + corps + "<p><small>Smart Healthcare - registre d'authenticité</small></p></body></html>";
    }

    private void notifier(DocMeta d) {
        events.publier("document.sent", Map.of("patientId", d.patientId(), "patientNom", d.patientNom(),
                "medecin", d.medecin(), "titre", d.titre(), "code", d.code()));
    }
}
