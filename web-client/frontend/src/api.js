/* global API */
// Client HTTP : le navigateur ne parle qu'à l'API Gateway, avec le jeton JWT.
let token = null;
export const setToken = t => { token = t; };
export const getToken = () => token;

// config.js définit "const API" (ou window.API) : adresse de la Gateway
const BASE = typeof API !== "undefined" ? API : window.API || "http://localhost:8080/api";
export { BASE as API };
export const wsBase = () => BASE.replace(/^http/, "ws");

/** Erreur HTTP avec le code de statut (409 = conflit, 403 = interdit...). */
export class ApiError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

export async function api(path, method = "GET", body) {
  let r;
  try {
    r = await fetch(BASE + path, {
      method,
      headers: { "Content-Type": "application/json", ...(token ? { Authorization: "Bearer " + token } : {}) },
      body: body !== undefined ? JSON.stringify(body) : undefined
    });
  } catch {
    throw new ApiError(0, "Gateway injoignable");
  }
  if (r.status === 401 && token) { sessionStorage.removeItem("user"); location.reload(); throw new ApiError(401, "401"); }
  if (r.status === 401) throw new ApiError(401, "401");
  if (!r.ok) {
    let m = "HTTP " + r.status;
    try { const j = await r.json(); m = j.message || j.error || m; } catch { /* corps vide */ }
    if (r.status === 403) m = "Accès refusé";
    throw new ApiError(r.status, m);
  }
  const txt = await r.text();
  return txt ? JSON.parse(txt) : null;
}

export async function gql(query, variables) {
  const r = await api("/graphql", "POST", { query, variables });
  if (r.errors) throw new Error(r.errors[0].message);
  return r.data;
}

/** Téléchargement d'un fichier protégé : un simple lien ne transmettrait pas le jeton. */
export async function download(path, filename) {
  const r = await fetch(BASE + path, { headers: { Authorization: "Bearer " + token } });
  if (!r.ok) throw new ApiError(r.status, "Téléchargement impossible (" + r.status + ")");
  const url = URL.createObjectURL(await r.blob());
  const a = document.createElement("a");
  a.href = url; a.download = filename;
  document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 10000);
}
