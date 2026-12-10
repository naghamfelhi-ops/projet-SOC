import { useState } from "react";
import { Download, FileBadge, FilePenLine, Pill, Plus, Scissors, Send, Trash2 } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, download, gql } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Card, Empty, Field, PageHeader, Skeleton, fmtDate } from "../../ui.jsx";

const HEURE = /^\d{2}:\d{2}$/;
const ligneVide = () => ({ medicament: "", posologie: "", heures: "" });

/** Sélecteur de patient partagé par les 3 formulaires. */
function PatientSelect({ id, value, onChange, patients }) {
  const { t } = useApp();
  return (
    <Field label={t("patient") + " *"} id={id}>
      <select id={id} value={value} onChange={e => onChange(e.target.value)} required>
        <option value="">{t("choose")}</option>
        {patients.map(p => <option key={p.id} value={p.id}>{p.nom} ({p.id})</option>)}
      </select>
    </Field>
  );
}

export default function Redaction() {
  const { t, toast, lang } = useApp();
  const [tab, setTab] = useState("ord");
  const pts = useAsync(() => gql("{ patients { id nom } }"), []);
  const docs = useAsync(() => api("/rest/documents"), []);
  const [busy, run] = useAction(toast);
  const patients = pts.data?.patients || [];

  // ---- ordonnance
  const [op, setOp] = useState(""), [lignes, setLignes] = useState([ligneVide()]), [note, setNote] = useState("");
  const setL = (i, k, v) => setLignes(l => l.map((x, j) => (j === i ? { ...x, [k]: v } : x)));
  const lignesOk = lignes.filter(l => l.medicament.trim());
  const heuresInvalides = lignes.some(l => l.heures.trim() && l.heures.split(",").some(h => !HEURE.test(h.trim())));
  const envoyerOrd = e => {
    e.preventDefault();
    if (!op || !lignesOk.length || heuresInvalides) return toast(t("formIncomplete"), "bad");
    run(async () => {
      await api("/rest/ordonnances", "POST", {
        patientId: op, note,
        lignes: lignesOk.map(l => ({ medicament: l.medicament.trim(), posologie: l.posologie.trim(), heures: l.heures.split(",").map(h => h.trim()).filter(h => HEURE.test(h)) }))
      });
      setLignes([ligneVide()]); setNote(""); docs.reload(true);
    }, t("sent"));
  };

  // ---- certificat
  const [cp, setCp] = useState(""), [ct, setCt] = useState("arret_travail"), [cj, setCj] = useState(3), [cm, setCm] = useState("");
  const envoyerCert = e => {
    e.preventDefault();
    if (!cp) return toast(t("formIncomplete"), "bad");
    run(async () => { await api("/rest/certificats", "POST", { patientId: cp, type: ct, jours: Number(cj), motif: cm }); setCm(""); docs.reload(true); }, t("sent"));
  };

  // ---- chirurgie
  const [sp, setSp] = useState(""), [sd, setSd] = useState(""), [si, setSi] = useState(""), [sc, setSc] = useState("");
  const programmer = e => {
    e.preventDefault();
    if (!sp || !sd || !si.trim()) return toast(t("formIncomplete"), "bad");
    run(async () => { await api("/rest/chirurgies", "POST", { patientId: sp, date: sd, intitule: si, consignes: sc }); setSi(""); setSc(""); setSd(""); }, t("scheduled"));
  };

  const TABS = [["ord", t("newOrd"), Pill], ["cert", t("newCert"), FileBadge], ["chir", t("newChir"), Scissors]];

  return (
    <>
      <PageHeader title={t("redaction")} subtitle={t("redacSub")} />
      <Card>
        <div className="tabs" role="tablist" aria-label={t("redaction")}>
          {TABS.map(([k, l, Icon]) => (
            <button key={k} role="tab" id={"tab-" + k} aria-selected={tab === k} aria-controls={"panel-" + k} className={tab === k ? "on" : ""} onClick={() => setTab(k)}>
              <Icon size={18} aria-hidden="true" />{l}
            </button>
          ))}
        </div>
        {pts.loading ? <Skeleton h={200} /> : (
          <div role="tabpanel" id={"panel-" + tab} aria-labelledby={"tab-" + tab} className="tabpanel">
            {tab === "ord" && (
              <form onSubmit={envoyerOrd} noValidate>
                <PatientSelect id="op" value={op} onChange={setOp} patients={patients} />
                <fieldset className="lines">
                  <legend>{t("drugs")} *</legend>
                  {lignes.map((l, i) => (
                    <div key={i} className="line">
                      <Field label={t("drug")} id={"m" + i}><input id={"m" + i} value={l.medicament} onChange={e => setL(i, "medicament", e.target.value)} placeholder="Paracétamol 1 g" /></Field>
                      <Field label={t("posology")} id={"p" + i}><input id={"p" + i} value={l.posologie} onChange={e => setL(i, "posologie", e.target.value)} placeholder={t("posoPh")} /></Field>
                      <Field label={t("hours")} id={"h" + i} error={l.heures.trim() && l.heures.split(",").some(h => !HEURE.test(h.trim())) ? t("hoursErr") : ""}>
                        <input id={"h" + i} value={l.heures} onChange={e => setL(i, "heures", e.target.value)} placeholder="08:00, 20:00" />
                      </Field>
                      <button type="button" className="icon-btn danger-ghost" disabled={lignes.length === 1} onClick={() => setLignes(x => x.filter((_, j) => j !== i))} aria-label={t("removeLine") + " " + (i + 1)}>
                        <Trash2 size={18} aria-hidden="true" />
                      </button>
                    </div>
                  ))}
                  <button type="button" className="ghost sm" onClick={() => setLignes(x => [...x, ligneVide()])}><Plus size={16} aria-hidden="true" />{t("addLine")}</button>
                </fieldset>
                <Field label={t("note")} id="on"><textarea id="on" rows={2} value={note} onChange={e => setNote(e.target.value)} /></Field>
                <button className="primary" disabled={busy || !op || !lignesOk.length || heuresInvalides}><Send size={18} aria-hidden="true" />{t("sendPatient")}</button>
              </form>
            )}
            {tab === "cert" && (
              <form onSubmit={envoyerCert} noValidate>
                <PatientSelect id="cp" value={cp} onChange={setCp} patients={patients} />
                <div className="form-grid">
                  <Field label={t("certType")} id="ct">
                    <select id="ct" value={ct} onChange={e => setCt(e.target.value)}>
                      {["arret_travail", "aptitude", "presence"].map(x => <option key={x} value={x}>{t("cert_" + x)}</option>)}
                    </select>
                  </Field>
                  {ct === "arret_travail" && <Field label={t("days")} id="cj"><input id="cj" type="number" min="1" max="90" value={cj} onChange={e => setCj(e.target.value)} /></Field>}
                </div>
                <Field label={t("reason")} id="cm"><textarea id="cm" rows={2} value={cm} onChange={e => setCm(e.target.value)} /></Field>
                <button className="primary" disabled={busy || !cp}><Send size={18} aria-hidden="true" />{t("sendPatient")}</button>
              </form>
            )}
            {tab === "chir" && (
              <form onSubmit={programmer} noValidate>
                <PatientSelect id="sp" value={sp} onChange={setSp} patients={patients} />
                <div className="form-grid">
                  <Field label={t("surgeryTitle") + " *"} id="si"><input id="si" value={si} onChange={e => setSi(e.target.value)} /></Field>
                  <Field label={t("surgeryDate") + " *"} id="sd"><input id="sd" type="datetime-local" value={sd} min={new Date().toISOString().slice(0, 16)} onChange={e => setSd(e.target.value)} /></Field>
                </div>
                <Field label={t("instructions")} id="sc"><textarea id="sc" rows={2} value={sc} onChange={e => setSc(e.target.value)} placeholder={t("instrPh")} /></Field>
                <button className="primary" disabled={busy || !sp || !sd || !si.trim()}><Scissors size={18} aria-hidden="true" />{t("schedule")}</button>
              </form>
            )}
            <p className="mut small">{t("requiredHint")} {t("notifAuto")}</p>
          </div>
        )}
      </Card>

      <Card title={t("sentDocs")} icon={FilePenLine}>
        <Async state={docs} skeleton={<Skeleton h={44} n={3} />}>
          {d => d.length ? (
            <div className="table-wrap">
              <table>
                <thead><tr><th>{t("type")}</th><th>{t("patient")}</th><th>{t("doctor")}</th><th>{t("date")}</th><th><span className="sr-only">PDF</span></th></tr></thead>
                <tbody>{d.map(x => (
                  <tr key={x.code}><td>{x.titre}<br /><small className="mono mut">{x.code}</small></td><td>{x.patientNom}</td><td>{x.medecin}</td><td>{fmtDate(x.date, lang)}</td>
                    <td><button className="ghost sm" disabled={busy} onClick={() => run(() => download(`/rest/documents/${x.code}/pdf`, x.code + ".pdf"))}><Download size={16} aria-hidden="true" />PDF</button></td></tr>
                ))}</tbody>
              </table>
            </div>
          ) : <Empty>{t("noDoc")}</Empty>}
        </Async>
      </Card>
    </>
  );
}
