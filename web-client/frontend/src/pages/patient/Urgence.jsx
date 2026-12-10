import { useEffect, useRef, useState } from "react";
import L from "leaflet";
import { MapPin, PhoneCall, Siren, Timer } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAction, usePoll } from "../../hooks.js";
import { Badge, Card, Modal, PageHeader, StatusBadge, Stepper } from "../../ui.jsx";

// Icônes de la carte (SVG inline : pas d'image externe à charger)
const pin = (color, letter) => L.divIcon({
  className: "map-pin",
  html: `<span style="background:${color}">${letter}</span>`,
  iconSize: [34, 34], iconAnchor: [17, 17], popupAnchor: [0, -18]
});

/** Urgence : bouton SOS (workflow complet) + suivi de l'ambulance sur une carte OpenStreetMap. */
export default function Urgence() {
  const { t, user, toast, label } = useApp();
  const [iv, setIv] = useState(null), [u, setU] = useState(null), [ask, setAsk] = useState(false);
  const [busy, run] = useAction(toast);
  const mapEl = useRef(null), map = useRef(null), layers = useRef({});

  // Intervention en cours (déclenchée par le SOS ou par une alerte du capteur)
  usePoll(async () => {
    try {
      const c = await api("/orchestrateur/capteur/" + user.patientId);
      const d = c.derniereIntervention;
      if (d && Date.now() - d.timestamp < 30 * 60 * 1000) setIv(d);
    } catch { /* gRPC indisponible : la carte reste utilisable */ }
  }, 3000);
  usePoll(async () => {
    if (!iv?.urgenceId) return;
    try { setU(await api("/rest/urgences/" + iv.urgenceId)); } catch { /* réessaie */ }
  }, 2000);

  // Carte : créée une fois, centrée sur le domicile du patient
  useEffect(() => {
    let alive = true;
    api("/rest/patients/" + user.patientId).then(p => {
      if (!alive || map.current) return;
      map.current = L.map(mapEl.current, { scrollWheelZoom: false }).setView([p.lat, p.lng], 13);
      L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", { attribution: "© OpenStreetMap", maxZoom: 19 }).addTo(map.current);
      layers.current.home = L.marker([p.lat, p.lng], { icon: pin("#0b6b63", "P") }).addTo(map.current).bindPopup(t("home2") + " — " + p.adresse);
    }).catch(() => {});
    return () => { alive = false; map.current?.stop(); map.current?.remove(); map.current = null; };
  }, [user.patientId, t]);

  // Position de l'ambulance mise à jour toutes les 2 s
  useEffect(() => {
    if (!u || !map.current) return;
    const l = layers.current, A = [u.currentLat, u.currentLng], P = [u.patientLat, u.patientLng];
    if (!l.amb) {
      l.amb = L.marker(A, { icon: pin("#b42318", "A") }).addTo(map.current).bindPopup(u.ambulance);
      l.line = L.polyline([A, P], { color: "#b42318", dashArray: "6 8", weight: 4 }).addTo(map.current);
      map.current.fitBounds(L.latLngBounds([A, P]).pad(0.3), { animate: false });
    } else { l.amb.setLatLng(A); l.line.setLatLngs([A, P]); }
  }, [u]);

  const sos = () => run(async () => {
    setAsk(false);
    const r = await api("/orchestrateur/urgence", "POST", { patientId: user.patientId });
    setIv(r);
  }, t("sosSent"));

  const eta = u ? (u.statut === "ARRIVEE" ? t("arrived") : `${Math.floor(u.etaSeconds / 60)} ${t("min")} ${u.etaSeconds % 60} ${t("sec")}`) : null;

  return (
    <>
      <PageHeader title={t("urgence")} subtitle={t("urgenceSub")} />
      <div className="grid-2 wide-right">
        <Card tone="bad">
          <div className="sos-box">
            <button className="sos-btn" onClick={() => setAsk(true)} disabled={busy} aria-describedby="sos-hint">
              <Siren size={44} aria-hidden="true" /><span>SOS</span>
            </button>
            <p id="sos-hint" className="mut">{t("sosHint")}</p>
            <a className="btn ghost" href="tel:190"><PhoneCall size={18} aria-hidden="true" />{t("callSamu")} 190</a>
          </div>
          {iv && (
            <div className="iv-box" aria-live="polite">
              <div className="row between"><b>{label("t_", iv.type)}</b><StatusBadge statut={iv.statut} /></div>
              <Stepper statut={iv.statut} />
              <h3 className="h3">{t("steps")}</h3>
              <ol className="log">{iv.steps.map((s, i) => <li key={i}>{s}</li>)}</ol>
            </div>
          )}
        </Card>
        <Card title={t("trackAmbulance")} icon={MapPin}
              actions={u && <Badge tone={u.statut === "ARRIVEE" ? "ok" : "warn"}><Timer size={14} aria-hidden="true" /> {eta}</Badge>}>
          <div ref={mapEl} className="map" role="region" aria-label={t("mapLabel")} />
          <p className="mut small" aria-live="polite">
            {u ? `${u.ambulance} — ${u.statut === "ARRIVEE" ? t("arrived") : t("eta") + " " + eta}` : t("noAmbulance")}
          </p>
          <div className="legend"><span><i className="dot-p" />{t("home2")}</span><span><i className="dot-a" />{t("ambulance")}</span></div>
        </Card>
      </div>

      <Modal open={ask} onClose={() => setAsk(false)} title={t("sosConfirmTitle")}
             actions={<><button className="ghost" onClick={() => setAsk(false)}>{t("back")}</button>
               <button className="danger" onClick={sos} disabled={busy}><Siren size={18} aria-hidden="true" />{t("sosConfirm")}</button></>}>
        <p>{t("sosConfirmText")}</p>
      </Modal>
    </>
  );
}
