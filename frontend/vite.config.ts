import { defineConfig, type ProxyOptions } from "vite";
import react from "@vitejs/plugin-react";
const proxy: Record<string, ProxyOptions> = {
  "/api": {
    target: "http://127.0.0.1:8080",
    configure(server) {
      // Normalize only requests from Vite's own loopback aliases.
      server.on("proxyReq", (out, req) => {
        const host = req.headers.host;
        if (
          (host === "[::1]:5173" || host === "127.0.0.1:5173") &&
          req.headers.origin === "http://" + host
        ) {
          out.setHeader("origin", "http://localhost:5173");
        }
      });
    },
  },
};
export default defineConfig({
  plugins: [react()],
  server: { proxy, strictPort: true },
  preview: { proxy },
});
