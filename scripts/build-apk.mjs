// Builds the native Android app with Gradle.
//   node scripts/build-apk.mjs            debug APK   -> apk/amantran-debug.apk
//   node scripts/build-apk.mjs --release  signed APK  -> apk/amantran-v<version>.apk
//   node scripts/build-apk.mjs --test     runs the unit tests only
// Finds the Android SDK and a Java 21 JDK in their usual Windows/macOS/Linux places
// when ANDROID_HOME / JAVA_HOME aren't set.
import { copyFileSync, existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from "node:fs";
import { homedir, platform } from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { spawnSync } from "node:child_process";

const win = platform() === "win32";
process.chdir(path.resolve(path.dirname(fileURLToPath(import.meta.url)), ".."));

function firstExisting(paths) {
  return paths.find((p) => p && existsSync(p));
}

const sdk = firstExisting([
  process.env.ANDROID_HOME,
  process.env.ANDROID_SDK_ROOT,
  "D:/Android/Sdk",
  path.join(process.env.LOCALAPPDATA ?? "", "Android/Sdk"),
  path.join(homedir(), "Library/Android/sdk"),
  path.join(homedir(), "Android/Sdk"),
]);
if (!sdk) {
  console.error("Android SDK not found. Install Android Studio or set ANDROID_HOME.");
  process.exit(1);
}

function findJdk() {
  if (process.env.JAVA_HOME && existsSync(process.env.JAVA_HOME)) return process.env.JAVA_HOME;
  const roots = ["C:/Program Files/Android/openjdk", "C:/Program Files/Android/Android Studio/jbr"];
  for (const root of roots) {
    if (!existsSync(root)) continue;
    if (existsSync(path.join(root, "bin"))) return root;
    const jdk21 = readdirSync(root).find((d) => d.startsWith("jdk-21"));
    if (jdk21) return path.join(root, jdk21);
  }
  return undefined;
}
const jdk = findJdk();

const localProps = path.join("android", "local.properties");
if (!existsSync(localProps)) {
  writeFileSync(localProps, `sdk.dir=${sdk.replace(/\\/g, "/")}\n`);
}

// Java on Windows talks to the Gradle daemon through a local socket file; a long temp path
// makes that fail with "Unable to establish loopback connection", so use a short folder.
const socketDir = path.resolve("android", ".sock");
mkdirSync(socketDir, { recursive: true });

const env = {
  ...process.env,
  ANDROID_HOME: sdk,
  // Some networks time out on IPv6 when Gradle downloads itself.
  GRADLE_OPTS: `${process.env.GRADLE_OPTS ?? ""} -Djava.net.preferIPv4Stack=true`.trim(),
  JAVA_TOOL_OPTIONS: `${process.env.JAVA_TOOL_OPTIONS ?? ""} -Djdk.net.unixdomain.tmpdir=${socketDir.replace(/\\/g, "/")}`.trim(),
};
if (jdk) env.JAVA_HOME = jdk;
console.log(`Android SDK: ${sdk}\nJava: ${jdk ?? "(from PATH)"}`);

const release = process.argv.includes("--release");
const testOnly = process.argv.includes("--test");
if (release && !existsSync(path.join("android", "keystore.properties"))) {
  console.error("No release key yet. Run: node scripts/make-release-key.mjs");
  process.exit(1);
}

const gradlew = path.resolve("android", win ? "gradlew.bat" : "gradlew");
const task = testOnly ? "testDebugUnitTest" : release ? "assembleRelease" : "assembleDebug";
const args = [task, "--console=plain"];
// Windows runs .bat files through cmd.exe; the arguments are fixed, so nothing needs escaping.
const result = win
  ? spawnSync("cmd.exe", ["/d", "/c", gradlew, ...args], { cwd: "android", env, stdio: "inherit" })
  : spawnSync(gradlew, args, { cwd: "android", env, stdio: "inherit" });
if (result.status !== 0) process.exit(result.status ?? 1);
if (testOnly) {
  console.log("\nAll unit tests passed.");
  process.exit(0);
}

mkdirSync("apk", { recursive: true });
// The app's version is set in android/app/build.gradle.kts (versionName).
const gradleFile = readFileSync(path.join("android", "app", "build.gradle.kts"), "utf8");
const version = gradleFile.match(/versionName\s*=\s*"([^"]+)"/)?.[1] ?? "0.0.0";
const kind = release ? "release" : "debug";
const out = path.join("apk", release ? `amantran-v${version}.apk` : "amantran-debug.apk");
copyFileSync(path.join("android", "app", "build", "outputs", "apk", kind, `app-${kind}.apk`), out);
console.log(`\nBuilt ${out}`);
