import { useState } from "react";
import { Activity, Braces, ClipboardList, Copy, Download, Gauge, HeartPulse, Pill, TriangleAlert } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAction } from "../../hooks.js";
import { Badge, Card, Empty, LineChart, RiskBadge, ScoreRing, fmtDate } from "../../ui.jsx";

/** Score de risque explicable : jauge + facteurs (chaque point est justifié). */
export function ScoreCard({ s }) {
  const { t } = useApp();
  return (
    <Card title={t("riskScore")} icon={Gauge}>
      <div className="score-wrap">
        <ScoreRing score={s.score} niveau={s.niveau} />
        <div className="grow">
          <p><RiskBadge risque={s.niveau} /> · {t("trendFc")} : <b>{t("trend_" + s.tendanceFc)}</b></p>
          <ul className="factors">
            {s.facteurs.map(f => (
              <li key={f.code}><span>{t("f_" + f.code)} <small className="mut">({f.detail})</small></span><b>+{f.points}</b></li>
            ))}
          </ul>
          <p className="mut small">{t("scoreExplain")}</p>
        </div>
      </div>
    </Card>
  );
}

/** Courbes + tableau des constantes vitales (les données arrivent du plus récent au plus ancien). */
export function VitalsCard({ constantes }) {
  const { t, lang } = useApp();
  const [kind, setKind] = useState("fc");
  const asc = [...constantes].reverse();
  const short = d => new Date(d).toLocaleDateString(lang, { day: "2-digit", month: "2-digit" });
  const series = {
    fc: { pts: asc.map(c => ({ x: short(c.date), y: c.frequenceCardiaque })), unit: "bpm", label: t("hr"), color: "var(--bad)", threshold: 100 },
    spo2: { pts: asc.map(c => ({ x: short(c.date), y: c.spo2 })), unit: "%", label: "SpO2", color: "var(--info)", threshold: 94, min: 85, max: 100 },
    temp: { pts: asc.map(c => ({ x: short(c.date), y: Number(c.temperature.toFixed(1)) })), unit: "°C", label: t("temp"), color: "var(--warn)", min: 35, max: 40, threshold: 38 }
  }[kind];
  return (
    <Card title={t("vitals")} icon={HeartPulse}
          actions={<div className="seg" role="group" aria-label={t("vitals")}>
            {[["fc", t("fc")], ["spo2", "SpO2"], ["temp", t("temp")]].map(([k, l]) => (
              <button key={k} className={kind === k ? "on" : ""} aria-pressed={kind === k} onClick={() => setKind(k)}>{l}</button>
            ))}
          </div>}>
      <LineChart points={series.pts} unit={series.unit} label={series.label} color={series.color} min={series.min} max={series.max} threshold={series.threshold} />
      <details>
        <summary>{t("showTable")}</summary>
        <div className="table-wrap">
          <table>
            <thead><tr><th>{t("date")}</th><th className="num">{t("fc")}</th><th className="num">SpO2</th><th className="num">{t("temp")}</th></tr></thead>
            <tbody>{constantes.map(c => (
              <tr key={c.date}><td>{fmtDate(c.date, lang)}</td><td className="num">{c.frequenceCardiaque} bpm</td><td className="num">{c.spo2}%</td><td className="num">{c.temperature.toFixed(1)} °C</td></tr>
            ))}</tbody>
          </table>
        </div>
      </details>
    </Card>
  );
}

/** Profil médical : pathologie, traitement, alertes récentes. */
export function ProfileCard({ d }) {
  const { t, label, lang } = useApp();
  return (
    <Card title={t("medicalProfile")} icon={ClipboardList}>
      <dl className="facts">
        {d.age !== undefined && <div><dt>{t("age")}</dt><dd>{d.age} {t("years")}</dd></div>}
        <div><dt>{t("service")}</dt><dd>{d.service}</dd></div>
        <div><dt>{t("pathology")}</dt><dd>{d.pathologie}</dd></div>
        <div><dt>{t("risk")}</dt><dd><RiskBadge risque={d.risque} /></dd></div>
      </dl>
      <h3 className="h3"><Pill size={18} aria-hidden="true" /> {t("treatment")}</h3>
      <div className="chips static">{d.traitement.map(x => <span key={x} className="chip">{x}</span>)}</div>
      <h3 className="h3"><TriangleAlert size={18} aria-hidden="true" /> {t("alerts")}</h3>
      {d.alertes.length ? (
        <ul className="list">{d.alertes.slice().reverse().map((a, i) => (
          <li key={i} className="list-item"><div><b>{label("t_", a.type)}</b><small className="mut">{fmtDate(a.date.replace("T", " "), lang)}</small></div>
            {a.gravite && <Badge tone="bad">{a.gravite}</Badge>}</li>))}
        </ul>
      ) : <p className="mut">{t("noAlert")}</p>}
    </Card>
  );
}

/** Export FHIR R4 : constantes vitales en ressources Observation (codes LOINC, unités UCUM). */
export function FhirCard({ patientId }) {
  const { t, toast } = useApp();
  const [bundle, setBundle] = useState(null);
  const [busy, run] = useAction(toast);
  const json = bundle && JSON.stringify(bundle, null, 2);
  const save = () => {
    const url = URL.createObjectURL(new Blob([json], { type: "application/fhir+json" }));
    const a = document.createElement("a"); a.href = url; a.download = `fhir-${patientId}.json`; a.click();
    setTimeout(() => URL.revokeObjectURL(url), 5000);
  };
  return (
    <Card title={t("fhirTitle")} icon={Braces}
          actions={<button className="ghost sm" disabled={busy} onClick={() => run(async () => setBundle(await api(`/orchestrateur/fhir/Observation?patient=${patientId}&jours=3`)))}>
            <Activity size={16} aria-hidden="true" />{t("fhir")}</button>}>
      {!bundle ? <p className="mut">{t("fhirHint")}</p> : (
        <>
          <div className="row">
            <Badge tone="info">Bundle FHIR R4 · {bundle.total} Observation</Badge>
            <button className="ghost sm" onClick={() => navigator.clipboard.writeText(json).then(() => toast(t("copied"), "ok"))}><Copy size={16} aria-hidden="true" />{t("copy")}</button>
            <button className="ghost sm" onClick={save}><Download size={16} aria-hidden="true" />JSON</button>
          </div>
          <pre className="code" tabIndex={0} aria-label="FHIR JSON">{json}</pre>
        </>
      )}
    </Card>
  );
}

export function NoData() {
  const { t } = useApp();
  return <Empty>{t("none")}</Empty>;
}
