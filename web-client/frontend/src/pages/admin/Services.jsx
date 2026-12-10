import { useState } from "react";
import { FlaskConical, Mail, MessageSquare, RefreshCw, Send, Server } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, gql } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Badge, Card, Field, PageHeader, SendBadge, Skeleton } from "../../ui.jsx";
import { PROTOCOLES } from "./Dashboard.jsx";

const DOCS = {
  SOAP: ["WSDL", "http://localhost:8081/soap/cnam?wsdl"],
  REST: ["OpenAPI / Swagger", "http://localhost:8082/swagger-ui.html"],
  GraphQL: ["GraphiQL (SDL)", "http://localhost:8083/graphiql"],
  gRPC: [".proto", null]
};

export default function Services() {
  const { t, toast } = useApp();
  const services = useAsync(() => api("/orchestrateur/services"), [], 8000);
  const config = useAsync(() => api("/notifications/config"), []);
  const pts = useAsync(() => gql("{ patients { id nom } }"), []);
  const [msg, setMsg] = useState(""), [resultat, setResultat] = useState(null), [pid, setPid] = useState("P001");
  const [busy, run] = useAction(toast);

  const tester = e => {
    e.preventDefault();
    run(async () => {
      const r = await api("/notifications/test", "POST", { message: msg });
      setResultat(r);
      // Le statut final (ENVOYE / ECHEC) arrive quelques secondes plus tard : on relit la boîte
      setTimeout(async () => {
        const l = await api("/notifications?max=20");
        setResultat(r.map(x => l.find(y => y.id === x.id) || x));
      }, 6000);
    }, t("testSent"));
  };

  return (
    <>
      <PageHeader title={t("services")} subtitle={t("servicesSub")}>
        <button className="ghost" onClick={() => services.reload()}><RefreshCw size={18} aria-hidden="true" />{t("refresh")}</button>
      </PageHeader>

      <Card title={t("servicesState")} icon={Server}>
        <Async state={services} skeleton={<Skeleton h={44} n={4} />}>
          {d => (
            <div className="table-wrap">
              <table>
                <thead><tr><th>{t("service")}</th><th>{t("tech")}</th><th>{t("status")}</th><th>{t("docTech")}</th></tr></thead>
                <tbody>{Object.entries(d).map(([k, v]) => (
                  <tr key={k}>
                    <td><span className={"led " + (v === "UP" ? "ok" : "bad")} aria-hidden="true" /> <b>{k}</b></td>
                    <td>{PROTOCOLES[k]}</td>
                    <td><Badge tone={v === "UP" ? "ok" : "bad"}>{v === "UP" ? t("up") : t("down")}</Badge></td>
                    <td>{DOCS[k][1] ? <a href={DOCS[k][1]} target="_blank" rel="noreferrer">{DOCS[k][0]}<span className="sr-only"> ({t("newTab")})</span></a> : <span className="mono">grpc-contract/…/telemetrie.proto</span>}</td>
                  </tr>))}
                  <tr><td><span className="led ok" aria-hidden="true" /> <b>API Gateway</b></td><td>Spring Cloud Gateway · :8080</td><td><Badge tone="ok">{t("up")}</Badge></td><td>JWT · CORS · {t("routes")}</td></tr>
                </tbody>
              </table>
            </div>
          )}
        </Async>
      </Card>

      <div className="grid-2">
        <Card title={t("notifChannels")} icon={Send}>
          <Async state={config} skeleton={<Skeleton h={80} />}>
            {c => (
              <>
                <ul className="list">
                  <li className="list-item"><MessageSquare aria-hidden="true" /><div className="grow"><b>SMS</b><small className="mut">{t("provider")} : {c.sms.fournisseur} · {c.sms.destinataire}</small></div>
                    <Badge tone={c.sms.actif ? "ok" : "warn"}>{c.sms.actif ? t("realSend") : t("simulated")}</Badge></li>
                  <li className="list-item"><Mail aria-hidden="true" /><div className="grow"><b>E-mail</b><small className="mut">SMTP · {c.email.destinataire}</small></div>
                    <Badge tone={c.email.actif ? "ok" : "warn"}>{c.email.actif ? t("realSend") : t("simulated")}</Badge></li>
                </ul>
                {(!c.sms.actif || !c.email.actif) && <p className="mut small">{t("configHint")}</p>}
              </>
            )}
          </Async>
          <form onSubmit={tester}>
            <Field label={t("testMessage")} id="tm" hint={t("testHint")}>
              <textarea id="tm" rows={2} value={msg} onChange={e => setMsg(e.target.value)} placeholder={t("testPh")} maxLength={280} aria-describedby="tm-hint" />
            </Field>
            <button className="primary" disabled={busy}><Send size={18} aria-hidden="true" />{t("sendTest")}</button>
          </form>
          {resultat && (
            <ul className="list compact" aria-live="polite">{resultat.map(n => (
              <li key={n.id} className="list-item"><div className="grow"><b>{n.canal}</b><small className="mut">{n.detail || "…"}</small></div><SendBadge statut={n.statut} /></li>
            ))}</ul>
          )}
        </Card>

        <Card title={t("demoZone")} icon={FlaskConical}>
          <p className="mut">{t("demoAdminHint")}</p>
          <Field label={t("patient")} id="dp">
            <select id="dp" value={pid} onChange={e => setPid(e.target.value)}>
              {(pts.data?.patients || []).map(p => <option key={p.id} value={p.id}>{p.nom} ({p.id})</option>)}
            </select>
          </Field>
          <div className="row">
            <button className="danger" disabled={busy} onClick={() => run(() => api("/orchestrateur/simuler-crise/" + pid, "POST"), t("crisisAsked"))}>{t("demoCrise")}</button>
            <button className="ghost" disabled={busy} onClick={() => run(() => api("/orchestrateur/simuler-degradation/" + pid, "POST"), t("degradationAsked"))}>{t("degradationDemo")}</button>
          </div>
        </Card>
      </div>
    </>
  );
}
