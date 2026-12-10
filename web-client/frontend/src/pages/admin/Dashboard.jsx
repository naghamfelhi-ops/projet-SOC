import { Link } from "react-router-dom";
import { Ambulance, Bell, CalendarCheck, CalendarDays, Server, Siren, Users } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Async, Badge, Card, Empty, PageHeader, Skeleton, Stat, SendBadge, fmtDate } from "../../ui.jsx";

export const PROTOCOLES = { SOAP: "JAX-WS · :8081", REST: "Spring MVC · :8082", GraphQL: "Spring GraphQL · :8083", gRPC: "grpc-java · :9090" };

export default function AdminDashboard() {
  const { t, label, lang } = useApp();
  const stats = useAsync(() => api("/orchestrateur/stats"), [], 5000);
  const services = useAsync(() => api("/orchestrateur/services"), [], 8000);
  const notifs = useAsync(() => api("/notifications?max=8"), [], 5000);
  const s = stats.data;

  return (
    <>
      <PageHeader title={t("adminDash")} subtitle={t("adminDashSub")} />
      <div className="stats">
        <Stat icon={Users} label={t("pat")} value={s ? s.patients : "…"} />
        <Stat icon={CalendarCheck} label={t("rdvs")} value={s ? s.rendezVous : "…"} />
        <Stat icon={CalendarDays} label={t("free2")} value={s ? s.creneauxLibres : "…"} />
        <Stat icon={Siren} label={t("urg")} value={s ? s.urgences : "…"} tone={s?.urgences ? "warn" : ""} />
        <Stat icon={Ambulance} label={t("interventions")} value={s ? s.interventions : "…"} />
      </div>
      {stats.error && <p className="field-error">{stats.error.message}</p>}

      <div className="grid-2">
        <Card title={t("servicesState")} icon={Server} actions={<Link className="link" to="/services">{t("details2")}</Link>}>
          <Async state={services} skeleton={<Skeleton h={40} n={4} />}>
            {d => (
              <ul className="list">{Object.entries(d).map(([k, v]) => (
                <li key={k} className="list-item">
                  <span className={"led " + (v === "UP" ? "ok" : "bad")} aria-hidden="true" />
                  <div className="grow"><b>{k}</b><small className="mut">{PROTOCOLES[k]}</small></div>
                  <Badge tone={v === "UP" ? "ok" : "bad"}>{v === "UP" ? t("up") : t("down")}</Badge>
                </li>))}
              </ul>
            )}
          </Async>
        </Card>
        <Card title={t("lastNotifs")} icon={Bell} actions={<Link className="link" to="/notifications">{t("seeAll")}</Link>}>
          <Async state={notifs} skeleton={<Skeleton h={40} n={4} />}>
            {l => l.length ? (
              <ul className="list compact">{l.map(n => (
                <li key={n.id} className="list-item">
                  <div className="grow"><b>{n.sujet}</b><small className="mut">{n.canal} · {label("e_", n.evenement.replace(".", "_"))} · {fmtDate(n.date.replace("T", " "), lang)}</small></div>
                  <SendBadge statut={n.statut} />
                </li>))}
              </ul>
            ) : <Empty>{t("noNotif")}</Empty>}
          </Async>
        </Card>
      </div>
    </>
  );
}
