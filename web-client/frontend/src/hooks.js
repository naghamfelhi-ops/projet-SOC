import { useCallback, useEffect, useRef, useState } from "react";

/** Exécute fn tout de suite puis toutes les `ms` millisecondes ; s'arrête au démontage. */
export function usePoll(fn, ms) {
  const ref = useRef(fn);
  ref.current = fn;
  useEffect(() => {
    let on = true;
    const run = () => on && ref.current();
    run();
    const id = setInterval(run, ms);
    return () => { on = false; clearInterval(id); };
  }, [ms]);
}

/**
 * Charge une donnée asynchrone : { data, error, loading, reload }.
 * `poll` (ms) : rechargement automatique silencieux (sans repasser par l'état "chargement").
 */
export function useAsync(fn, deps = [], poll = 0) {
  const [state, setState] = useState({ data: null, error: null, loading: true });
  const ref = useRef(fn);
  ref.current = fn;
  const alive = useRef(true);

  const run = useCallback(async (silent = false) => {
    if (!silent) setState(s => ({ ...s, loading: true, error: null }));
    try {
      const data = await ref.current();
      if (alive.current) setState({ data, error: null, loading: false });
    } catch (e) {
      if (alive.current) setState(s => ({ data: silent ? s.data : null, error: silent && s.data ? null : e, loading: false }));
    }
  }, []);

  useEffect(() => {
    alive.current = true;
    run();
    let id;
    if (poll) id = setInterval(() => run(true), poll);
    return () => { alive.current = false; if (id) clearInterval(id); };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);

  return { ...state, reload: run };
}

/** Action utilisateur : gère l'état "en cours" et affiche les erreurs dans un toast. */
export function useAction(toast) {
  const [busy, setBusy] = useState(false);
  const run = useCallback(async (fn, okMsg) => {
    setBusy(true);
    try {
      const r = await fn();
      if (okMsg) toast(okMsg, "ok");
      return r ?? true;
    } catch (e) {
      if (e.message !== "401") toast(e.message, "bad");
      return undefined;
    } finally { setBusy(false); }
  }, [toast]);
  return [busy, run];
}
