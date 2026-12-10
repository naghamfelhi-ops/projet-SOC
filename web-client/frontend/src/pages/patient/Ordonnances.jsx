import { Clock, Download, Pill } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, download } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Card, Empty, PageHeader, Skeleton, fmtDate } from "../../ui.jsx";

export default function Ordonnances() {
  const { t, user, toast, lang } = useApp();
  const st = useAsync(() => api("/rest/prescriptions?patientId=" + user.patientId), []);
  const [busy, run] = useAction(toast);

  return (
    <>
      <PageHeader title={t("ordonnances")} subtitle={t("ordSub")} />
      <Async state={st} skeleton={<Skeleton h={140} n={2} />}>
        {p => {
          const groupes = {};
          p.forEach(x => (groupes[x.ordonnanceId] ||= []).push(x));
          const liste = Object.entries(groupes).sort((a, b) => b[0] - a[0]);
          return liste.length ? liste.map(([id, l]) => (
            <Card key={id} title={`${t("doc_ordonnance")} ORD-${id}`} icon={Pill}
                  actions={<button className="ghost sm" disabled={busy} onClick={() => run(() => download(`/rest/documents/ORD-${id}/pdf`, `ORD-${id}.pdf`))}>
                    <Download size={16} aria-hidden="true" />{t("dlPdf")}</button>}>
              <p className="mut">{fmtDate(l[0].date, lang)} · {l[0].medecin}</p>
              <ul className="med-list">
                {l.map(x => (
                  <li key={x.id}>
                    <span className="med-icon" aria-hidden="true"><Pill size={18} /></span>
                    <div><b>{x.medicament}</b><p>{x.posologie}</p></div>
                    {x.heures.length > 0 && <div className="hours" aria-label={t("hours")}>{x.heures.map(h => <span key={h} className="pill"><Clock size={12} aria-hidden="true" />{h}</span>)}</div>}
                  </li>
                ))}
              </ul>
            </Card>
          )) : <Card><Empty title={t("noPrescription")} /></Card>;
        }}
      </Async>
    </>
  );
}
