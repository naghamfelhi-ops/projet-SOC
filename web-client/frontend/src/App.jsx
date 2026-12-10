import { useEffect, useRef, useState } from "react";
import { Link, NavLink, Navigate, Outlet, Route, Routes, useLocation } from "react-router-dom";
import {
  Activity, Ambulance, Bell, Bot, CalendarClock, CalendarDays, FilePenLine, FileText, HeartPulse,
  LayoutDashboard, LogOut, Menu, Moon, Pill, Receipt, Server, ShieldCheck, Siren, Stethoscope, Sun, SunMoon,
  UserRound, Video, Warehouse, X
} from "lucide-react";
import { useApp } from "./auth.jsx";
import { api } from "./api.js";
import Login from "./pages/Login.jsx";
import Notifications from "./pages/common/Notifications.jsx";
import Interventions from "./pages/common/Interventions.jsx";
import Visio from "./pages/common/Visio.jsx";
import Home from "./pages/patient/Home.jsx";
import Rdv from "./pages/patient/Rdv.jsx";
import Ordonnances from "./pages/patient/Ordonnances.jsx";
import Documents from "./pages/patient/Documents.jsx";
import Assurance from "./pages/patient/Assurance.jsx";
import Sante from "./pages/patient/Sante.jsx";
import Assistant from "./pages/patient/Assistant.jsx";
import Rappels, { ReminderEngine } from "./pages/patient/Rappels.jsx";
import Urgence from "./pages/patient/Urgence.jsx";
import Profil from "./pages/patient/Profil.jsx";
import DoctorDashboard from "./pages/doctor/Dashboard.jsx";
import Surveillance from "./pages/doctor/Surveillance.jsx";
import Agenda from "./pages/doctor/Agenda.jsx";
import Redaction from "./pages/doctor/Redaction.jsx";
import Actes from "./pages/doctor/Actes.jsx";
import AdminDashboard from "./pages/admin/Dashboard.jsx";
import Services from "./pages/admin/Services.jsx";
import Ressources from "./pages/admin/Ressources.jsx";

// Une seule source de vérité : chaque page = chemin, libellé, icône, composant.
const PAGES = {
  "/accueil": { key: "home", icon: LayoutDashboard, el: <Home /> },
  "/sante": { key: "sante", icon: HeartPulse, el: <Sante /> },
  "/rendez-vous": { key: "rdv", icon: CalendarDays, el: <Rdv /> },
  "/visio": { key: "visio", icon: Video, el: <Visio /> },
  "/ordonnances": { key: "ordonnances", icon: Pill, el: <Ordonnances /> },
  "/documents": { key: "documents", icon: FileText, el: <Documents /> },
  "/assurance": { key: "assurance", icon: ShieldCheck, el: <Assurance /> },
  "/rappels": { key: "rappels", icon: CalendarClock, el: <Rappels /> },
  "/assistant": { key: "assistant", icon: Bot, el: <Assistant /> },
  "/urgence": { key: "urgence", icon: Siren, el: <Urgence />, danger: true },
  "/notifications": { key: "notifications", icon: Bell, el: <Notifications /> },
  "/profil": { key: "profil", icon: UserRound, el: <Profil /> },
  "/tableau-de-bord": { key: "dashboard", icon: LayoutDashboard, el: <DoctorDashboard /> },
  "/patients": { key: "surveillance", icon: Stethoscope, el: <Surveillance /> },
  "/agenda": { key: "agenda", icon: CalendarDays, el: <Agenda /> },
  "/interventions": { key: "interventions", icon: Ambulance, el: <Interventions /> },
  "/redaction": { key: "redaction", icon: FilePenLine, el: <Redaction /> },
  "/actes": { key: "actes", icon: Receipt, el: <Actes /> },
  "/admin": { key: "dashboard", icon: LayoutDashboard, el: <AdminDashboard /> },
  "/services": { key: "services", icon: Server, el: <Services /> },
  "/ressources": { key: "ressources", icon: Warehouse, el: <Ressources /> }
};

// Menus groupés par rôle (la première page est la page d'accueil du rôle)
const MENUS = {
  patient: [
    ["grpFollow", ["/accueil", "/sante", "/rappels", "/notifications"]],
    ["grpCare", ["/rendez-vous", "/visio", "/ordonnances", "/documents", "/assurance"]],
    ["grpHelp", ["/assistant", "/urgence", "/profil"]]
  ],
  doctor: [
    ["grpFollow", ["/tableau-de-bord", "/patients", "/interventions", "/notifications"]],
    ["grpCare", ["/agenda", "/visio", "/redaction", "/actes"]]
  ],
  admin: [
    ["grpSupervision", ["/admin", "/services", "/interventions", "/notifications"]],
    ["grpManage", ["/ressources"]]
  ]
};
const pagesOf = role => MENUS[role].flatMap(([, l]) => l);

