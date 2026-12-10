import { useEffect, useState } from "react";
import { Save, UserRound } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Card, Field, PageHeader, Skeleton } from "../../ui.jsx";

const EMAIL = /^[\w.+-]+@[\w-]+(\.[\w-]+)+$/, PHONE = /^\+?\d{8,15}$/;

export default function Profil() {
  const { t, user, toast } = useApp();
  const st = useAsync(() => api("/rest/patients/" + user.patientId), []);
  const [f, setF] = useState(null), [touched, setTouched] = useState({});
  const [busy, run] = useAction(toast);
  useEffect(() => { if (st.data) setF({ email: st.data.email, telephone: st.data.telephone, adresse: st.data.adresse }); }, [st.data]);

  const errs = f ? {
    email: !EMAIL.test(f.email) ? t("errEmail") : "",
    telephone: !PHONE.test(f.telephone.replace(/\s/g, "")) ? t("errPhone") : "",
    adresse: !f.adresse.trim() ? t("errRequired") : ""
  } : {};
  const valid = f && !errs.email && !errs.telephone && !errs.adresse;
  const dirty = f && st.data && (f.email !== st.data.email || f.telephone !== st.data.telephone || f.adresse !== st.data.adresse);
  const set = k => e => setF(x => ({ ...x, [k]: e.target.value }));
  const blur = k => () => setTouched(x => ({ ...x, [k]: true }));

  const save = e => {
    e.preventDefault();
    setTouched({ email: true, telephone: true, adresse: true });
    if (!valid) return;
    run(async () => { await api("/rest/patients/" + user.patientId, "PUT", f); st.reload(true); }, t("saved"));
  };

  return (
    <>
      <PageHeader title={t("profil")} subtitle={t("profilSub")} />
      <Async state={st} skeleton={<Skeleton h={260} />}>
        {p => f && (
          <div className="grid-2 wide-right">
            <Card>
              <div className="profile-head">
                <span className="avatar xl" aria-hidden="true"><UserRound size={40} /></span>
                <h2>{p.nom}</h2>
                <p className="mut mono">{p.id}</p>
              </div>
              <dl className="facts one">
                <div><dt>{t("email")}</dt><dd>{p.email}</dd></div>
                <div><dt>{t("phone")}</dt><dd>{p.telephone}</dd></div>
                <div><dt>{t("address")}</dt><dd>{p.adresse}</dd></div>
              </dl>
            </Card>
            <Card title={t("editContact")}>
              <form onSubmit={save} noValidate>
                <Field label={t("name")} id="nom" hint={t("nameLocked")}><input id="nom" value={p.nom} disabled aria-describedby="nom-hint" /></Field>
                {[["email", "email", "email"], ["telephone", "phone", "tel"], ["adresse", "address", "text"]].map(([k, lab, type]) => (
                  <Field key={k} label={t(lab) + " *"} id={k} error={touched[k] && errs[k]} hint={k === "telephone" ? t("phoneHint") : undefined}>
                    <input id={k} type={type} value={f[k]} onChange={set(k)} onBlur={blur(k)} required
                           autoComplete={k === "email" ? "email" : k === "telephone" ? "tel" : "street-address"}
                           aria-invalid={!!(touched[k] && errs[k])} aria-describedby={touched[k] && errs[k] ? k + "-err" : k === "telephone" ? k + "-hint" : undefined} />
                  </Field>
                ))}
                <p className="mut small">{t("requiredHint")}</p>
                <div className="row">
                  <button className="primary" disabled={busy || !dirty}><Save size={18} aria-hidden="true" />{t("save")}</button>
                  <button type="button" className="ghost" disabled={!dirty} onClick={() => { setF({ email: p.email, telephone: p.telephone, adresse: p.adresse }); setTouched({}); }}>{t("reset")}</button>
                </div>
              </form>
            </Card>
          </div>
        )}
      </Async>
    </>
  );
}
