import { useEffect, useRef, useState } from "react";
import { BellRing, CalendarDays, Pill, Scissors } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Async, Badge, Card, Empty, PageHeader, Skeleton, daysUntil, fmtDate } from "../../ui.jsx";

const ICON = { med: Pill, rdv: CalendarDays, chir: Scissors };

/**
 * Moteur de rappels (monté une seule fois dans la mise en page du patient) :
 * médicament à l'heure exacte, rendez-vous dans l'heure, chirurgie à J-7, J-3, J-1 et jour J.
 * Affiche un toast et, si l'utilisateur l'a autorisé, une notification du navigateur.
 */
export function ReminderEngine() {
  const { user, t, toast } = useApp();
  const liste = useRef([]), deja = useRef({});
  useEffect(() => {
    let on = true;
    const charger = async () => { try { liste.current = await api("/rest/rappels?patientId=" + user.patientId); } catch { /* réessaie */ } };
    const verifier = () => {
      const now = new Date(), hm = now.toTimeString().slice(0, 5);
      liste.current.forEach(r => {
        let go = false, suffixe = "";
        if (r.type === "med") go = r.heure === hm;
        else if (r.type === "rdv") { const diff = new Date(r.heure.replace(" ", "T")) - now; go = diff > 0 && diff < 3600000; }
        else { const j = daysUntil(r.heure); go = [7, 3, 1, 0].includes(j); suffixe = " (" + (j === 0 ? t("todayW") : t("inW") + " " + j + " " + t("daysW")) + ")"; }
        const cle = r.type + r.heure + r.texte + now.toDateString() + (r.type === "med" ? hm : "");
        if (go && !deja.current[cle] && on) {
          deja.current[cle] = true;
          const txt = t(r.type === "med" ? "remMed" : r.type === "rdv" ? "remRdv" : "remChir") + " : " + r.texte + suffixe;
          toast(txt, "info");
          if ("Notification" in window && Notification.permission === "granted") new Notification("Smart Healthcare", { body: txt, icon: "/icon-192.png" });
        }
      });
    };
    charger().then(verifier);
    const a = setInterval(charger, 60000), b = setInterval(verifier, 20000);
    return () => { on = false; clearInterval(a); clearInterval(b); };
  }, [user.patientId, t, toast]);
  return null;
}

export default function Rappels() {
  const { t, user, lang, toast } = useApp();
  const st = useAsync(() => api("/rest/rappels?patientId=" + user.patientId), []);
  const [perm, setPerm] = useState("Notification" in window ? Notification.permission : "unsupported");
  const activer = async () => {
    const p = await Notification.requestPermission();
    setPerm(p);
    toast(p === "granted" ? t("notifEnabled") : t("notifDenied"), p === "granted" ? "ok" : "bad");
  };

  return (
    <>
      <PageHeader title={t("rappels")} subtitle={t("rappelsSub")}>
        {perm !== "unsupported" && (perm === "granted"
          ? <Badge tone="ok"><BellRing size={14} aria-hidden="true" /> {t("notifEnabled")}</Badge>
          : <button className="primary" onClick={activer}><BellRing size={18} aria-hidden="true" />{t("enableNotif")}</button>)}
      </PageHeader>
      <Async state={st} skeleton={<Skeleton h={80} n={3} />}>
        {l => {
          const groups = [["med", t("remMed")], ["rdv", t("remRdv")], ["chir", t("remChir")]];
          return groups.map(([type, title]) => {
            const items = l.filter(r => r.type === type).sort((a, b) => a.heure.localeCompare(b.heure));
            const Icon = ICON[type];
            return (
              <Card key={type} title={title} icon={Icon}>
                {items.length ? (
                  <ul className="timeline">
                    {items.map((r, i) => {
                      const j = type === "chir" ? daysUntil(r.heure) : null;
                      return (
                        <li key={i}>
                          <span className="tl-time">{type === "med" ? r.heure : fmtDate(r.heure, lang)}</span>
                          <div>
                            <b>{r.texte}</b>
                            {j !== null && <Badge tone={j <= 1 ? "bad" : j <= 3 ? "warn" : "info"}>{j === 0 ? t("todayW") : t("inW") + " " + j + " " + t("daysW")}</Badge>}
                            {r.consignes && <p className="mut">{t("instructions")} : {r.consignes}</p>}
                          </div>
                        </li>
                      );
                    })}
                  </ul>
                ) : <Empty>{t("none")}</Empty>}
              </Card>
            );
          });
        }}
      </Async>
    </>
  );
}
