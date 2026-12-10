package tn.health.orch;

import java.util.ArrayList;
import java.util.List;

/**
 * Résultat du workflow d'urgence (fiche d'intervention + journal des étapes).
 */
public record Intervention(String id, String patientId, String patientNom, String type, String valeur,
        String droits, String urgenceId, String ambulance, int etaMinutes, String statut,
        List<String> steps, String date, long timestamp) {

    /**
     * Copie de l'intervention avec un nouveau statut et une étape ajoutée au
     * journal.
     */
    public Intervention withStatut(String s, String etape) {
        List<String> st = new ArrayList<>(steps);
        st.add(etape);
        return new Intervention(id, patientId, patientNom, type, valeur, droits, urgenceId,
                ambulance, etaMinutes, s, st, date, timestamp);
    }
}
