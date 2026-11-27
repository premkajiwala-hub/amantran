/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Card-reading server, e.g. https://amantran.vercel.app. Empty in local development. */
  readonly VITE_API_BASE?: string;
  /** Optional pilot code built into the APK so relatives don't have to type it. */
  readonly VITE_PILOT_CODE?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