/** Cloche : nombre de notifications non lues + toast à l'arrivée d'une nouvelle notification. */
function NotifBell() {
  const { t, toast } = useApp();
  const [count, setCount] = useState(0);
  const prev = useRef(null);
  useEffect(() => {
    let on = true;
    const tick = async () => {
      try {
        const { count: c } = await api("/notifications/non-lues");
        if (!on) return;
        if (prev.current !== null && c > prev.current) {
          const [n] = await api("/notifications?max=1");
          if (n) toast((n.canal === "SMS" ? "SMS" : "E-mail") + " — " + n.sujet, "info");
        }
        prev.current = c; setCount(c);
      } catch { /* service de notification arrêté : on réessaie */ }
    };
    tick();
    const id = setInterval(tick, 6000);
    window.addEventListener("notifs-read", tick);
    return () => { on = false; clearInterval(id); window.removeEventListener("notifs-read", tick); };
  }, [toast]);
  return (
    <Link to="/notifications" className="icon-btn bell" aria-label={t("notifications") + (count ? " : " + count + " " + t("unread") : "")}>
      <Bell size={20} aria-hidden="true" />
      {count > 0 && <span className="count" aria-hidden="true">{count > 99 ? "99+" : count}</span>}
    </Link>
  );
}

function Layout() {
  const { user, t, lang, setLang, theme, setTheme, logout } = useApp();
  const [open, setOpen] = useState(false);
  const loc = useLocation();
  useEffect(() => { setOpen(false); document.getElementById("main")?.focus({ preventScroll: true }); window.scrollTo(0, 0); }, [loc.pathname]);
  const current = PAGES["/" + loc.pathname.split("/")[1]];
  useEffect(() => { document.title = (current ? t(current.key) + " · " : "") + t("appName"); }, [current, t]);

  const ini = user.nom.split(" ").filter(w => !/^dr$/i.test(w)).map(w => w[0]).slice(0, 2).join("").toUpperCase();
  const ThemeIcon = theme === "dark" ? Moon : theme === "light" ? Sun : SunMoon;
  const nextTheme = { auto: "light", light: "dark", dark: "auto" }[theme];

  return (
    <div className={"layout" + (open ? " nav-open" : "")}>
      <a href="#main" className="skip">{t("skip")}</a>
      <aside className="side" aria-label={t("mainNav")}>
        <div className="brand">
          <span className="logo" aria-hidden="true"><Activity size={20} /></span>
          <span>{t("appName")}<small>{t("role_" + user.role)}</small></span>
          <button className="icon-btn close-nav" onClick={() => setOpen(false)} aria-label={t("closeMenu")}><X aria-hidden="true" /></button>
        </div>
        <nav>
          {MENUS[user.role].map(([grp, list]) => (
            <div key={grp} className="nav-group">
              <span className="nav-title">{t(grp)}</span>
              {list.map(p => {
                const P = PAGES[p], Icon = P.icon;
                return <NavLink key={p} to={p} className={P.danger ? "danger" : ""}><Icon aria-hidden="true" size={19} />{t(P.key)}</NavLink>;
              })}
            </div>
          ))}
        </nav>
        <button className="logout" onClick={logout}><LogOut aria-hidden="true" size={18} />{t("logout")}</button>
      </aside>
      <div className="scrim" onClick={() => setOpen(false)} aria-hidden="true" />

      <div className="content">
        <header className="topbar">
          <button className="icon-btn burger" onClick={() => setOpen(true)} aria-label={t("openMenu")} aria-expanded={open}><Menu aria-hidden="true" /></button>
          <div className="crumb" aria-hidden="true">{current && <>{t("role_" + user.role)} <span>/</span> <b>{t(current.key)}</b></>}</div>
          <div className="top-actions">
            <select className="lang-select" aria-label={t("language")} value={lang} onChange={e => setLang(e.target.value)}>
              <option value="fr">FR</option><option value="en">EN</option><option value="ar">ع</option>
            </select>
            <button className="icon-btn" onClick={() => setTheme(nextTheme)} aria-label={t("theme") + " : " + t("theme_" + theme)} title={t("theme_" + theme)}>
              <ThemeIcon size={20} aria-hidden="true" />
            </button>
            <NotifBell />
            <div className="user">
              <span className="avatar" aria-hidden="true">{ini}</span>
              <div><b>{user.nom}</b><small>{user.role === "patient" ? user.patientId : t("role_" + user.role)}</small></div>
            </div>
          </div>
        </header>
        <main id="main" tabIndex={-1}><Outlet /></main>
      </div>
      {user.role === "patient" && <ReminderEngine />}
    </div>
  );
}

export default function App() {
  const { user } = useApp();
  if (!user) return <Login />;
  const allowed = pagesOf(user.role);
  return (
    <Routes>
      <Route element={<Layout />}>
        {allowed.map(p => <Route key={p} path={p} element={PAGES[p].el} />)}
        <Route path="/visio/:room" element={<Visio />} />
        <Route path="*" element={<Navigate to={allowed[0]} replace />} />
      </Route>
    </Routes>
  );
}

