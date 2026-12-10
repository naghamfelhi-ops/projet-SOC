import { useState } from "react";
import { useApp } from "../../auth.jsx";
import { api } from "../../api.js";
import { useAsync } from "../../hooks.js";
import { Async, PageHeader, Skeleton } from "../../ui.jsx";
import { FhirCard, ProfileCard, ScoreCard, VitalsCard } from "../common/Dossier.jsx";

/** Ma santé : dossier issu du service GraphQL (via l'orchestrateur, le patient n'appelle jamais GraphQL directement). */
export default function Sante() {
  const { t, user } = useApp();
  const [jours, setJours] = useState(7);
  const st = useAsync(() => api("/orchestrateur/ma-sante?jours=" + jours), [jours]);
  return (
    <>
      <PageHeader title={t("sante")} subtitle={t("santeSub")}>
        <div className="seg" role="group" aria-label={t("period")}>
          {[7, 14, 30].map(n => <button key={n} className={jours === n ? "on" : ""} aria-pressed={jours === n} onClick={() => setJours(n)}>{n} {t("daysShort")}</button>)}
        </div>
      </PageHeader>
      <Async state={st} skeleton={<Skeleton h={180} n={2} />}>
        {d => (
          <>
            <div className="grid-2">
              <ScoreCard s={d.scoreRisque} />
              <ProfileCard d={d} />
            </div>
            <VitalsCard constantes={d.constantes} />
            <FhirCard patientId={user.patientId} />
          </>
        )}
      </Async>
    </>
  );
}
