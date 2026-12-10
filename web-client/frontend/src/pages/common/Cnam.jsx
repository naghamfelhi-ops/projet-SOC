import { useState } from "react";
import { BadgeCheck, CircleX, Download, History, Scale, SearchCheck } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, download } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { ACTES, Async, Badge, Card, Empty, Field, Skeleton, fmtDate, fmtNum } from "../../ui.jsx";

/** Liste déroulante des actes cotés en lettres-clés (nomenclature CNAM simulée). */
export function ActeSelect({ id, value, onChange }) {
  const { t } = useApp();
  return (
    <select id={id} value={value} onChange={e => onChange(e.target.value)}>
      {ACTES.map(a => <option key={a} value={a}>{a} — {t("act_" + a)}</option>)}
    </select>
  );
}

/** Résultat de verifierDroitsCNAM (SOAP). */
export function DroitsResult({ d }) {
  const { t } = useApp();
  const ok = d.droitsOuverts === "true";
  return (
    <div className={"result " + (ok ? "ok" : "bad")} role="status">
      {ok ? <BadgeCheck aria-hidden="true" /> : <CircleX aria-hidden="true" />}
      <div>
        <b>{ok ? t("covered") : t("notCovered")}</b>
        <p>{ok ? `${d.libelle} (${d.codeActe}) — ${t("rate")} ${d.tauxRemboursement}%` : d.message}</p>
        {d.vignetteCnam && <small className="mut">{t("vignette")} : {d.vignetteCnam}</small>}
      </div>
      {ok && <span className="big-rate">{d.tauxRemboursement}%</span>}
    </div>
  );
}

/** Vérification des droits + comparaison des garanties (SOAP via l'orchestrateur). */
export function DroitsPanel({ patientId }) {
  const { t, toast } = useApp();
  const [acte, setActe] = useState("CS"), [a, setA] = useState("C"), [b, setB] = useState("Z");
  const [droits, setDroits] = useState(null), [cmp, setCmp] = useState(null);
  const [busy, run] = useAction(toast);
  return (
    <div className="grid-2">
      <Card title={t("check")} icon={SearchCheck}>
        <form className="form-row" onSubmit={e => { e.preventDefault(); run(async () => setDroits(await api(`/orchestrateur/droits?patientId=${patientId}&acte=${acte}`))); }}>
          <Field label={t("act")} id="acte"><ActeSelect id="acte" value={acte} onChange={v => { setActe(v); setDroits(null); }} /></Field>
          <button className="primary" disabled={busy}>{t("check")}</button>
        </form>
        {droits && <DroitsResult d={droits} />}
      </Card>
      <Card title={t("compare")} icon={Scale}>
        <form className="form-row" onSubmit={e => { e.preventDefault(); run(async () => setCmp(await api(`/orchestrateur/comparer?patientId=${patientId}&a=${a}&b=${b}`))); }}>
          <Field label={t("act") + " A"} id="ca"><ActeSelect id="ca" value={a} onChange={setA} /></Field>
          <Field label={t("act") + " B"} id="cb"><ActeSelect id="cb" value={b} onChange={setB} /></Field>
          <button className="ghost" disabled={busy}>{t("compare")}</button>
        </form>
        {cmp && (
          <div className="compare" role="status">
            {[[cmp.acteA, cmp.tauxA], [cmp.acteB, cmp.tauxB]].map(([ac, tx]) => (
              <div key={ac} className={"cmp-col" + (cmp.meilleureCouverture === ac ? " best" : "")}>
                <span>{ac} — {t("act_" + ac)}</span>
                <div className="bar" aria-hidden="true"><i style={{ width: tx + "%" }} /></div>
                <b>{tx}%</b>
                {cmp.meilleureCouverture === ac && <Badge tone="ok">{t("bestCoverage")}</Badge>}
              </div>
            ))}
          </div>
        )}
      </Card>
    </div>
  );
}

/** Historique certifié (consulterHistorique) + PDF de chaque feuille de soins. */
export function Historique({ patientId, version = 0 }) {
  const { t, toast, lang } = useApp();
  const st = useAsync(() => api("/orchestrateur/historique?patientId=" + patientId), [patientId, version]);
  const [busy, run] = useAction(toast);
  return (
    <Card title={t("history")} icon={History}>
      <Async state={st} skeleton={<Skeleton h={48} n={3} />}>
        {h => h.length ? (
          <div className="table-wrap">
            <table>
              <thead><tr><th>{t("number")}</th><th>{t("act")}</th><th className="num">{t("amount")}</th><th className="num">{t("refunded")}</th><th className="num">{t("rest")}</th><th>{t("date")}</th><th><span className="sr-only">PDF</span></th></tr></thead>
              <tbody>
                {[...h].reverse().map(f => (
                  <tr key={f.numero}>
                    <td className="mono">{f.numero} {f.certifie === "true" && <Badge tone="ok">{t("certified")}</Badge>}</td>
                    <td>{f.codeActe} — {f.libelle}</td>
                    <td className="num">{fmtNum(f.montant, 3)} DT</td>
                    <td className="num">{fmtNum(f.montantRembourse, 3)} DT</td>
                    <td className="num">{fmtNum(f.resteACharge, 3)} DT</td>
                    <td>{fmtDate(f.dateEmission.replace("T", " "), lang)}</td>
                    <td><button className="ghost sm" disabled={busy} onClick={() => run(() => download(`/orchestrateur/feuille-pdf?patientId=${patientId}&numero=${f.numero}`, f.numero + ".pdf"))}>
                      <Download size={16} aria-hidden="true" />PDF</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <Empty>{t("noHistory")}</Empty>}
      </Async>
    </Card>
  );
}
