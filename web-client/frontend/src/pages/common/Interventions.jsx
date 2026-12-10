import { useEffect, useState } from "react";
import { Ambulance, Radio, ScrollText } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, getToken, gql, wsBase } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Async, Badge, Card, Empty, PageHeader, RiskBadge, Skeleton, StatusBadge, Stepper, fmtDate } from "../../ui.jsx";

const CHAMPS = `id patientId patientNom date type valeur couvertureCnam ambulance etaMinutes statut
  patient { age service pathologie risque traitement alertes{date type} constantes(limit:1){frequenceCardiaque spo2 temperature} scoreRisque{score niveau} }`;

/** Fiches d'intervention en DIRECT : abonnement GraphQL (WebSocket, protocole graphql-transport-ws). */
export default function Interventions() {
  const { t, label, toast, user, lang } = useApp();
  const [fiches, setFiches] = useState([]), [live, setLive] = useState(false), [sel, setSel] = useState(null);
  const [loaded, setLoaded] = useState(false), [err, setErr] = useState(null);

  useEffect(() => {
    gql(`{ fichesIntervention { ${CHAMPS} } }`)
      .then(d => { setFiches(d.fichesIntervention); setSel(s => s ?? d.fichesIntervention[0]?.id ?? null); })
      .catch(setErr).finally(() => setLoaded(true));
  }, []);

  useEffect(() => {
    let ws, stop = false, retry;
    const connect = () => {
      ws = new WebSocket(wsBase() + "/graphql-ws?token=" + encodeURIComponent(getToken()), "graphql-transport-ws");
      ws.onopen = () => ws.send(JSON.stringify({ type: "connection_init" }));
      ws.onclose = () => { setLive(false); if (!stop) retry = setTimeout(connect, 5000); };   // reconnexion automatique
      ws.onmessage = e => {
        const m = JSON.parse(e.data);
        if (m.type === "connection_ack") {
          ws.send(JSON.stringify({ id: "1", type: "subscribe", payload: { query: `subscription { nouvelleFiche { ${CHAMPS} } }` } }));
          ws.send(JSON.stringify({ id: "2", type: "subscribe", payload: { query: `subscription { ficheMiseAJour { ${CHAMPS} } }` } }));
          setLive(true);
        } else if (m.type === "next" && m.payload.data) {
          const { nouvelleFiche: n, ficheMiseAJour: u } = m.payload.data;
          if (n) { setFiches(a => [n, ...a.filter(x => x.id !== n.id)]); setSel(n.id); toast(`${t("newIntervention")} : ${n.patientNom}`, "bad"); }
          if (u) setFiches(a => a.map(x => (x.id === u.id ? u : x)));
        } else if (m.type === "ping") ws.send(JSON.stringify({ type: "pong" }));
      };
    };
    connect();
    return () => { stop = true; clearTimeout(retry); ws && ws.close(); };
  }, [t, toast]);

  const f = fiches.find(x => x.id === sel) || null;
  const actives = fiches.filter(x => x.statut !== "TERMINEE").length;

  return (
    <>
      <PageHeader title={t("interventions")} subtitle={t("ivSub")}>
        <Badge tone={live ? "ok" : "bad"}><Radio size={14} aria-hidden="true" /> {live ? t("live") : t("offline")}</Badge>
      </PageHeader>
      <div className="grid-2 wide-left">
        <Card title={`${t("interventions")} (${actives} ${t("activeW")})`} icon={Ambulance}>
          {!loaded ? <Skeleton h={48} n={3} /> : err ? <p className="field-error">{err.message}</p> : !fiches.length ? (
            <Empty title={t("noIntervention")}>{t("noInterventionHint")}</Empty>
          ) : (
            <div className="table-wrap">
              <table>
                <thead><tr><th>{t("patient")}</th><th>{t("type")}</th><th>{t("date")}</th><th>CNAM</th><th>{t("ambulance")}</th><th>{t("status")}</th></tr></thead>
                <tbody>
                  {fiches.map(x => (
                    <tr key={x.id} className={x.id === sel ? "sel" : ""}>
                      <td><button className="link" onClick={() => setSel(x.id)} aria-pressed={x.id === sel}>{x.patientNom}</button></td>
                      <td>{label("t_", x.type)}<br /><small className="mut">{x.valeur}</small></td>
                      <td>{fmtDate(x.date.replace("T", " "), lang)}</td>
                      <td>{x.couvertureCnam}</td>
                      <td>{x.ambulance}<br /><small className="mut">{x.etaMinutes} {t("min")}</small></td>
                      <td><StatusBadge statut={x.statut} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>

        <Card title={t("enriched")} tone={f && f.statut !== "TERMINEE" ? "bad" : undefined}>
          {!f ? <Empty>{t("selectIntervention")}</Empty> : (
            <>
              <h3 className="h3">{f.patientNom} <small className="mut">({f.patientId})</small></h3>
              <p><b>{label("t_", f.type)}</b> — {f.valeur}</p>
              <Stepper statut={f.statut} />
              {f.patient && (
                <dl className="facts">
                  <div><dt>{t("age")}</dt><dd>{f.patient.age}</dd></div>
                  <div><dt>{t("service")}</dt><dd>{f.patient.service}</dd></div>
                  <div><dt>{t("pathology")}</dt><dd>{f.patient.pathologie}</dd></div>
                  <div><dt>{t("riskScore")}</dt><dd><RiskBadge risque={f.patient.scoreRisque.niveau} /> {f.patient.scoreRisque.score}/100</dd></div>
                  <div><dt>{t("vitals")}</dt><dd>{f.patient.constantes[0].frequenceCardiaque} bpm · SpO2 {f.patient.constantes[0].spo2}%</dd></div>
                  <div><dt>CNAM</dt><dd>{f.couvertureCnam}</dd></div>
                  <div className="span-2"><dt>{t("treatment")}</dt><dd>{f.patient.traitement.join(", ")}</dd></div>
                </dl>
              )}
            </>
          )}
        </Card>
      </div>
      {user.role === "admin" && <Journal />}
    </>
  );
}

/** Administrateur : journal détaillé de chaque workflow d'orchestration (gRPC → SOAP → REST → GraphQL). */
function Journal() {
  const { t, label, lang } = useApp();
  const st = useAsync(() => api("/orchestrateur/interventions"), [], 5000);
  return (
    <Card title={t("journal")} icon={ScrollText}>
      <Async state={st}>
        {l => l.length ? l.map(iv => (
          <details key={iv.id} className="journal">
            <summary><b>{iv.id}</b> · {iv.patientNom} · {label("t_", iv.type)} · <StatusBadge statut={iv.statut} /> <small className="mut">{fmtDate(iv.date.replace("T", " "), lang)}</small></summary>
            <ol className="log">{iv.steps.map((s, i) => <li key={i}>{s}</li>)}</ol>
          </details>
        )) : <Empty>{t("none")}</Empty>}
      </Async>
    </Card>
  );
}
