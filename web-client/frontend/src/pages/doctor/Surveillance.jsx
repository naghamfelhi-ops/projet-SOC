import { useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { Filter, History, Radio, X } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, gql } from "../../api.js";
import { useAsync, usePoll } from "../../hooks.js";
import { Async, Badge, Card, Empty, Field, PageHeader, RiskBadge, Skeleton, fmtDate } from "../../ui.jsx";
import { FhirCard, ProfileCard, ScoreCard, VitalsCard } from "../common/Dossier.jsx";

const LISTE = `query($s:String,$p:String,$r:Risque){ patients(service:$s,pathologie:$p,risque:$r){
  id nom age service pathologie risque scoreRisque{score niveau} } }`;
const DOSSIER = `query($id:ID!,$h:Int){ patient(id:$id){ id nom age service pathologie risque traitement alertes{date type gravite}
  constantes(limit:7){date frequenceCardiaque spo2 temperature} historique(limit:$h){date acte medecin}
  scoreRisque{ score niveau tendanceFc facteurs{ code points detail } } } }`;

/** Classement d'une mesure en direct : critique / à surveiller / normal. */
const etat = e => !e?.connecte ? null : (e.frequenceCardiaque > 130 || e.frequenceCardiaque < 40 || e.spo2 < 90) ? "bad"
  : (e.frequenceCardiaque >= 100 || e.spo2 <= 94) ? "warn" : "ok";

export default function Surveillance() {
  const { t } = useApp();
  const [params, setParams] = useSearchParams();
  const [f, setF] = useState({ s: "", p: "", r: "" }), [applied, setApplied] = useState(f);
  const sel = params.get("id");
  const st = useAsync(() => gql(LISTE, { s: applied.s || null, p: applied.p || null, r: applied.r || null }), [applied]);
  const [live, setLive] = useState({});

  // Constantes en direct (gRPC) de tous les patients affichés
  usePoll(async () => {
    const l = st.data?.patients;
    if (!l) return;
    const r = await Promise.allSettled(l.map(p => api("/orchestrateur/capteur/" + p.id)));
    const m = {};
    l.forEach((p, i) => { if (r[i].status === "fulfilled") m[p.id] = r[i].value; });
    setLive(m);
  }, 4000);

  const services = ["Cardiologie", "Pneumologie", "Endocrinologie", "Médecine générale", "Dermatologie", "Chirurgie", "Neurologie"];
  const reset = () => { const z = { s: "", p: "", r: "" }; setF(z); setApplied(z); };

  return (
    <>
      <PageHeader title={t("surveillance")} subtitle={t("survSub")}>
        <Badge tone="ok"><Radio size={14} aria-hidden="true" /> gRPC · {t("live")}</Badge>
      </PageHeader>
      <Card title={t("filters")} icon={Filter}>
        <form className="form-row" onSubmit={e => { e.preventDefault(); setApplied(f); }}>
          <Field label={t("service")} id="fs">
            <select id="fs" value={f.s} onChange={e => setF({ ...f, s: e.target.value })}>
              <option value="">{t("all")}</option>{services.map(s => <option key={s}>{s}</option>)}
            </select>
          </Field>
          <Field label={t("pathology")} id="fp"><input id="fp" value={f.p} onChange={e => setF({ ...f, p: e.target.value })} placeholder={t("pathoPh")} /></Field>
          <Field label={t("risk")} id="fr">
            <select id="fr" value={f.r} onChange={e => setF({ ...f, r: e.target.value })}>
              <option value="">{t("all")}</option>{["ELEVE", "MOYEN", "FAIBLE"].map(r => <option key={r} value={r}>{t("r_" + r)}</option>)}
            </select>
          </Field>
          <button className="primary">{t("search")}</button>
          <button type="button" className="ghost" onClick={reset}>{t("reset")}</button>
        </form>
      </Card>

      <Card title={t("patientsList")}>
        <Async state={st} skeleton={<Skeleton h={44} n={5} />}>
          {d => d.patients.length ? (
            <div className="table-wrap">
              <table>
                <thead><tr><th>{t("patient")}</th><th>{t("service")}</th><th>{t("pathology")}</th><th className="num">{t("fc")}</th><th className="num">SpO2</th><th className="num">{t("temp")}</th><th>{t("status")}</th><th>{t("riskScore")}</th></tr></thead>
                <tbody>
                  {d.patients.map(p => {
                    const e = live[p.id], s = etat(e);
                    return (
                      <tr key={p.id} className={p.id === sel ? "sel" : ""}>
                        <td><button className="link" onClick={() => setParams({ id: p.id })} aria-pressed={p.id === sel}>{p.nom}</button><br /><small className="mut">{p.age} {t("years")}</small></td>
                        <td>{p.service}</td><td>{p.pathologie}</td>
                        <td className="num">{e?.connecte ? e.frequenceCardiaque : "—"}</td>
                        <td className="num">{e?.connecte ? e.spo2 + "%" : "—"}</td>
                        <td className="num">{e?.connecte ? Number(e.temperature).toFixed(1) : "—"}</td>
                        <td>{s ? <Badge tone={s}>{s === "bad" ? t("critical") : s === "warn" ? t("watch") : t("normal")}</Badge> : <small className="mut">{t("disconnected")}</small>}</td>
                        <td><RiskBadge risque={p.scoreRisque.niveau} /> {p.scoreRisque.score}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          ) : <Empty>{t("noMatch")}</Empty>}
        </Async>
        <p className="mut small">{t("clickRow")}</p>
      </Card>

      {sel && <DossierPatient id={sel} onClose={() => setParams({})} />}
    </>
  );
}

/** Dossier complet en UNE requête GraphQL ; l'historique est agrégé à la demande (h). */
function DossierPatient({ id, onClose }) {
  const { t, lang } = useApp();
  const [h, setH] = useState(3);
  const st = useAsync(() => gql(DOSSIER, { id, h }), [id, h]);
  useEffect(() => { document.getElementById("dossier")?.scrollIntoView({ behavior: "smooth", block: "start" }); }, [id]);
  return (
    <div id="dossier" className="dossier">
      <div className="row between">
        <h2 className="h2">{t("details")}{st.data?.patient && " — " + st.data.patient.nom}</h2>
        <button className="ghost sm" onClick={onClose}><X size={16} aria-hidden="true" />{t("close")}</button>
      </div>
      <Async state={st} skeleton={<Skeleton h={180} n={2} />}>
        {({ patient: d }) => d ? (
          <>
            <div className="grid-2"><ScoreCard s={d.scoreRisque} /><ProfileCard d={d} /></div>
            <VitalsCard constantes={d.constantes} />
            <Card title={t("care")} icon={History} actions={h < 10 && <button className="ghost sm" onClick={() => setH(10)}>{t("loadMore")}</button>}>
              <ul className="timeline">{d.historique.map((x, i) => <li key={i}><span className="tl-time">{fmtDate(x.date, lang)}</span><div><b>{x.acte}</b><p className="mut">{x.medecin}</p></div></li>)}</ul>
            </Card>
            <FhirCard patientId={d.id} />
          </>
        ) : <Empty>{t("none")}</Empty>}
      </Async>
    </div>
  );
}
