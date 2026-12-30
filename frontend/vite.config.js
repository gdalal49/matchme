import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Proxy /api calls to the Spring Boot backend during local development.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      "/api": {
        target: process.env.VITE_API_PROXY_TARGET || "http://localhost:8080",
        changeOrigin: true,
      },
    },
  },
});
