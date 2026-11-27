// Creates the key that signs release APKs: android/keystore/amantran-release.jks and
// android/keystore.properties (both git-ignored). Run once. Back both files up: Android only
// installs an update over the app if it's signed with the same key.
import { existsSync, mkdirSync, readdirSync, writeFileSync } from "node:fs";
import { randomBytes } from "node:crypto";
import path from "node:path";
import { spawnSync } from "node:child_process";

const props = path.join("android", "keystore.properties");
const store = path.join("android", "keystore", "amantran-release.jks");
if (existsSync(props) || existsSync(store)) {
  console.log("A release key already exists. Keep using it; don't make a new one.");
  process.exit(0);
}

function keytool() {
  const roots = [process.env.JAVA_HOME, "C:/Program Files/Android/openjdk", "C:/Program Files/Android/Android Studio/jbr"];
  for (const root of roots) {
    if (!root || !existsSync(root)) continue;
    const direct = path.join(root, "bin", process.platform === "win32" ? "keytool.exe" : "keytool");
    if (existsSync(direct)) return direct;
    const jdk = readdirSync(root).find((d) => d.startsWith("jdk-"));
    if (jdk) return path.join(root, jdk, "bin", process.platform === "win32" ? "keytool.exe" : "keytool");
  }
  return "keytool";
}

mkdirSync(path.dirname(store), { recursive: true });
const password = randomBytes(24).toString("base64url");
const result = spawnSync(
  keytool(),
  [
    "-genkeypair", "-keystore", store, "-storetype", "PKCS12", "-alias", "amantran",
    "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
    "-dname", "CN=Amantran, O=Amantran, C=IN",
    "-storepass:env", "AMANTRAN_KEY_PASSWORD", "-keypass:env", "AMANTRAN_KEY_PASSWORD",
  ],
  { env: { ...process.env, AMANTRAN_KEY_PASSWORD: password }, stdio: ["ignore", "ignore", "inherit"] },
);
if (result.status !== 0) {
  console.error("keytool failed.");
  process.exit(1);
}
writeFileSync(
  props,
  [
    "# Release signing for Amantran. Keep this file and keystore/ private and backed up.",
    "storeFile=keystore/amantran-release.jks",
    "keyAlias=amantran",
    `storePassword=${password}`,
    `keyPassword=${password}`,
    "",
  ].join("\n"),
);
console.log(`Created ${store} and ${props}. Back both up somewhere safe (not GitHub).`);
