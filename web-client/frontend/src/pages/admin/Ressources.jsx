import { useEffect, useMemo, useRef, useState } from "react";
import L from "leaflet";
import { Ambulance, CalendarCheck, CalendarPlus, Siren, Stethoscope, Users } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Badge, Card, Empty, Field, PageHeader, Skeleton, fmtDate, fmtNum } from "../../ui.jsx";

/** Carte des ambulances et des domiciles des patients. */
function CarteRessources({ ambulances, patients }) {
  const el = useRef(null);
  useEffect(() => {
    if (!ambulances || !patients) return;
    const m = L.map(el.current, { scrollWheelZoom: false }).setView([36.82, 10.2], 11);
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", { attribution: "© OpenStreetMap" }).addTo(m);
    const icon = (c, l) => L.divIcon({ className: "map-pin", html: `<span style="background:${c}">${l}</span>`, iconSize: [30, 30], iconAnchor: [15, 15] });
    ambulances.forEach(a => L.marker([a.lat, a.lng], { icon: icon("#b42318", "A") }).addTo(m).bindPopup(a.nom));
    patients.forEach(p => L.marker([p.lat, p.lng], { icon: icon("#0b6b63", "P") }).addTo(m).bindPopup(p.nom + " — " + p.adresse));
    return () => { m.stop(); m.remove(); };
  }, [ambulances, patients]);
  return <div ref={el} className="map" role="region" aria-label="Carte des ressources" />;
}

