import { useState } from "react";
import { Link } from "react-router-dom";
import { Battery, Bell, CalendarDays, FlaskConical, HeartPulse, Pill, Siren, Thermometer, TriangleAlert, Wind, Wifi, WifiOff } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAction, useAsync, usePoll } from "../../hooks.js";
import { Async, Card, Empty, ErrorState, PageHeader, Skeleton, Stat, StatusBadge, Stepper, fmtDate } from "../../ui.jsx";
import { NotifItem } from "../common/Notifications.jsx";

export default function Home() {
  const { user, t, label, toast, lang } = useApp();
  const pid = user.patientId;
  const [c, setC] = useState(null), [err, setErr] = useState(null);
  const [busy, run] = useAction(toast);

  usePoll(async () => {
    try { setC(await api("/orchestrateur/capteur/" + pid)); setErr(null); } catch (e) { setErr(e); }
  }, 3000);
  const notifs = useAsync(() => api("/notifications?max=5"), [], 5000);
  const rdvs = useAsync(() => api("/rest/appointments?patientId=" + pid), []);
  const rappels = useAsync(() => api("/rest/rappels?patientId=" + pid), []);

  const iv = c?.derniereIntervention;
  const actif = iv && iv.statut !== "TERMINEE" && Date.now() - iv.timestamp < 15 * 60 * 1000;
  const warn = (notifs.data || []).find(n => n.evenement === "alert.warning" && Date.now() - n.ts < 3 * 60 * 1000);
  const crit = c && c.connecte && (c.frequenceCardiaque > 130 || c.frequenceCardiaque < 40 || c.spo2 < 90);
  const hour = new Date().getHours();
  const hello = hour < 12 ? t("goodMorning") : hour < 18 ? t("goodAfternoon") : t("goodEvening");

  return (
    <>
      <PageHeader title={`${hello}, ${user.nom.split(" ")[0]}`} subtitle={t("homeSub")}>
        <Link to="/urgence" className="btn danger"><Siren size={18} aria-hidden="true" />{t("sos")}</Link>
      </PageHeader>

      {actif && (
        <Card tone="bad" title={t("alertBanner")} icon={Siren} actions={<StatusBadge statut={iv.statut} />}>
          <p><b>{label("t_", iv.type)}</b> — {iv.valeur} · {t("ambulance")} : {iv.ambulance} ({iv.etaMinutes} {t("min")})</p>
          <Stepper statut={iv.statut} />
          <Link className="btn primary" to="/urgence">{t("trackAmbulance")}</Link>
        </Card>
      )}
      {warn && !actif && (
        <div className="banner warn" role="alert"><TriangleAlert aria-hidden="true" /><div><b>{t("warningBanner")}</b><p>{warn.message}</p></div></div>
      )}

      <Card title={t("sensor")} icon={HeartPulse}
            actions={c && <span className={"pill " + (c.connecte ? "ok" : "bad")}>{c.connecte ? <Wifi size={14} aria-hidden="true" /> : <WifiOff size={14} aria-hidden="true" />}{c.connecte ? t("connected") : t("disconnected")}</span>}>
        {err && !c ? <ErrorState error={err} /> : !c ? <Skeleton h={92} /> : (
          <div className="stats" aria-live="polite">
            <Stat icon={HeartPulse} label={t("hr")} value={c.frequenceCardiaque} unit="bpm" tone={c.frequenceCardiaque > 130 || c.frequenceCardiaque < 40 ? "bad" : c.frequenceCardiaque > 100 ? "warn" : "ok"} />
            <Stat icon={Wind} label="SpO2" value={c.spo2} unit="%" tone={c.spo2 < 90 ? "bad" : c.spo2 <= 94 ? "warn" : "ok"} />
            <Stat icon={Thermometer} label={t("temp")} value={Number(c.temperature).toFixed(1)} unit="°C" tone={c.temperature >= 38 ? "warn" : ""} />
            <Stat icon={Battery} label={t("battery")} value={c.batterie} unit="%" tone={c.batterie < 20 ? "warn" : ""} />
          </div>
        )}
        {crit && <p className="field-error" role="alert">{t("criticalNow")}</p>}
      </Card>

      <div className="grid-2">
        <Card title={t("nextRdv")} icon={CalendarDays} actions={<Link to="/rendez-vous" className="link">{t("seeAll")}</Link>}>
          <Async state={rdvs} skeleton={<Skeleton h={60} />}>
            {l => l.length ? (
              <ul className="list">{l.slice(0, 3).map(a => (
                <li key={a.id} className="list-item">
                  <div><b>{a.medecin}</b><small className="mut">{a.specialite} · {fmtDate(a.date, lang)}</small></div>
                  <Link className="btn ghost sm" to={"/visio/rdv-" + a.id}>{t("visio")}</Link>
                </li>))}
              </ul>
            ) : <Empty title={t("agendaEmpty")}><Link to="/rendez-vous">{t("bookFirst")}</Link></Empty>}
          </Async>
        </Card>

        <Card title={t("todayMeds")} icon={Pill} actions={<Link to="/rappels" className="link">{t("seeAll")}</Link>}>
          <Async state={rappels} skeleton={<Skeleton h={60} />}>
            {l => {
              const meds = l.filter(r => r.type === "med").sort((a, b) => a.heure.localeCompare(b.heure));
              const now = new Date().toTimeString().slice(0, 5);
              return meds.length ? (
                <ul className="list">{meds.map((r, i) => (
                  <li key={i} className={"list-item" + (r.heure < now ? " past" : "")}>
                    <div><b>{r.heure}</b><small className="mut">{r.texte}</small></div>
                    {r.heure < now ? <small className="mut">{t("passed")}</small> : <small>{t("upcomingW")}</small>}
                  </li>))}
                </ul>
              ) : <Empty>{t("noMeds")}</Empty>;
            }}
          </Async>
        </Card>
      </div>

      <Card title={t("lastNotifs")} icon={Bell} actions={<Link to="/notifications" className="link">{t("seeAll")}</Link>}>
        <Async state={notifs} skeleton={<Skeleton h={60} n={2} />}>
          {l => l.length ? <ul className="notif-list">{l.map(n => <NotifItem key={n.id} n={n} compact />)}</ul>
            : <Empty title={t("noNotif")}>{t("noNotifHint")}</Empty>}
        </Async>
      </Card>

      <Card title={t("demoZone")} icon={FlaskConical} className="muted-card">
        <p className="mut">{t("demoZoneHint")}</p>
        <div className="row">
          <button className="ghost" disabled={busy} onClick={() => run(() => api("/orchestrateur/simuler-crise/" + pid, "POST"), t("crisisAsked"))}>{t("demoCrise")}</button>
          <button className="ghost" disabled={busy} onClick={() => run(() => api("/orchestrateur/simuler-degradation/" + pid, "POST"), t("degradationAsked"))}>{t("degradationDemo")}</button>
        </div>
      </Card>
    </>
  );
}
