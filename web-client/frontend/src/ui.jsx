import { useEffect, useId, useRef } from "react";
import { AlertTriangle, Inbox, RefreshCw } from "lucide-react";
import { useApp } from "./auth.jsx";

// ---------------------------------------------------------------- formatage
export const fmtDate = (s, lang = "fr") => {
  if (!s) return "";
  const d = new Date(String(s).replace(" ", "T"));
  if (isNaN(d)) return s;
  const hasTime = /\d{2}:\d{2}/.test(s);
  return d.toLocaleString(lang === "ar" ? "ar-TN" : lang === "en" ? "en-GB" : "fr-FR",
    hasTime ? { dateStyle: "medium", timeStyle: "short" } : { dateStyle: "medium" });
};
export const fmtNum = (v, d = 0) => Number(v).toLocaleString("fr-FR", { minimumFractionDigits: d, maximumFractionDigits: d });
/** Nombre de jours calendaires avant une date "AAAA-MM-JJ HH:mm". */
export function daysUntil(s) {
  const d = new Date(String(s).replace(" ", "T")), n = new Date();
  const day = x => new Date(x.getFullYear(), x.getMonth(), x.getDate());
  return Math.round((day(d) - day(n)) / 86400000);
}
export const ACTES = ["C", "CS", "ECG", "Z", "K", "AMB"];

// ---------------------------------------------------------------- mise en page
export function PageHeader({ title, subtitle, children }) {
  return (
    <div className="page-head">
      <div><h1>{title}</h1>{subtitle && <p className="mut">{subtitle}</p>}</div>
      {children && <div className="page-actions">{children}</div>}
    </div>
  );
}

export function Card({ title, icon: Icon, actions, children, className = "", tone }) {
  const id = useId();
  return (
    <section className={"card " + (tone ? "tone-" + tone + " " : "") + className} aria-labelledby={title ? id : undefined}>
      {(title || actions) && (
        <div className="card-head">
          {title && <h2 id={id}>{Icon && <Icon aria-hidden="true" size={20} />}{title}</h2>}
          {actions && <div className="card-actions">{actions}</div>}
        </div>
      )}
      {children}
    </section>
  );
}

// ---------------------------------------------------------------- badges (couleur + texte, jamais la couleur seule)
const TONE = {
  EN_COURS: "bad", EN_ROUTE: "warn", SUR_PLACE: "warn", PRISE_EN_CHARGE: "info", TERMINEE: "ok",
  ELEVE: "bad", MOYEN: "warn", FAIBLE: "ok", UP: "ok", DOWN: "bad",
  ENVOYE: "ok", SIMULE: "info", ECHEC: "bad", ARRIVEE: "ok"
};
export const Badge = ({ tone, children }) => <span className={"badge " + (tone || "info")}>{children}</span>;
export const StatusBadge = ({ statut }) => { const { label } = useApp(); return <Badge tone={TONE[statut]}>{label("s_", statut)}</Badge>; };
export const RiskBadge = ({ risque }) => { const { label } = useApp(); return <Badge tone={TONE[risque]}>{label("r_", risque)}</Badge>; };
export const SendBadge = ({ statut }) => { const { label } = useApp(); return <Badge tone={TONE[statut]}>{label("ns_", statut)}</Badge>; };

export const STAGES = ["EN_COURS", "EN_ROUTE", "SUR_PLACE", "PRISE_EN_CHARGE", "TERMINEE"];
/** Progression de l'intervention : l'étape courante est annoncée aux lecteurs d'écran. */
export function Stepper({ statut }) {
  const { label, t } = useApp();
  const cur = Math.max(0, STAGES.indexOf(statut));
  return (
    <ol className="stepper" aria-label={t("progress")}>
      {STAGES.map((s, i) => (
        <li key={s} className={i < cur || statut === "TERMINEE" ? "done" : i === cur ? "current" : ""} aria-current={i === cur ? "step" : undefined}>
          <span className="dot" aria-hidden="true" />{label("s_", s)}
        </li>
      ))}
    </ol>
  );
}

// ---------------------------------------------------------------- indicateurs
export function Stat({ icon: Icon, label, value, unit, tone, hint }) {
  return (
    <div className={"stat " + (tone || "")}>
      {Icon && <span className="stat-icon" aria-hidden="true"><Icon size={22} /></span>}
      <div>
        <span className="stat-label">{label}</span>
        <strong>{value}{unit && <em>{unit}</em>}</strong>
        {hint && <small>{hint}</small>}
      </div>
    </div>
  );
}

