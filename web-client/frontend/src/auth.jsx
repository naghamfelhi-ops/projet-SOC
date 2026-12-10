import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { CheckCircle2, Info, X, XCircle } from "lucide-react";
import { I18N } from "./i18n.js";
import { api, setToken } from "./api.js";

const Ctx = createContext(null);
export const useApp = () => useContext(Ctx);

const ICONS = { ok: CheckCircle2, bad: XCircle, info: Info };

export function AppProvider({ children }) {
  const [user, setUser] = useState(() => {
    try { const u = JSON.parse(sessionStorage.getItem("user")); if (u) setToken(u.token); return u; } catch { return null; }
  });
  const [lang, setLang] = useState(localStorage.getItem("lang") || "fr");
  const [theme, setTheme] = useState(localStorage.getItem("theme") || "auto");
  const [toasts, setToasts] = useState([]);

  useEffect(() => {
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === "ar" ? "rtl" : "ltr";
    localStorage.setItem("lang", lang);
  }, [lang]);

  useEffect(() => {
    if (theme === "auto") document.documentElement.removeAttribute("data-theme");
    else document.documentElement.setAttribute("data-theme", theme);
    localStorage.setItem("theme", theme);
  }, [theme]);

  const t = useCallback(k => I18N[lang][k] ?? I18N.fr[k] ?? k, [lang]);
  const label = useCallback((p, v) => I18N[lang][p + v] ?? I18N.fr[p + v] ?? v, [lang]);

  const dismiss = useCallback(id => setToasts(a => a.filter(x => x.id !== id)), []);
  /** tone : ok | bad | info — les erreurs restent plus longtemps à l'écran. */
  const toast = useCallback((m, tone = "info") => {
    const id = Math.random();
    setToasts(a => [...a.slice(-3), { id, m, tone }]);
    setTimeout(() => dismiss(id), tone === "bad" ? 9000 : 6000);
  }, [dismiss]);

  const login = async (username, password) => {
    const u = await api("/auth/login", "POST", { username, password });
    setToken(u.token); sessionStorage.setItem("user", JSON.stringify(u)); setUser(u);
  };
  const logout = () => { setToken(null); sessionStorage.removeItem("user"); setUser(null); location.hash = ""; };

  return (
    <Ctx.Provider value={{ user, lang, setLang, theme, setTheme, t, label, toast, login, logout }}>
      {children}
      <div className="toasts" role="status" aria-live="polite">
        {toasts.map(x => {
          const Icon = ICONS[x.tone] || Info;
          return (
            <div key={x.id} className={"toast " + x.tone}>
              <Icon aria-hidden="true" size={20} />
              <span>{x.m}</span>
              <button className="icon-btn" onClick={() => dismiss(x.id)} aria-label={t("close")}><X size={16} aria-hidden="true" /></button>
            </div>
          );
        })}
      </div>
    </Ctx.Provider>
  );
}
