package tn.health.rest;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tn.health.rest.Models.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Crée les documents (ordonnance, certificat, feuille de soins), génère leur PDF
 * et les inscrit dans le registre d'authenticité (vérifiable via le QR code).
 */
@Service
public class DocumentService {
    private final Store store;
    private final PdfService pdf;
    @Value("${public.url}") private String publicUrl;
    @Value("${docs.secret}") private String secret;

    public DocumentService(Store store, PdfService pdf) { this.store = store; this.pdf = pdf; }

    @PostConstruct
    void documentsInitiaux() { for (Ordonnance o : store.ordonnances.values()) enregistrerOrdonnance(o); }

    private String nom(String patientId) {
        Patient p = store.patients.get(patientId);
        return p == null ? patientId : p.nom();
    }

    // ---------- Ordonnance ----------
    public DocMeta enregistrerOrdonnance(Ordonnance o) {
        String code = "ORD-" + o.id();
        List<String[]> corps = new ArrayList<>();
        StringBuilder contenu = new StringBuilder();
        for (Prescription p : store.prescriptions) {
            if (p.ordonnanceId() != o.id()) continue;
            String horaires = p.heures().isEmpty() ? "" : " (" + String.join(", ", p.heures()) + ")";
            corps.add(new String[]{p.medicament(), p.posologie() + horaires});
            contenu.append(p.medicament()).append(p.posologie());
        }
        if (!o.note().isBlank()) corps.add(new String[]{"Recommandations", o.note()});
        return inscrire(code, "ordonnance", "Ordonnance médicale", o.patientId(), o.medecin(), o.date(), contenu.toString(),
                List.of(new String[]{"Patient", nom(o.patientId())}, new String[]{"Médecin", o.medecin()}, new String[]{"Date", o.date()}), corps);
    }

    // ---------- Certificat ----------
    public DocMeta enregistrerCertificat(Certificat c) {
        String libelle = switch (c.type()) {
            case "arret_travail" -> "Certificat d'arrêt de travail";
            case "aptitude" -> "Certificat d'aptitude";
            default -> "Certificat de présence en consultation";
        };
        List<String[]> corps = new ArrayList<>();
        corps.add(new String[]{"Objet", libelle});
        if (c.type().equals("arret_travail")) corps.add(new String[]{"Durée", c.jours() + " jour(s)"});
        corps.add(new String[]{"Motif", c.motif() == null || c.motif().isBlank() ? "Non précisé" : c.motif()});
        return inscrire("CERT-" + c.id(), "certificat", libelle, c.patientId(), c.medecin(), c.date(), c.type() + c.jours() + c.motif(),
                List.of(new String[]{"Patient", nom(c.patientId())}, new String[]{"Médecin", c.medecin()}, new String[]{"Date", c.date()}), corps);
    }

    // ---------- Feuille de soins (données certifiées venant du service SOAP) ----------
    public DocMeta enregistrerFeuille(Map<String, Object> f) {
        String numero = String.valueOf(f.get("numero")), pid = String.valueOf(f.get("idPatient"));
        List<String[]> corps = List.of(
                new String[]{"Acte", f.get("codeActe") + " - " + f.get("libelle")},
                new String[]{"Montant", f.get("montant") + " DT"},
                new String[]{"Montant remboursé", f.get("montantRembourse") + " DT"},
                new String[]{"Reste à charge", f.get("resteACharge") + " DT"},
                new String[]{"Certification", "Signature CNAM : " + f.get("signature")});
        String date = String.valueOf(f.get("dateEmission")).replace("T", " ");
        DocMeta m = inscrire(numero, "feuille", "Feuille de soins certifiée", pid, "CNAM (service SOAP)", date, String.valueOf(f.get("signature")),
                List.of(new String[]{"Patient", nom(pid)}, new String[]{"Émetteur", "CNAM (service SOAP)"}, new String[]{"Date", date}), corps);
        return m;
    }

    private DocMeta inscrire(String code, String type, String titre, String patientId, String medecin, String date, String contenu,
                             List<String[]> entete, List<String[]> corps) {
        String empreinte = sha256(secret + "|" + code + "|" + patientId + "|" + date + "|" + contenu);
        DocMeta meta = new DocMeta(code, type, patientId, nom(patientId), medecin, date, titre, empreinte);
        store.documents.put(code, meta);
        store.pdfs.put(code, pdf.generer(titre, code, entete, corps, publicUrl + "/api/verify/" + code));
        return meta;
    }

    private static String sha256(String s) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
