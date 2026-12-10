import { useState } from "react";
import { Activity, Eye, EyeOff, HeartPulse, LogIn, ShieldCheck, Siren, Stethoscope, UserRound, UserCog } from "lucide-react";
import { useApp } from "../auth.jsx";

const DEMOS = [["patient1", "patient", UserRound], ["dr.ben", "doctor", Stethoscope], ["admin", "admin", UserCog]];

export default function Login() {
  const { t, lang, setLang, login } = useApp();
  const [u, setU] = useState(""), [p, setP] = useState(""), [show, setShow] = useState(false);
  const [err, setErr] = useState(""), [busy, setBusy] = useState(false);

  const submit = async e => {
    e.preventDefault();
    if (!u.trim() || !p.trim()) { setErr(t("fillBoth")); return; }
    setErr(""); setBusy(true);
    try { await login(u.trim(), p.trim()); }
    catch (x) { setErr(x.status === 401 ? t("loginError") : t("gatewayDown")); }
    finally { setBusy(false); }
  };

  return (
    <div className="auth">
      <section className="hero" aria-hidden="false">
        <div className="hero-in">
          <div className="brand big"><span className="logo"><Activity aria-hidden="true" /></span>{t("appName")}</div>
          <h1>{t("tagline")}</h1>
          <ul className="features">
            <li><HeartPulse aria-hidden="true" />{t("feat1")}</li>
            <li><Siren aria-hidden="true" />{t("feat2")}</li>
            <li><ShieldCheck aria-hidden="true" />{t("feat3")}</li>
          </ul>
          <p className="protocols">SOAP · REST · GraphQL · gRPC · RabbitMQ</p>
        </div>
      </section>
      <section className="formside">
        <form className="formbox" onSubmit={submit} noValidate>
          <div className="row between">
            <h2>{t("welcome")}</h2>
            <select className="lang-select" aria-label={t("language")} value={lang} onChange={e => setLang(e.target.value)}>
              <option value="fr">Français</option><option value="en">English</option><option value="ar">العربية</option>
            </select>
          </div>
          <p className="mut">{t("loginSub")}</p>
          <label htmlFor="u">{t("username")}</label>
          <input id="u" value={u} onChange={e => setU(e.target.value)} autoComplete="username" autoFocus
                 aria-invalid={!!err} aria-describedby={err ? "login-err" : undefined} />
          <label htmlFor="p">{t("password")}</label>
          <div className="pw">
            <input id="p" type={show ? "text" : "password"} value={p} onChange={e => setP(e.target.value)} autoComplete="current-password"
                   aria-invalid={!!err} aria-describedby={err ? "login-err" : undefined} />
            <button type="button" className="icon-btn" onClick={() => setShow(s => !s)} aria-pressed={show} aria-label={t("showPwd")}>
              {show ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
            </button>
          </div>
          {err && <p id="login-err" className="field-error" role="alert">{err}</p>}
          <button className="primary block" disabled={busy}>
            {busy ? <span className="spinner" aria-hidden="true" /> : <LogIn size={18} aria-hidden="true" />}{t("login")}
          </button>
          <div className="demo">
            <span>{t("demoTitle")}</span>
            <div className="demo-grid">
              {DEMOS.map(([name, role, Icon]) => (
                <button key={role} type="button" className="ghost" onClick={() => { setU(name); setP(role); setErr(""); }}>
                  <Icon size={18} aria-hidden="true" />{t("role_" + role)}
                </button>
              ))}
            </div>
          </div>
        </form>
      </section>
    </div>
  );
}
