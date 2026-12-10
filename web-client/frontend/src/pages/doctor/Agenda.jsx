import { useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { CalendarDays, CalendarPlus, Trash2, Video } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAction, useAsync } from "../../hooks.js";
import { Async, Card, Empty, Field, PageHeader, Skeleton, fmtDate } from "../../ui.jsx";

export default function Agenda() {
  const { t, user, toast, lang } = useApp();
  const agenda = useAsync(() => api("/rest/appointments/agenda"), [], 4000);
  const libres = useAsync(() => api("/rest/slots?medecin=" + encodeURIComponent(user.nom)), [], 8000);
  const [date, setDate] = useState(""), [busy, run] = useAction(toast);

  const byDay = useMemo(() => {
    const g = {};
    (agenda.data || []).forEach(a => (g[a.date.slice(0, 10)] ||= []).push(a));
    return Object.entries(g);
  }, [agenda.data]);

  const ouvrir = e => {
    e.preventDefault();
    if (!date) return;
    run(async () => { await api("/rest/slots", "POST", { date }); setDate(""); libres.reload(true); }, t("slotCreated"));
  };
  const supprimer = id => run(async () => { await api("/rest/slots/" + id, "DELETE"); libres.reload(true); }, t("slotDeleted"));
  const minDate = new Date(Date.now() + 3600000).toISOString().slice(0, 16);

  return (
    <>
      <PageHeader title={t("agenda")} subtitle={t("agendaSub")} />
      <div className="grid-2 wide-left">
        <Card title={t("myAppointments")} icon={CalendarDays}>
          <Async state={agenda} skeleton={<Skeleton h={56} n={3} />}>
            {() => byDay.length ? byDay.map(([day, l]) => (
              <div key={day} className="day">
                <h3 className="day-title">{fmtDate(day, lang)}</h3>
                <ul className="list">{l.map(a => (
                  <li key={a.id} className="list-item">
                    <span className="time">{a.date.slice(11)}</span>
                    <div className="grow"><b>{a.patientNom}</b><small className="mut">{a.patientId} · {a.specialite}</small></div>
                    <Link to={"/visio/rdv-" + a.id} className="btn primary sm"><Video size={16} aria-hidden="true" />{t("visio")}</Link>
                  </li>))}
                </ul>
              </div>
            )) : <Empty title={t("agendaEmpty")}>{t("agendaEmptyDoc")}</Empty>}
          </Async>
        </Card>

        <Card title={t("mySlots")} icon={CalendarPlus}>
          <form className="form-row" onSubmit={ouvrir}>
            <Field label={t("newSlotDate")} id="sd"><input id="sd" type="datetime-local" min={minDate} step="900" value={date} onChange={e => setDate(e.target.value)} required /></Field>
            <button className="primary" disabled={busy || !date}>{t("openSlot")}</button>
          </form>
          <Async state={libres} skeleton={<Skeleton h={40} n={3} />}>
            {l => l.length ? (
              <ul className="list compact">{l.slice(0, 12).map(s => (
                <li key={s.id} className="list-item">
                  <span className="grow">{fmtDate(s.date, lang)}</span>
                  <button className="icon-btn danger-ghost" disabled={busy} onClick={() => supprimer(s.id)} aria-label={t("deleteSlot") + " " + fmtDate(s.date, lang)}><Trash2 size={16} aria-hidden="true" /></button>
                </li>))}
              </ul>
            ) : <Empty>{t("noSlot")}</Empty>}
          </Async>
          {libres.data?.length > 12 && <p className="mut small">+{libres.data.length - 12} {t("others")}</p>}
        </Card>
      </div>
    </>
  );
}
