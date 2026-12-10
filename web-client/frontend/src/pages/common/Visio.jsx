import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Mic, MicOff, PhoneOff, Video, VideoOff } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api, getToken, wsBase } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Async, Badge, Card, Empty, PageHeader, fmtDate } from "../../ui.jsx";

/**
 * Téléconsultation vidéo (WebRTC). Le serveur (notification-service) ne fait que la SIGNALISATION :
 * la vidéo circule directement entre les deux navigateurs.
 */
export default function Visio() {
  const { room } = useParams();
  return room ? <Salle room={room} /> : <ListeRdv />;
}

/** Choix du rendez-vous : chaque rendez-vous a sa salle "rdv-<id>". */
function ListeRdv() {
  const { t, user, lang } = useApp();
  const nav = useNavigate();
  const st = useAsync(() => api(user.role === "patient" ? "/rest/appointments?patientId=" + user.patientId : "/rest/appointments/agenda"), []);
  return (
    <>
      <PageHeader title={t("visioTitle")} subtitle={t("visioSub")} />
      <Card title={t("upcoming")} icon={Video}>
        <Async state={st}>
          {l => l.length ? (
            <ul className="list">
              {l.map(a => (
                <li key={a.id} className="list-item">
                  <div><b>{user.role === "patient" ? a.medecin : a.patientNom}</b><small className="mut">{a.specialite} · {fmtDate(a.date, lang)}</small></div>
                  <button className="primary" onClick={() => nav("/visio/rdv-" + a.id)}><Video size={18} aria-hidden="true" />{t("visioJoin")}</button>
                </li>
              ))}
            </ul>
          ) : <Empty title={t("agendaEmpty")}>{user.role === "patient" && <Link to="/rendez-vous">{t("bookFirst")}</Link>}</Empty>}
        </Async>
      </Card>
    </>
  );
}

function Salle({ room }) {
  const { t, toast } = useApp();
  const local = useRef(null), remote = useRef(null);
  const conn = useRef({});
  const [etat, setEtat] = useState("idle"), [mic, setMic] = useState(true), [cam, setCam] = useState(true);

  const arreter = (msg = "visioEnded") => {
    const c = conn.current;
    c.stream?.getTracks().forEach(x => x.stop());
    c.pc?.close(); c.ws?.close();
    conn.current = {};
    setEtat(msg);
  };
  useEffect(() => () => arreter(), []);   // coupe caméra et micro en quittant la page

  const demarrer = async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: true });
      local.current.srcObject = stream;
      const ws = new WebSocket(wsBase() + "/ws-visio?room=" + encodeURIComponent(room) + "&token=" + encodeURIComponent(getToken()));
      const pc = new RTCPeerConnection({ iceServers: [{ urls: "stun:stun.l.google.com:19302" }] });
      let attente = [];
      conn.current = { stream, ws, pc };
      stream.getTracks().forEach(tr => pc.addTrack(tr, stream));
      pc.ontrack = e => { remote.current.srcObject = e.streams[0]; setEtat("visioConnected"); };
      pc.onicecandidate = e => { if (e.candidate && ws.readyState === 1) ws.send(JSON.stringify({ type: "candidate", candidate: e.candidate })); };
      const vider = async () => { for (const c of attente) { try { await pc.addIceCandidate(c); } catch { /* ignoré */ } } attente = []; };
      ws.onmessage = async ev => {
        const m = JSON.parse(ev.data);
        if (m.type === "peer-joined") {   // quelqu'un nous rejoint : on lance l'offre
          const o = await pc.createOffer(); await pc.setLocalDescription(o); ws.send(JSON.stringify({ type: "offer", sdp: o }));
        } else if (m.type === "offer") {
          await pc.setRemoteDescription(m.sdp); await vider();
          const a = await pc.createAnswer(); await pc.setLocalDescription(a); ws.send(JSON.stringify({ type: "answer", sdp: a }));
        } else if (m.type === "answer") { await pc.setRemoteDescription(m.sdp); await vider(); }
        else if (m.type === "candidate") {
          if (pc.remoteDescription) { try { await pc.addIceCandidate(m.candidate); } catch { /* ignoré */ } } else attente.push(m.candidate);
        } else if (m.type === "peer-left") setEtat("visioPeerLeft");
      };
      ws.onerror = () => toast(t("visioWsError"), "bad");
      setEtat("visioWaiting");
    } catch (e) {
      toast(t("cameraError") + " (" + e.message + ")", "bad");
    }
  };

  const toggle = (kind, set) => {
    const tr = conn.current.stream?.getTracks().filter(x => x.kind === kind) || [];
    tr.forEach(x => { x.enabled = !x.enabled; });
    set(v => !v);
  };
  const actif = !!conn.current.pc;

  return (
    <>
      <PageHeader title={t("visioTitle")} subtitle={t("room") + " : " + room}>
        <Link className="btn ghost" to="/visio">{t("back")}</Link>
      </PageHeader>
      <Card>
        <p className="status-line" aria-live="polite">
          <Badge tone={etat === "visioConnected" ? "ok" : etat === "visioWaiting" ? "warn" : "info"}>{etat === "idle" ? t("visioReady") : t(etat)}</Badge>
        </p>
        <div className="videos">
          <figure><video ref={remote} autoPlay playsInline /><figcaption>{t("remoteVideo")}</figcaption></figure>
          <figure className="pip"><video ref={local} autoPlay muted playsInline /><figcaption>{t("you")}</figcaption></figure>
        </div>
        <div className="call-bar">
          {!actif ? (
            <button className="primary" onClick={demarrer}><Video size={18} aria-hidden="true" />{t("visioStart")}</button>
          ) : (
            <>
              <button className="ghost round" onClick={() => toggle("audio", setMic)} aria-pressed={!mic} aria-label={mic ? t("muteMic") : t("unmuteMic")}>
                {mic ? <Mic aria-hidden="true" /> : <MicOff aria-hidden="true" />}
              </button>
              <button className="ghost round" onClick={() => toggle("video", setCam)} aria-pressed={!cam} aria-label={cam ? t("camOff") : t("camOn")}>
                {cam ? <Video aria-hidden="true" /> : <VideoOff aria-hidden="true" />}
              </button>
              <button className="danger round" onClick={() => arreter()} aria-label={t("visioEnd")}><PhoneOff aria-hidden="true" /></button>
            </>
          )}
        </div>
      </Card>
    </>
  );
}
