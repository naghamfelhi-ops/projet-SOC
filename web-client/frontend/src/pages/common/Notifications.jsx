import { useMemo, useState } from "react";
import { CheckCheck, Mail, MessageSquare, Search } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Async, Badge, Card, Empty, PageHeader, SendBadge, Skeleton, fmtDate } from "../../ui.jsx";

/** Libellé de l'événement à l'origine d'une notification (alert.critical -> e_alert_critical). */
export const evtKey = e => e.replace(".", "_");

/** Une notification (SMS / e-mail) telle que le patient la voit dans son tableau de bord. */
export function NotifItem({ n, onRead, compact }) {
  const { t, label, lang } = useApp();
  const Icon = n.canal === "SMS" ? MessageSquare : Mail;
  return (
    <li className={"notif" + (n.lu ? "" : " unread")}>
      <span className={"notif-icon " + (n.canal === "SMS" ? "sms" : "mail")} aria-hidden="true"><Icon size={18} /></span>
      <div className="notif-body">
        <div className="notif-top">
          <b>{n.sujet}</b>
          {!n.lu && <span className="sr-only">{t("unread")}</span>}
          <time dateTime={n.date}>{fmtDate(n.date.replace("T", " "), lang)}</time>
        </div>
        <p>{n.message}</p>
        {!compact && (
          <div className="notif-meta">
            <Badge tone="info">{label("e_", evtKey(n.evenement))}</Badge>
            <span>{n.canal === "SMS" ? t("sms") : t("mail")} → {n.destinataire}</span>
            <SendBadge statut={n.statut} />
            {n.detail && <small title={n.detail} className="mut ellipsis">{n.detail}</small>}
            {!n.lu && onRead && <button className="link" onClick={() => onRead(n.id)}>{t("markRead")}</button>}
          </div>
        )}
      </div>
    </li>
  );
}

export default function Notifications() {
  const { t, user, toast } = useApp();
  const [canal, setCanal] = useState(""), [q, setQ] = useState(""), [onlyUnread, setOnlyUnread] = useState(false);
  const st = useAsync(() => api("/notifications?max=200"), [], 5000);

  const list = useMemo(() => (st.data || []).filter(n =>
    (!canal || n.canal === canal) && (!onlyUnread || !n.lu) &&
    (!q || (n.sujet + " " + n.message).toLowerCase().includes(q.toLowerCase()))), [st.data, canal, q, onlyUnread]);

  const read = async id => { await api(`/notifications/${id}/lue`, "PUT"); st.reload(true); window.dispatchEvent(new Event("notifs-read")); };
  const readAll = async () => {
    try { const r = await api("/notifications/lues", "PUT"); toast(t("markedRead") + " (" + r.marquees + ")", "ok"); st.reload(true); window.dispatchEvent(new Event("notifs-read")); }
    catch (e) { toast(e.message, "bad"); }
  };
  const unread = (st.data || []).filter(n => !n.lu).length;

  return (
    <>
      <PageHeader title={t("notifications")} subtitle={user.role === "patient" ? t("notifSubPatient") : t("notifSubStaff")}>
        <button className="ghost" onClick={readAll} disabled={!unread}><CheckCheck size={18} aria-hidden="true" />{t("markAllRead")}</button>
      </PageHeader>
      <Card>
        <div className="toolbar">
          <div className="search">
            <Search size={18} aria-hidden="true" />
            <input type="search" aria-label={t("search")} placeholder={t("search")} value={q} onChange={e => setQ(e.target.value)} />
          </div>
          <div className="seg" role="group" aria-label={t("channel")}>
            {[["", t("all")], ["SMS", "SMS"], ["E-MAIL", "E-mail"]].map(([v, l]) => (
              <button key={v} className={canal === v ? "on" : ""} aria-pressed={canal === v} onClick={() => setCanal(v)}>{l}</button>
            ))}
          </div>
          <label className="check"><input type="checkbox" checked={onlyUnread} onChange={e => setOnlyUnread(e.target.checked)} />{t("onlyUnread")} ({unread})</label>
        </div>
        <Async state={st} skeleton={<Skeleton h={72} n={4} />}>
          {() => list.length
            ? <ul className="notif-list">{list.map(n => <NotifItem key={n.id} n={n} onRead={read} />)}</ul>
            : <Empty title={t("noNotif")}>{t("noNotifHint")}</Empty>}
        </Async>
      </Card>
    </>
  );
}
