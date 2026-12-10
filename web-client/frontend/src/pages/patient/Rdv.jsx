import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { CalendarCheck, CalendarDays, CalendarX2, Clock, MoveRight, Video } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Card, Empty, Field, Modal, PageHeader, Skeleton, fmtDate } from "../../ui.jsx";

export default function Rdv() {
  const { t, user, toast, lang } = useApp();
  const pid = user.patientId;
  const [spec, setSpec] = useState(""), [doc, setDoc] = useState(""), [days, setDays] = useState(5);
  const [confirm, setConfirm] = useState(null);   // { kind: book|cancel|move, ... }
  const [moveTo, setMoveTo] = useState("");
  const [busy, run] = useAction(toast);

  // Rechargement toutes les 4 s : un créneau réservé par un autre patient disparaît tout seul
  const slots = useAsync(() => api("/rest/slots"), [], 4000);
  const mine = useAsync(() => api("/rest/appointments?patientId=" + pid), [], 4000);

  const specs = useMemo(() => [...new Set((slots.data || []).map(s => s.specialite))].sort(), [slots.data]);
  const docs = useMemo(() => [...new Set((slots.data || []).filter(s => !spec || s.specialite === spec).map(s => s.medecin))].sort(), [slots.data, spec]);
  const byDay = useMemo(() => {
    const g = {};
    (slots.data || []).filter(s => (!spec || s.specialite === spec) && (!doc || s.medecin === doc))
      .forEach(s => (g[s.date.slice(0, 10)] ||= []).push(s));
    return Object.entries(g);
  }, [slots.data, spec, doc]);

  const refresh = () => { slots.reload(true); mine.reload(true); };
  const conflit = e => e.status === 409 ? t("slotTaken") : e.message;

  const executer = async () => {
    const c = confirm;
    setConfirm(null);
    try {
      if (c.kind === "book") { await api("/rest/appointments", "POST", { patientId: pid, slotId: c.slot.id }); toast(t("rdvBooked"), "ok"); }
      if (c.kind === "cancel") { await api("/rest/appointments/" + c.rdv.id, "DELETE"); toast(t("rdvCancelled"), "ok"); }
      if (c.kind === "move") { await api("/rest/appointments/" + c.rdv.id, "PUT", { slotId: Number(moveTo) }); toast(t("rdvMoved"), "ok"); }
    } catch (e) { toast(conflit(e), "bad"); }
    refresh();
  };
  const moveOptions = confirm?.kind === "move" ? (slots.data || []).filter(s => s.specialite === confirm.rdv.specialite) : [];

  return (
    <>
      <PageHeader title={t("rdv")} subtitle={t("rdvSub")} />

      <Card title={t("mine")} icon={CalendarCheck}>
        <Async state={mine} skeleton={<Skeleton h={56} n={2} />}>
          {l => l.length ? (
            <ul className="list">{l.map(a => (
              <li key={a.id} className="list-item">
                <div className="date-chip" aria-hidden="true"><b>{a.date.slice(8, 10)}</b><small>{new Date(a.date.replace(" ", "T")).toLocaleString(lang, { month: "short" })}</small></div>
                <div className="grow"><b>{a.medecin}</b><small className="mut">{a.specialite} · {fmtDate(a.date, lang)}</small></div>
                <div className="actions">
                  <Link className="btn ghost sm" to={"/visio/rdv-" + a.id}><Video size={16} aria-hidden="true" />{t("visio")}</Link>
                  <button className="ghost sm" onClick={() => { setMoveTo(""); setConfirm({ kind: "move", rdv: a }); }}><MoveRight size={16} aria-hidden="true" />{t("move")}</button>
                  <button className="danger-ghost sm" onClick={() => setConfirm({ kind: "cancel", rdv: a })}><CalendarX2 size={16} aria-hidden="true" />{t("cancel")}</button>
                </div>
              </li>))}
            </ul>
          ) : <Empty title={t("agendaEmpty")}>{t("pickSlotBelow")}</Empty>}
        </Async>
      </Card>

      <Card title={t("free")} icon={CalendarDays}>
        <div className="toolbar">
          <div className="chips" role="group" aria-label={t("specialty")}>
            <button className={!spec ? "chip on" : "chip"} aria-pressed={!spec} onClick={() => { setSpec(""); setDoc(""); }}>{t("all")}</button>
            {specs.map(s => <button key={s} className={spec === s ? "chip on" : "chip"} aria-pressed={spec === s} onClick={() => { setSpec(s); setDoc(""); }}>{s}</button>)}
          </div>
          <Field label={t("doctor")} id="f-doc" className="inline">
            <select id="f-doc" value={doc} onChange={e => setDoc(e.target.value)}>
              <option value="">{t("all")}</option>{docs.map(d => <option key={d}>{d}</option>)}
            </select>
          </Field>
        </div>
        <Async state={slots} skeleton={<Skeleton h={80} n={3} />}>
          {() => byDay.length ? (
            <>
              {byDay.slice(0, days).map(([day, l]) => (
                <div key={day} className="day">
                  <h3 className="day-title">{fmtDate(day, lang)}</h3>
                  <div className="slot-grid">
                    {l.map(s => (
                      <button key={s.id} className="slot" onClick={() => setConfirm({ kind: "book", slot: s })}>
                        <Clock size={16} aria-hidden="true" /><b>{s.date.slice(11)}</b><span>{s.medecin}</span><small>{s.specialite}</small>
                      </button>
                    ))}
                  </div>
                </div>
              ))}
              {byDay.length > days && <button className="ghost block" onClick={() => setDays(d => d + 5)}>{t("moreDays")}</button>}
            </>
          ) : <Empty>{t("noSlot")}</Empty>}
        </Async>
      </Card>

      <Modal open={!!confirm} onClose={() => setConfirm(null)}
             title={confirm?.kind === "book" ? t("confirmBook") : confirm?.kind === "cancel" ? t("confirmCancel") : t("move")}
             actions={<>
               <button className="ghost" onClick={() => setConfirm(null)}>{t("back")}</button>
               <button className={confirm?.kind === "cancel" ? "danger" : "primary"} disabled={busy || (confirm?.kind === "move" && !moveTo)}
                       onClick={() => run(executer)}>{confirm?.kind === "cancel" ? t("cancelRdv") : t("confirm")}</button>
             </>}>
        {confirm?.kind === "book" && <p>{confirm.slot.medecin} ({confirm.slot.specialite}) — <b>{fmtDate(confirm.slot.date, lang)}</b></p>}
        {confirm?.kind === "cancel" && <p>{confirm.rdv.medecin} — <b>{fmtDate(confirm.rdv.date, lang)}</b>. {t("cancelWarn")}</p>}
        {confirm?.kind === "move" && (
          <Field label={t("newSlot")} id="mv">
            <select id="mv" value={moveTo} onChange={e => setMoveTo(e.target.value)}>
              <option value="">{t("choose")}</option>
              {moveOptions.map(s => <option key={s.id} value={s.id}>{fmtDate(s.date, lang)} — {s.medecin}</option>)}
            </select>
          </Field>
        )}
        {confirm?.kind !== "cancel" && <p className="mut small">{t("smsConfirmHint")}</p>}
      </Modal>
    </>
  );
}
