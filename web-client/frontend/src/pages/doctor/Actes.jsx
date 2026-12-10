import { useState } from "react";
import { BadgeCheck, Receipt } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, gql } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Card, Field, PageHeader, Skeleton, fmtNum } from "../../ui.jsx";
import { ActeSelect, DroitsPanel, DroitsResult, Historique } from "../common/Cnam.jsx";

// Tarifs conventionnels simulés (DT), proposés par défaut
const TARIFS = { C: 30, CS: 45, ECG: 30, Z: 60, K: 300, AMB: 120 };

/** Actes & facturation : droits CNAM puis émission d'une feuille de soins certifiée (SOAP). */
export default function Actes() {
  const { t, toast } = useApp();
  const pts = useAsync(() => gql("{ patients { id nom } }"), []);
  const [pid, setPid] = useState("P001"), [acte, setActe] = useState("CS"), [montant, setMontant] = useState(45);
  const [droits, setDroits] = useState(null), [feuille, setFeuille] = useState(null), [version, setVersion] = useState(0);
  const [busy, run] = useAction(toast);

  const changerActe = a => { setActe(a); setMontant(TARIFS[a]); setDroits(null); setFeuille(null); };
  const verifier = () => run(async () => setDroits(await api(`/orchestrateur/droits?patientId=${pid}&acte=${acte}`)));
  const emettre = e => {
    e.preventDefault();
    run(async () => {
      const f = await api("/orchestrateur/feuille-de-soins", "POST", { patientId: pid, acte, montant: Number(montant) });
      setFeuille(f); setVersion(v => v + 1);
    }, t("issued"));
  };

  return (
    <>
      <PageHeader title={t("actes")} subtitle={t("actesSub")} />
      <Card title={t("billing")} icon={Receipt}>
        {pts.loading ? <Skeleton h={80} /> : (
          <form className="form-row" onSubmit={emettre}>
            <Field label={t("patient")} id="pp">
              <select id="pp" value={pid} onChange={e => { setPid(e.target.value); setDroits(null); setFeuille(null); }}>
                {(pts.data?.patients || []).map(p => <option key={p.id} value={p.id}>{p.nom} ({p.id})</option>)}
              </select>
            </Field>
            <Field label={t("act")} id="ac"><ActeSelect id="ac" value={acte} onChange={changerActe} /></Field>
            <Field label={t("amount") + " (DT)"} id="mt"><input id="mt" type="number" min="1" step="0.5" value={montant} onChange={e => setMontant(e.target.value)} /></Field>
            <button type="button" className="ghost" disabled={busy} onClick={verifier}>{t("check")}</button>
            <button className="primary" disabled={busy || !(Number(montant) > 0)}>{t("issue")}</button>
          </form>
        )}
        {droits && <DroitsResult d={droits} />}
        {feuille && (
          <div className="result ok" role="status">
            <BadgeCheck aria-hidden="true" />
            <div>
              <b>{t("issued")} : <span className="mono">{feuille.numero}</span></b>
              <p>{feuille.libelle} — {t("amount")} {fmtNum(feuille.montant, 3)} DT · {t("refunded")} {fmtNum(feuille.montantRembourse, 3)} DT · {t("rest")} {fmtNum(feuille.resteACharge, 3)} DT</p>
              <small className="mut mono">SHA-256 : {String(feuille.signature).slice(0, 32)}…</small>
            </div>
          </div>
        )}
      </Card>
      <DroitsPanel patientId={pid} />
      <Historique patientId={pid} version={version} />
    </>
  );
}
