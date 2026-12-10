import React from "react";
import { createRoot } from "react-dom/client";
import { HashRouter } from "react-router-dom";
import "leaflet/dist/leaflet.css";
import { AppProvider } from "./auth.jsx";
import App from "./App.jsx";
import "./styles.css";

// HashRouter : fonctionne derrière la Gateway / Spring Boot sans règle de redirection côté serveur.
createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    <HashRouter><AppProvider><App /></AppProvider></HashRouter>
  </React.StrictMode>
);
if ("serviceWorker" in navigator) navigator.serviceWorker.register("/sw.js").catch(() => {});
