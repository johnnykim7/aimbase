// CR-202 BIZ-303, BIZ-304: 채팅창 한 벌을 버전 폴더(/widget/v<version>/)로 올린다.
// 버전 폴더는 소비앱이 무결성 값을 붙여 쓰는 주소라 올린 뒤에는 바꾸지 않는다. 그래서 이미 있는 번호면 빌드도 하지 않고 멈춘다.
import { createHash } from "node:crypto";
import { execFileSync } from "node:child_process";
import { copyFileSync, existsSync, mkdirSync, readdirSync, readFileSync, statSync, writeFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const pkgDir = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const staticWidgetDir = resolve(pkgDir, "../../backend/platform-core/src/main/resources/static/widget");
const { version } = JSON.parse(readFileSync(join(pkgDir, "package.json"), "utf8"));

if (!/^\d+\.\d+\.\d+$/.test(version)) {
  console.error(`package.json 의 version(${version}) 이 메이저.마이너.패치 숫자 형식이 아닙니다.`);
  process.exit(1);
}

const target = join(staticWidgetDir, `v${version}`);
if (existsSync(target)) {
  console.error(`이미 있는 버전입니다(v${version}). package.json 의 version 을 올리세요.`);
  process.exit(1);
}

execFileSync("npm", ["run", "build"], { cwd: pkgDir, stdio: "inherit" });

const dist = join(pkgDir, "dist");
// /widget/v1/ 로 옮기는 묶음(build.gradle.kts copyWidgetBundle)과 같다: 맨 위 js 전부와 타입 파일.
// iframe 방식 연결 스크립트는 같은 폴더의 전용 페이지를 끼우므로(CR-203) 그 페이지도 담는다. 빌드 결과가 아니라 /widget/v1/ 에 둔 글이다.
const copies = readdirSync(dist)
  .filter((n) => n.endsWith(".js") && statSync(join(dist, n)).isFile())
  .map((n) => [join(dist, n), n]);
copies.push([join(dist, "index.d.ts"), "aimbase-chat.d.ts"]);
copies.push([join(staticWidgetDir, "v1", "frame.html"), "frame.html"]);

mkdirSync(target, { recursive: true });
const files = [];
for (const [from, to] of copies.sort((a, b) => a[1].localeCompare(b[1]))) {
  copyFileSync(from, join(target, to));
  const body = readFileSync(join(target, to));
  files.push({ name: to, bytes: body.length, sha384: createHash("sha384").update(body).digest("base64") });
}

// 소비앱이 읽는 시각이라 한국 시각에 +09:00 을 붙인다
const createdAt = new Date(Date.now() + 9 * 3600 * 1000).toISOString().replace(/\.\d{3}Z$/, "+09:00");
writeFileSync(
  join(target, "manifest.json"),
  JSON.stringify({ version, created_at: createdAt, files }, null, 2) + "\n",
);

const loader = files.find((f) => f.name === "aimbase-chat.umd.global.js");
console.log(`v${version} 을 올렸습니다: ${target}`);
console.log(`파일 ${files.length}개. 첫 파일 무결성 값 sha384-${loader?.sha384 ?? "(로더 없음)"}`);
