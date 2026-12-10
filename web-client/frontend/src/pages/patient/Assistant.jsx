import { useEffect, useRef, useState } from "react";
import { Bot, Send, Sparkles, UserRound, Wrench } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { Card, PageHeader } from "../../ui.jsx";

const SUGGESTIONS = ["sug1", "sug2", "sug3", "sug4", "sug5"];

/** Assistant santé : moteur de règles + outils (rendez-vous, CNAM, constantes), ou vrai LLM si une clé est fournie. */
export default function Assistant() {
  const { t, lang, toast } = useApp();
  const [msgs, setMsgs] = useState(() => [{ who: "bot", text: t("hello") }]);
  const [input, setInput] = useState(""), [pending, setPending] = useState(null), [busy, setBusy] = useState(false);
  const end = useRef(null);
  useEffect(() => { end.current?.scrollIntoView({ behavior: "smooth", block: "nearest" }); }, [msgs, busy]);

  const afficher = r => {
    setMsgs(m => [...m, { who: "bot", text: r.reply, tools: r.tools }]);
    setPending(r.pending);
    if (r.tools?.some(x => x === "reserver_rendez_vous" || x === "annuler_rendez_vous")) toast(t("rdvAdded"), "ok");
  };
  const envoyer = async texte => {
    const m = texte.trim();
    if (!m || busy) return;
    setInput(""); setMsgs(a => [...a, { who: "me", text: m }]); setBusy(true);
    try { afficher(await api("/assistant/chat", "POST", { message: m, lang })); }
    catch (e) { setMsgs(a => [...a, { who: "bot", text: t("error") + " : " + e.message, error: true }]); }
    finally { setBusy(false); }
  };
  const confirmer = async ok => {
    setMsgs(a => [...a, { who: "me", text: ok ? t("yes") : t("no") }]); setBusy(true); setPending(null);
    try { afficher(await api("/assistant/confirm", "POST", { accepted: ok, lang })); }
    catch (e) { toast(e.message, "bad"); }
    finally { setBusy(false); }
  };

  return (
    <>
      <PageHeader title={t("assistant")} subtitle={t("assistantSub")} />
      <Card className="chat-card">
        <div className="chat" role="log" aria-live="polite" aria-label={t("conversation")}>
          {msgs.map((m, i) => (
            <div key={i} className={"msg " + m.who + (m.error ? " err" : "")}>
              <span className="msg-avatar" aria-hidden="true">{m.who === "bot" ? <Bot size={18} /> : <UserRound size={18} />}</span>
              <div className="bubble">
                <span className="sr-only">{m.who === "bot" ? t("assistant") : t("you")} : </span>
                {m.text}
                {m.tools?.length > 0 && <div className="tools"><Wrench size={12} aria-hidden="true" /> {m.tools.join(", ")}</div>}
              </div>
            </div>
          ))}
          {busy && <div className="msg bot"><span className="msg-avatar" aria-hidden="true"><Bot size={18} /></span><div className="bubble typing" aria-label={t("typing")}><i /><i /><i /></div></div>}
          {pending && !busy && (
            <div className="confirm-box" role="group" aria-label={t("confirmAction")}>
              <p>{pending}</p>
              <div className="row"><button className="primary" onClick={() => confirmer(true)}>{t("yes")}</button><button className="ghost" onClick={() => confirmer(false)}>{t("no")}</button></div>
            </div>
          )}
          <div ref={end} />
        </div>
        <div className="suggestions" aria-label={t("suggestions")}>
          <Sparkles size={16} aria-hidden="true" />
          {SUGGESTIONS.map(k => <button key={k} className="chip" onClick={() => envoyer(t(k))} disabled={busy}>{t(k)}</button>)}
        </div>
        <form className="composer" onSubmit={e => { e.preventDefault(); envoyer(input); }}>
          <label htmlFor="msg" className="sr-only">{t("ask")}</label>
          <input id="msg" value={input} onChange={e => setInput(e.target.value)} placeholder={t("ask")} autoComplete="off" />
          <button className="primary" disabled={busy || !input.trim()} aria-label={t("send")}><Send size={18} aria-hidden="true" /><span className="hide-sm">{t("send")}</span></button>
        </form>
        <p className="mut small">{t("assistantDisclaimer")}</p>
      </Card>
    </>
  );
}
