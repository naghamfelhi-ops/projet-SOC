import { ShieldCheck } from "lucide-react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Card, PageHeader, Skeleton } from "../../ui.jsx";
import { DroitsPanel, DroitsResult, Historique } from "../common/Cnam.jsx";

export default function Assurance() {
  const { t, user } = useApp();
  const pid = user.patientId;
  // Statut général : droits pour une consultation généraliste
  const st = useAsync(() => api(`/orchestrateur/droits?patientId=${pid}&acte=C`), []);
  return (
    <>
      <PageHeader title={t("assurance")} subtitle={t("cnamSub")} />
      <Card title={t("myCoverage")} icon={ShieldCheck}>
        {st.loading ? <Skeleton h={70} /> : st.error ? <p className="field-error">{st.error.message}</p> : <DroitsResult d={st.data} />}
      </Card>
      <DroitsPanel patientId={pid} />
      <Historique patientId={pid} />
    </>
  );
}
