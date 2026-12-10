import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Le build est écrit directement là où Spring Boot sert les fichiers statiques.
export default defineConfig({
  plugins: [react()],
  build: { outDir: "../src/main/resources/static", emptyOutDir: true }
});