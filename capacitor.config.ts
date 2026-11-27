import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "com.amantran.app",
  appName: "Amantran",
  webDir: "dist",
  android: {
    // Cards are drawn on a canvas and can be large; keep WebView debugging on for the pilot.
    webContentsDebuggingEnabled: true,
  },
};

export default config;
