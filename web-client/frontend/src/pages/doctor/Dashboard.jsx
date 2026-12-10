import { Link } from "react-router-dom";
import { Ambulance, CalendarDays, Gauge, TriangleAlert, Users, Video } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, gql } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Async, Card, Empty, PageHeader, RiskBadge, Skeleton, Stat, StatusBadge, fmtDate } from "../../ui.jsx";

export default function DoctorDashboard() {
  const { t, user, label, lang } = useApp();
  const pts = useAsync(() => gql("{ patients { id nom age service pathologie risque scoreRisque{score niveau tendanceFc} } fichesIntervention { id patientNom type statut date } }"), [], 10000);
  const agenda = useAsync(() => api("/rest/appointments/agenda"), [], 10000);

  const today = new Date().toISOString().slice(0, 10);
  const patients = pts.data?.patients || [];
  const fiches = pts.data?.fichesIntervention || [];
  const rdvToday = (agenda.data || []).filter(a => a.date.startsWith(today));
  const highRisk = patients.filter(p => p.scoreRisque.niveau === "ELEVE");
  const actives = fiches.filter(f => f.statut !== "TERMINEE");

  return (
    <>
      <PageHeader title={`${t("hello2")}, ${user.nom}`} subtitle={t("docDashSub")} />
      <div className="stats">
        <Stat icon={Users} label={t("pat")} value={pts.data ? patients.length : "…"} />
        <Stat icon={TriangleAlert} label={t("highRisk")} value={pts.data ? highRisk.length : "…"} tone={highRisk.length ? "bad" : "ok"} />
        <Stat icon={CalendarDays} label={t("rdvToday")} value={agenda.data ? rdvToday.length : "…"} hint={agenda.data ? (agenda.data.length + " " + t("total")) : ""} />
        <Stat icon={Ambulance} label={t("activeIv")} value={pts.data ? actives.length : "…"} tone={actives.length ? "warn" : "ok"} />
      </div>

      <div className="grid-2">
        <Card title={t("riskRanking")} icon={Gauge} actions={<Link to="/patients" className="link">{t("seeAll")}</Link>}>
          <Async state={pts} skeleton={<Skeleton h={48} n={4} />}>
            {() => (
              <ul className="list">
                {[...patients].sort((a, b) => b.scoreRisque.score - a.scoreRisque.score).slice(0, 6).map(p => (
                  <li key={p.id} className="list-item">
                    <div className="score-mini" aria-hidden="true"><i style={{ width: p.scoreRisque.score + "%" }} className={p.scoreRisque.niveau} /></div>
                    <div className="grow"><Link to={"/patients?id=" + p.id}><b>{p.nom}</b></Link><small className="mut">{p.pathologie} · {p.age} {t("years")}</small></div>
                    <span className="num">{p.scoreRisque.score}/100</span>
                    <RiskBadge risque={p.scoreRisque.niveau} />
                  </li>
                ))}
              </ul>
            )}
          </Async>
        </Card>

        <Card title={t("agendaNext")} icon={CalendarDays} actions={<Link to="/agenda" className="link">{t("seeAll")}</Link>}>
          <Async state={agenda} skeleton={<Skeleton h={48} n={3} />}>
            {l => l.length ? (
              <ul className="list">{l.slice(0, 6).map(a => (
                <li key={a.id} className="list-item">
                  <div className="grow"><b>{a.patientNom}</b><small className="mut">{fmtDate(a.date, lang)}</small></div>
                  <Link to={"/visio/rdv-" + a.id} className="btn ghost sm"><Video size={16} aria-hidden="true" />{t("visio")}</Link>
                </li>))}
              </ul>
            ) : <Empty title={t("agendaEmpty")}>{t("agendaEmptyDoc")}</Empty>}
          </Async>
        </Card>
      </div>

      <Card title={t("lastIv")} icon={Ambulance} actions={<Link to="/interventions" className="link">{t("seeAll")}</Link>}>
        <Async state={pts} skeleton={<Skeleton h={48} n={2} />}>
          {() => fiches.length ? (
            <ul className="list">{fiches.slice(0, 5).map(f => (
              <li key={f.id} className="list-item">
                <div className="grow"><b>{f.patientNom}</b><small className="mut">{label("t_", f.type)} · {fmtDate(f.date.replace("T", " "), lang)}</small></div>
                <StatusBadge statut={f.statut} />
              </li>))}
            </ul>
          ) : <Empty>{t("noIntervention")}</Empty>}
        </Async>
      </Card>
    </>
  );
}
