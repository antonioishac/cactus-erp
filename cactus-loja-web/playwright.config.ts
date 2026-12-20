import { defineConfig } from "@playwright/test";

// Os testes e2e rodam contra um servidor já no ar (ex.: `next start -p 3100`) e o loja-virtual-service com a loja de demonstração.
// E2E_URL muda o alvo; E2E_BROWSER=chrome usa o Chrome em vez do Edge.
export default defineConfig({
  testDir: "tests/e2e",
  timeout: 45_000,
  fullyParallel: false,
  workers: 1,
  reporter: [["list"]],
  use: {
    baseURL: process.env.E2E_URL ?? "http://localhost:3100",
    channel: process.env.E2E_BROWSER ?? "msedge",
    locale: "pt-BR",
    trace: "retain-on-failure",
  },
  projects: [
    { name: "desktop", use: { viewport: { width: 1440, height: 900 } } },
    { name: "mobile", use: { viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true } },
  ],
});
