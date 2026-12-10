import { useState } from "react";
import { Download, FileBadge, FileText, ReceiptText, ShieldCheck } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { API, api, download } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Card, Empty, PageHeader, Skeleton, fmtDate } from "../../ui.jsx";

const ICON = { ordonnance: FileText, certificat: FileBadge, feuille: ReceiptText };

export default function Documents() {
  const { t, user, toast, lang } = useApp();
  const st = useAsync(() => api("/rest/documents?patientId=" + user.patientId), [], 8000);
  const [type, setType] = useState("");
  const [busy, run] = useAction(toast);

  return (
    <>
      <PageHeader title={t("documents")} subtitle={t("docSub")} />
      <Card>
        <div className="seg" role="group" aria-label={t("type")}>
          {[["", t("all")], ["ordonnance", t("doc_ordonnance")], ["certificat", t("doc_certificat")], ["feuille", t("doc_feuille")]].map(([v, l]) => (
            <button key={v} className={type === v ? "on" : ""} aria-pressed={type === v} onClick={() => setType(v)}>{l}</button>
          ))}
        </div>
        <Async state={st} skeleton={<Skeleton h={64} n={3} />}>
          {d => {
            const l = d.filter(x => !type || x.type === type);
            return l.length ? (
              <ul className="doc-grid">
                {l.map(x => {
                  const Icon = ICON[x.type] || FileText;
                  return (
                    <li key={x.code} className="doc">
                      <span className={"doc-icon " + x.type} aria-hidden="true"><Icon size={22} /></span>
                      <div className="grow">
                        <b>{x.titre}</b>
                        <small className="mut">{x.medecin} · {fmtDate(x.date, lang)}</small>
                        <small className="mono">{x.code}</small>
                      </div>
                      <div className="actions">
                        <button className="primary sm" disabled={busy} onClick={() => run(() => download(`/rest/documents/${x.code}/pdf`, x.code + ".pdf"))}>
                          <Download size={16} aria-hidden="true" />PDF
                        </button>
                        <a className="btn ghost sm" href={API + "/verify/" + x.code} target="_blank" rel="noreferrer">
                          <ShieldCheck size={16} aria-hidden="true" />{t("verify")}<span className="sr-only"> ({t("newTab")})</span>
                        </a>
                      </div>
                    </li>
                  );
                })}
              </ul>
            ) : <Empty title={t("noDoc")}>{t("noDocHint")}</Empty>;
          }}
        </Async>
      </Card>
    </>
  );
}