export default function Ressources() {
  const { t, toast, lang } = useApp();
  const [tab, setTab] = useState("amb");
  const amb = useAsync(() => api("/rest/ambulances"), []);
  const pts = useAsync(() => api("/rest/patients"), []);
  const meds = useAsync(() => api("/rest/medecins"), []);
  const rdvs = useAsync(() => api("/rest/appointments/all"), [], 6000);
  const urg = useAsync(() => api("/rest/urgences"), [], 4000);
  const slots = useAsync(() => api("/rest/slots"), [], 8000);
  const [med, setMed] = useState(""), [date, setDate] = useState("");
  const [busy, run] = useAction(toast);

  const parMedecin = useMemo(() => {
    const m = {};
    (slots.data || []).forEach(s => { m[s.medecin] = (m[s.medecin] || 0) + 1; });
    (rdvs.data || []).forEach(r => { m[r.medecin + "#rdv"] = (m[r.medecin + "#rdv"] || 0) + 1; });
    return m;
  }, [slots.data, rdvs.data]);

  const ouvrir = e => {
    e.preventDefault();
    run(async () => { await api("/rest/slots", "POST", { medecin: med, date }); setDate(""); slots.reload(true); }, t("slotCreated"));
  };

  const TABS = [["amb", t("ambulances"), Ambulance], ["med", t("doctors"), Stethoscope], ["pat", t("pat"), Users], ["rdv", t("allRdv"), CalendarCheck], ["urg", t("urg"), Siren]];

  return (
    <>
      <PageHeader title={t("ressources")} subtitle={t("resSub")} />
      <div className="tabs" role="tablist" aria-label={t("ressources")}>
        {TABS.map(([k, l, Icon]) => (
          <button key={k} role="tab" id={"rt-" + k} aria-selected={tab === k} aria-controls={"rp-" + k} className={tab === k ? "on" : ""} onClick={() => setTab(k)}>
            <Icon size={18} aria-hidden="true" />{l}
          </button>
        ))}
      </div>
      <div role="tabpanel" id={"rp-" + tab} aria-labelledby={"rt-" + tab}>
        {tab === "amb" && (
          <div className="grid-2 wide-right">
            <Card title={t("ambulances")} icon={Ambulance}>
              <Async state={amb} skeleton={<Skeleton h={40} n={4} />}>
                {l => <ul className="list">{l.map(a => <li key={a.id} className="list-item"><div className="grow"><b>{a.nom}</b><small className="mut mono">{fmtNum(a.lat, 4)}, {fmtNum(a.lng, 4)}</small></div><Badge tone="ok">{t("available")}</Badge></li>)}</ul>}
              </Async>
            </Card>
            <Card title={t("map")}><CarteRessources ambulances={amb.data} patients={pts.data} /></Card>
          </div>
        )}
        {tab === "med" && (
          <div className="grid-2 wide-left">
            <Card title={t("doctors")} icon={Stethoscope}>
              <Async state={meds} skeleton={<Skeleton h={40} n={5} />}>
                {l => (
                  <div className="table-wrap"><table>
                    <thead><tr><th>{t("name")}</th><th>{t("specialty")}</th><th className="num">{t("free2")}</th><th className="num">{t("rdvs")}</th></tr></thead>
                    <tbody>{l.map(m => <tr key={m.nom}><td>{m.nom}</td><td>{m.specialite}</td><td className="num">{parMedecin[m.nom] || 0}</td><td className="num">{parMedecin[m.nom + "#rdv"] || 0}</td></tr>)}</tbody>
                  </table></div>
                )}
              </Async>
            </Card>
            <Card title={t("openSlot")} icon={CalendarPlus}>
              <form onSubmit={ouvrir}>
                <Field label={t("doctor")} id="am">
                  <select id="am" value={med} onChange={e => setMed(e.target.value)} required>
                    <option value="">{t("choose")}</option>{(meds.data || []).map(m => <option key={m.nom} value={m.nom}>{m.nom} — {m.specialite}</option>)}
                  </select>
                </Field>
                <Field label={t("newSlotDate")} id="ad"><input id="ad" type="datetime-local" step="900" value={date} onChange={e => setDate(e.target.value)} required /></Field>
                <button className="primary" disabled={busy || !med || !date}>{t("openSlot")}</button>
              </form>
            </Card>
          </div>
        )}
        {tab === "pat" && (
          <Card title={t("pat")} icon={Users}>
            <Async state={pts} skeleton={<Skeleton h={40} n={5} />}>
              {l => (
                <div className="table-wrap"><table>
                  <thead><tr><th>ID</th><th>{t("name")}</th><th>{t("phone")}</th><th>{t("email")}</th><th>{t("address")}</th></tr></thead>
                  <tbody>{l.map(p => <tr key={p.id}><td className="mono">{p.id}</td><td>{p.nom}</td><td>{p.telephone}</td><td>{p.email}</td><td>{p.adresse}</td></tr>)}</tbody>
                </table></div>
              )}
            </Async>
          </Card>
        )}
        {tab === "rdv" && (
          <Card title={t("allRdv")} icon={CalendarCheck}>
            <Async state={rdvs} skeleton={<Skeleton h={40} n={4} />}>
              {l => l.length ? (
                <div className="table-wrap"><table>
                  <thead><tr><th>{t("date")}</th><th>{t("patient")}</th><th>{t("doctor")}</th><th>{t("specialty")}</th></tr></thead>
                  <tbody>{l.map(r => <tr key={r.id}><td>{fmtDate(r.date, lang)}</td><td>{r.patientNom}</td><td>{r.medecin}</td><td>{r.specialite}</td></tr>)}</tbody>
                </table></div>
              ) : <Empty>{t("agendaEmpty")}</Empty>}
            </Async>
          </Card>
        )}
        {tab === "urg" && (
          <Card title={t("urg")} icon={Siren}>
            <Async state={urg} skeleton={<Skeleton h={40} n={3} />}>
              {l => l.length ? (
                <div className="table-wrap"><table>
                  <thead><tr><th>#</th><th>{t("patient")}</th><th>{t("ambulance")}</th><th>{t("status")}</th><th className="num">{t("eta")}</th></tr></thead>
                  <tbody>{[...l].reverse().map(u => (
                    <tr key={u.id}><td className="mono">{u.id}</td><td>{u.patientId}</td><td>{u.ambulance}</td>
                      <td><Badge tone={u.statut === "ARRIVEE" ? "ok" : "warn"}>{u.statut === "ARRIVEE" ? t("arrived") : t("s_EN_ROUTE")}</Badge></td>
                      <td className="num">{u.etaSeconds} {t("sec")}</td></tr>))}
                  </tbody>
                </table></div>
              ) : <Empty>{t("none")}</Empty>}
            </Async>
          </Card>
        )}
      </div>
    </>
  );
}