// ---------------------------------------------------------------- états : vide, chargement, erreur
export function Empty({ icon: Icon = Inbox, title, children }) {
  return (
    <div className="empty">
      <Icon aria-hidden="true" size={36} />
      {title && <b>{title}</b>}
      {children && <p>{children}</p>}
    </div>
  );
}
export const Skeleton = ({ h = 96, n = 1 }) => (
  <div aria-busy="true" aria-live="polite" className="sk-wrap">
    {Array.from({ length: n }, (_, i) => <div key={i} className="skeleton" style={{ height: h }} />)}
  </div>
);
export function ErrorState({ error, onRetry }) {
  const { t } = useApp();
  return (
    <div className="error-state" role="alert">
      <AlertTriangle aria-hidden="true" />
      <div><b>{t("loadError")}</b><p>{error?.message === "Gateway injoignable" ? t("gatewayDown") : error?.message}</p></div>
      {onRetry && <button className="ghost" onClick={() => onRetry()}><RefreshCw size={16} aria-hidden="true" />{t("retry")}</button>}
    </div>
  );
}
/** Affiche chargement / erreur / contenu selon l'état renvoyé par useAsync. */
export function Async({ state, children, skeleton }) {
  if (state.loading && !state.data) return skeleton || <Skeleton />;
  if (state.error && !state.data) return <ErrorState error={state.error} onRetry={state.reload} />;
  return children(state.data);
}

// ---------------------------------------------------------------- formulaires
export function Field({ label, id, hint, error, children, className = "" }) {
  return (
    <div className={"field " + className}>
      <label htmlFor={id}>{label}</label>
      {children}
      {hint && !error && <small id={id + "-hint"} className="hint">{hint}</small>}
      {error && <small id={id + "-err"} className="field-error" role="alert">{error}</small>}
    </div>
  );
}

/** Boîte de dialogue modale accessible (élément <dialog> natif : focus piégé, Échap pour fermer). */
export function Modal({ open, title, onClose, children, actions }) {
  const ref = useRef(null);
  useEffect(() => {
    const d = ref.current;
    if (!d) return;
    if (open && !d.open) d.showModal();
    if (!open && d.open) d.close();
  }, [open]);
  return (
    <dialog ref={ref} className="modal" onClose={onClose} aria-labelledby="modal-title">
      <h2 id="modal-title">{title}</h2>
      <div className="modal-body">{children}</div>
      <div className="modal-actions">{actions}</div>
    </dialog>
  );
}

// ---------------------------------------------------------------- graphique (SVG accessible)
export function LineChart({ points, unit, label, color = "var(--brand)", height = 180, min: fMin, max: fMax, threshold }) {
  if (!points.length) return null;
  const w = 640, h = height, pl = 40, pr = 16, pt = 14, pb = 28;
  const vals = points.map(p => p.y);
  const min = fMin ?? Math.floor(Math.min(...vals) - 3), max = fMax ?? Math.ceil(Math.max(...vals) + 3);
  const X = i => pl + (i / Math.max(points.length - 1, 1)) * (w - pl - pr);
  const Y = v => pt + (1 - (v - min) / (max - min || 1)) * (h - pt - pb);
  const path = points.map((p, i) => (i ? "L" : "M") + X(i).toFixed(1) + " " + Y(p.y).toFixed(1)).join(" ");
  const area = path + ` L${X(points.length - 1)} ${h - pb} L${X(0)} ${h - pb} Z`;
  const ticks = [min, Math.round((min + max) / 2), max];
  return (
    <figure className="chart">
      <svg viewBox={`0 0 ${w} ${h}`} role="img" aria-label={label + " : " + points.map(p => p.x + " " + p.y + " " + unit).join(", ")}>
        {ticks.map(v => (
          <g key={v}><line x1={pl} x2={w - pr} y1={Y(v)} y2={Y(v)} className="grid" />
            <text x={pl - 6} y={Y(v) + 4} textAnchor="end" className="axis">{v}</text></g>
        ))}
        {threshold !== undefined && threshold > min && threshold < max && (
          <line x1={pl} x2={w - pr} y1={Y(threshold)} y2={Y(threshold)} className="threshold" />
        )}
        <path d={area} fill={color} opacity=".12" />
        <path d={path} fill="none" stroke={color} strokeWidth="3" strokeLinejoin="round" strokeLinecap="round" />
        {points.map((p, i) => (
          <g key={i}>
            <circle cx={X(i)} cy={Y(p.y)} r="4.5" fill="var(--card)" stroke={color} strokeWidth="2.5"><title>{p.x} : {p.y} {unit}</title></circle>
            <text x={X(i)} y={h - 8} textAnchor="middle" className="axis">{p.x}</text>
          </g>
        ))}
      </svg>
      <figcaption className="sr-only">{label}</figcaption>
    </figure>
  );
}

/** Jauge circulaire du score de risque (0-100). */
export function ScoreRing({ score, niveau }) {
  const r = 52, c = 2 * Math.PI * r, tone = TONE[niveau] || "info";
  return (
    <div className={"ring " + tone} role="img" aria-label={"Score " + score + " / 100"}>
      <svg viewBox="0 0 120 120" aria-hidden="true">
        <circle cx="60" cy="60" r={r} className="ring-bg" />
        <circle cx="60" cy="60" r={r} className="ring-fg" strokeDasharray={c} strokeDashoffset={c * (1 - score / 100)} />
      </svg>
      <span><b>{score}</b><small>/100</small></span>
    </div>
  );
}
