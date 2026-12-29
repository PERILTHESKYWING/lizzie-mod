/**
 * Draws the pictures of the front page: node docs/readme/make.mjs [name ...]
 *
 * It needs Playwright. The screens of the app are in source/ (the app at 1440x900, twice as sharp, look "misty
 * valley", a made-up game). Everything else is drawn here, so a changed button or word is a changed line of this file.
 * The small signs in source/*.svg are Bootstrap Icons (MIT), phone-address.svg is the phone app's address as a QR code.
 * GitHub shows a picture as wide as the page says there, on a phone at most 340 pixels: `shown` is that width, and
 * check() fails when words would be smaller than 13 pixels.
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, readFileSync, rmSync } from 'node:fs';
import { createRequire } from 'node:module';
import { dirname, extname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { WORDS } from './words.mjs';

const HERE = dirname(fileURLToPath(import.meta.url));
const ROOT = join(HERE, '../..');
const SMALLEST = 13;

const TYPES = { '.webp': 'image/webp', '.jpg': 'image/jpeg', '.png': 'image/png', '.svg': 'image/svg+xml', '.ttf': 'font/ttf' };
const data = (path) => `data:${TYPES[extname(path)]};base64,${readFileSync(join(ROOT, path)).toString('base64')}`;
const own = (name) => data(`docs/readme/source/${name}`);
const icon = (name) => readFileSync(join(HERE, 'source', `${name}.svg`), 'utf8').replace(/ (width|height|class)="[^"]*"/g, '');

const STYLE = `
@font-face { font-family: Barlow; font-weight: 500; src: url(${data('src/main/resources/fonts/BarlowSemiCondensed-Medium.ttf')}); }
@font-face { font-family: Barlow; font-weight: 700; src: url(${data('src/main/resources/fonts/BarlowSemiCondensed-Bold.ttf')}); }
* { box-sizing: border-box; margin: 0; }
html, body { background: transparent; }
body { font: 500 28px/1.2 Barlow, sans-serif; color: #24382f; }
b { font-weight: 700; }
svg { fill: currentColor; display: block; }
#p { position: relative; overflow: hidden; }
.card { background: #f7f3e6; border-radius: 28px; }
.button { background: #2c6e49; color: #fbf8ee; border-radius: 22px; box-shadow: inset 0 -7px 0 #1f5337; font-weight: 700; display: flex; align-items: center; justify-content: center; }

/* a step: a drawing with its number, and what to do */
.step { width: 480px; height: 470px; }
.step .art { position: absolute; left: 0; right: 0; top: 0; height: 322px; background: #dfe8d6; overflow: hidden; }
.step .no { position: absolute; left: 20px; top: 286px; width: 72px; height: 72px; border-radius: 50%; background: #24382f; color: #fbf8ee; font: 700 42px/70px Barlow; text-align: center; border: 0; }
.step .say { position: absolute; left: 110px; right: 18px; top: 334px; height: 124px; display: flex; align-items: center; font-size: 32px; line-height: 1.17; }
.step .say b { color: #1f5d3c; }
.win { position: absolute; background: #fffefa; border-radius: 16px; box-shadow: 0 0 0 3px #b9c6b1; }
.bar { height: 46px; background: #eef1e8; border-radius: 16px 16px 0 0; display: flex; align-items: center; padding: 0 18px; font-size: 25px; font-weight: 700; color: #4d5f55; }
.here { outline: 7px solid #eda921; outline-offset: 3px; border-radius: 12px; }
.hand { position: absolute; width: 62px; height: 62px; }
.file { text-align: center; font-size: 25px; line-height: 1.1; font-weight: 700; }
.key { display: inline-block; min-width: 120px; padding: 0 18px; height: 88px; border-radius: 16px; background: #fffefa; box-shadow: inset 0 -8px 0 #cfd6c6, 0 0 0 3px #b9c6b1; font: 700 40px/78px Barlow; text-align: center; }
`;

/** The arrow of a mouse, pointing at x, y. */
const hand = (x, y) => `<svg class="hand" style="left:${x}px;top:${y}px" viewBox="0 0 24 24"><path d="M4 2l15 11.2-6.6.9 3.7 6.9-3 1.6-3.7-7L4.600 20z" fill="#24382f" stroke="#fff" stroke-width="1.6" stroke-linejoin="round"/></svg>`;
/** A finger, for the phone, its tip at x, y. */
const finger = (x, y) => `<svg style="position:absolute;left:${x - 38}px;top:${y - 4}px;color:#24382f;overflow:visible" width="92" height="92" viewBox="0 0 16 16">${icon('finger').replace(/<\/?svg[^>]*>/g, '').replace('<path', '<path stroke="#fff" stroke-width="1.6" stroke-linejoin="round" paint-order="stroke"')}</svg>`;
const zip = (size = 96) => `<svg width="${size}" height="${size}" viewBox="0 0 24 24"><path d="M5 2h10l5 5v15H5z" fill="#f2c45a"/><path d="M15 2l5 5h-5z" fill="#d79a28"/><path d="M9 2h3v2H9zm1.500 2h3v2h-3zM9 6h3v2H9zm1.500 2h3v2h-3zM9 10h3v5H9z" fill="#7c5a18"/></svg>`;
const folder = (size = 96) => `<svg width="${size}" height="${size}" viewBox="0 0 24 24"><path d="M2 5h7l2 2.500h11V20H2z" fill="#d79a28"/><path d="M2 9h20v11H2z" fill="#f2c45a"/></svg>`;
const app = (size = 96) => `<img src="${data('packaging/icons/app-icon-1024.png')}" width="${size}" height="${size}" style="display:block">`;
const board = (color, size) => `<svg width="${size}" viewBox="0 0 120 70"><rect x="4" y="12" width="108" height="46" rx="6" fill="${color}"/><rect x="0" y="4" width="6" height="62" rx="2" fill="#6b7b71"/><rect x="24" y="58" width="60" height="7" fill="#e0b040"/><circle cx="36" cy="35" r="17" fill="#fbf8ee"/><circle cx="82" cy="35" r="17" fill="#fbf8ee"/>${[36, 82].map((x) => [0, 60, 120, 180, 240, 300].map((a) => `<path transform="rotate(${a} ${x} 35)" d="M${x} 35q5-8 1-14" stroke="${color}" stroke-width="4" fill="none"/>`).join('')).join('')}</svg>`;

const step = (no, say, art) => ({ html: `<div class="card step" id="p"><div class="art">${art}</div><div class="no">${no}</div><div class="say"><span>${say}</span></div></div>`, shown: 250 });

/** One of the big buttons that start a download. */
const choice = (w, name, about, picture, download, size) => ({
  html: `<div class="card" id="p" style="width:480px;height:430px;padding:26px;text-align:center">
    <div style="height:112px;display:flex;align-items:center;justify-content:center">${picture}</div>
    <div style="font-size:${name.length > 14 ? 45 : 54}px;font-weight:700;line-height:1.1;margin-top:12px;white-space:nowrap">${name}</div>
    <div style="font-size:31px;height:46px;color:#46594f">${about}</div>
    <div class="button" style="height:106px;font-size:46px;gap:16px;margin-top:14px">
      <svg width="44" height="44" viewBox="0 0 24 24"><path d="M10 2h4v9h5l-7 8-7-8h5zM4 20h16v2.600H4z"/></svg>${download}</div>
    <div style="font-size:27px;color:#46594f;margin-top:12px">${size}</div></div>`,
  shown: 250,
});

const feature = (w, [title, about], shot) => ({
  html: `<div class="card" id="p" style="width:800px;height:560px">
    <div style="font-size:50px;font-weight:700;line-height:1.1;padding:26px 34px 0">${title}</div>
    <div style="font-size:30px;padding:6px 34px 0;color:#46594f">${about}</div>
    <div style="position:absolute;left:0;right:0;bottom:0;height:412px;background:url(${own(shot)}) top center/cover"></div></div>`,
  shown: 390,
});

const platform = (name, picture) => ({
  html: `<div class="button" id="p" style="width:330px;height:132px;font-size:52px;gap:20px;border-radius:30px;box-shadow:inset 0 -9px 0 #1f5337"><div style="width:60px">${icon(picture)}</div>${name}</div>`,
  shown: 170,
});

function pictures(w) {
  const x = (label, more = '') => `<div style="padding:7px 16px;${more}">${label}</div>`;
  const appName = 'LizzieYzy Next';
  return {
    hero: {
      html: `<div id="p" style="width:1000px;height:540px;border-radius:28px;background:url(${data('src/main/resources/assets/xianjing/misty-peaks.jpg')}) 0 38%/cover">
        <div style="position:absolute;left:0;top:0;bottom:0;width:480px;padding:52px 0 0 46px">
          <div style="font-size:96px;font-weight:700;line-height:1;letter-spacing:-1px">LizzieYzy</div>
          <div style="font-size:48px;font-weight:700;line-height:1.12;margin-top:16px">${w.hero}</div></div>
        <div style="position:absolute;left:48px;bottom:44px;display:flex;gap:30px;color:#fbf8ee">${['windows', 'apple', 'tux', 'phone'].map((one) => `<div style="width:54px">${icon(one)}</div>`).join('')}</div>
        <div style="position:absolute;left:440px;top:70px;width:900px;border-radius:14px;overflow:hidden;box-shadow:0 0 0 5px #24382f"><img src="${own('app.webp')}" width="900" style="display:block"></div>
        <div style="position:absolute;left:398px;top:282px;width:206px;border-radius:28px;overflow:hidden;box-shadow:0 0 0 9px #1c2b24;background:#fbfbfb;padding-top:14px"><img src="${own('phone.webp')}" width="206" style="display:block"></div></div>`,
      shown: 340, big: true,
    },
    'go-windows': platform('Windows', 'windows'),
    'go-mac': platform('Mac', 'apple'),
    'go-linux': platform('Linux', 'tux'),
    'go-phone': platform(w.phone, 'phone'),

    'get-nvidia': choice(w, 'NVIDIA', w.fastest, board('#5b9a1f', 176), w.download, '2.0 GB'),
    'get-amd-intel': choice(w, w.amdIntel, w.fast, board('#c4483a', 176), w.download, '0.6 GB'),
    'get-any': choice(w, w.dontKnow, w.anyPc, `<div style="font:700 112px/112px Barlow;color:#2c6e49">?</div>`, w.download, '0.5 GB'),
    'get-linux-card': choice(w, w.graphicsCard, w.anyCard, board('#3b72a8', 176), w.download, '0.4 GB'),
    'get-linux-any': choice(w, w.dontKnow, w.anyPc, `<div style="font:700 112px/112px Barlow;color:#2c6e49">?</div>`, w.download, '0.2 GB'),
    'get-apple-chip': choice(w, w.appleChip, w.appleChipMeans, `<div style="width:92px;height:92px;border-radius:18px;background:#24382f;color:#fbf8ee;font:700 40px/92px Barlow">M1+</div>`, w.download, '0.5 GB'),
    'get-intel-chip': choice(w, w.intelChip, w.intelChipMeans, `<div style="width:92px;height:92px;border-radius:18px;background:#3b72a8;color:#fbf8ee;font:700 34px/92px Barlow">Intel</div>`, w.download, '0.5 GB'),

    'card-1': step(1, w.pressKeys, `<div style="position:absolute;left:0;right:0;top:46px;text-align:center"><span class="key">Ctrl</span> <span style="font-size:44px">+</span> <span class="key">Shift</span><div style="height:18px"></div><span style="font-size:44px">+</span> <span class="key">Esc</span></div>`),
    'card-2': step(2, w.clickPerformance, `<div class="win" style="left:36px;top:34px;width:470px;height:300px"><div class="bar">${w.taskManager}</div>
        <div style="padding:14px 22px;font-size:32px;line-height:58px">${w.processes}<br><span class="here" style="background:#e3efdc;padding:4px 14px;margin-left:-14px;font-weight:700;white-space:nowrap"><svg style="display:inline-block;vertical-align:-6px;margin-right:10px" width="34" height="34" viewBox="0 0 24 24"><path d="M3 3h18v18H3z" fill="none" stroke="currentColor" stroke-width="2.4"/><path d="M6 13h3l2-5 3 9 2-4h2" fill="none" stroke="currentColor" stroke-width="2.2"/></svg>${w.performance}</span></div></div>${hand(268, 178)}`),
    'card-3': step(3, w.readGpu, `<div class="win" style="left:36px;top:34px;width:470px;height:300px"><div class="bar">${w.performance}</div>
        <div style="padding:10px 22px;font-size:31px;line-height:46px;color:#7b897f">CPU<br>${w.memory}</div>
        <div class="here" style="position:absolute;left:14px;top:158px;width:372px;background:#e3efdc;padding:10px 14px;line-height:38px;font-size:31px"><b>GPU</b><br><b>NVIDIA</b> GeForce RTX</div></div>`),

    'windows-1': step(1, w.extract, `<div class="file" style="position:absolute;left:18px;top:56px;width:150px"><div style="width:110px;margin:0 auto 8px">${zip(110)}</div>LizzieYzy-<br>Windows-…</div>
        <div class="win" style="left:176px;top:40px;width:284px;padding:12px 8px;font-size:31px">${x(w.menuOpen)}${x(w.menuExtract, 'background:#e3efdc;font-weight:700;margin:6px;padding:7px 10px;white-space:nowrap').replace('<div', '<div class="here"')}${x(w.menuCopy)}${x(w.menuDelete)}</div>${hand(384, 142)}`),
    'windows-2': step(2, w.openFolder, `<div class="win" style="left:30px;top:34px;width:420px;height:300px"><div class="bar">LizzieYzy-Windows</div>
        <div class="file here" style="position:absolute;left:112px;top:72px;width:196px;padding:8px 0 10px"><div style="width:116px;margin:0 auto">${folder(116)}</div>${appName}</div></div>${hand(258, 176)}`),
    'windows-3': step(3, w.openApp, `<div class="win" style="left:30px;top:34px;width:420px;height:300px"><div class="bar">${appName}</div>
        <div class="file" style="position:absolute;left:20px;top:78px;width:100px;color:#7b897f">${folder(92)}app</div><div class="file" style="position:absolute;left:300px;top:78px;width:100px;color:#7b897f">${folder(92)}runtime</div>
        <div class="file here" style="position:absolute;left:126px;top:66px;width:170px;padding:10px 0 10px"><div style="width:112px;margin:0 auto 6px">${app(112)}</div>${appName}</div></div>${hand(238, 170)}`),
    'windows-4': step(1, w.moreInfo, `<div style="position:absolute;left:30px;top:30px;width:420px;height:320px;background:#1769b0;color:#fff;padding:24px 28px"><div style="font-size:37px;font-weight:700;line-height:1.1">${w.protected}</div>
        <div class="here" style="display:inline-block;font-size:33px;text-decoration:underline;margin-top:34px;padding:2px 10px">${w.moreInfoLink}</div></div>${hand(188, 212)}`),
    'windows-5': step(2, w.runAnyway, `<div style="position:absolute;left:30px;top:30px;width:420px;height:320px;background:#1769b0;color:#fff;padding:24px 28px"><div style="font-size:37px;font-weight:700;line-height:1.1">${w.protected}</div>
        <div style="position:absolute;left:28px;top:172px;display:flex;gap:26px;font-size:32px;line-height:62px;text-align:center"><div class="here" style="background:#fff;color:#1769b0;font-weight:700;padding:0 16px;white-space:nowrap">${w.runAnywayButton}</div><div style="border:3px solid #fff;line-height:56px;padding:0 12px;white-space:nowrap">${w.dontRun}</div></div></div>${hand(206, 252)}`),

    'chip-1': step(1, w.appleMenu, `<div style="position:absolute;left:22px;right:22px;top:26px;height:310px;border-radius:16px;background:#bcd0b4;box-shadow:0 0 0 3px #b9c6b1"></div>
        <div style="position:absolute;left:22px;right:22px;top:26px;height:58px;border-radius:16px 16px 0 0;background:#fffefa;display:flex;align-items:center;gap:30px;padding:0 18px;font-size:30px;font-weight:700"><span class="here" style="width:42px;padding:2px 4px">${icon('apple')}</span>Finder</div>
        <div class="win" style="left:34px;top:98px;width:330px;padding:12px 8px;font-size:31px">${x(w.aboutMac, 'background:#e3efdc;font-weight:700;margin:6px;padding:7px 10px').replace('<div', '<div class="here"')}${x(w.systemSettings)}${x('App Store…')}</div>${hand(282, 138)}`),
    'chip-2': step(2, w.readChip, `<div class="win" style="left:24px;top:28px;width:432px;height:128px;padding:16px 24px;font-size:32px;line-height:48px"><b>${w.chip}</b> &nbsp; Apple <b>M3</b><div style="color:#1f5d3c;font-weight:700">→ ${w.appleChip}</div></div>
        <div class="win" style="left:24px;top:172px;width:432px;height:128px;padding:16px 24px;font-size:32px;line-height:48px"><b>${w.processor}</b> &nbsp; <b>Intel</b> Core i5<div style="color:#1f5d3c;font-weight:700">→ ${w.intelChip}</div></div>`),
    'mac-1': step(1, w.openDmg, `<div class="file" style="position:absolute;left:105px;top:48px;width:270px"><div style="width:130px;height:130px;margin:0 auto 12px;position:relative"><svg width="130" height="130" viewBox="0 0 24 24"><rect x="2" y="4" width="20" height="16" rx="3" fill="#c9d2c6"/><rect x="2" y="14" width="20" height="6" rx="2.500" fill="#93a298"/><circle cx="18" cy="17" r="1.100" fill="#7ae0a0"/></svg><div style="position:absolute;left:39px;top:26px">${app(52)}</div></div><span class="here" style="padding:3px 12px;font-size:29px">LizzieYzy-Mac-…</span></div>${hand(262, 136)}`),
    'mac-2': step(2, w.dragApp, `<div class="win" style="left:24px;top:30px;width:432px;height:262px"><div class="bar">${appName}</div>
        <div class="file" style="position:absolute;left:22px;top:72px;width:150px"><div style="width:112px;margin:0 auto 8px">${app(112)}</div>${appName}</div>
        <svg style="position:absolute;left:176px;top:104px" width="92" height="56" viewBox="0 0 92 56"><path d="M4 22h50V4l34 24-34 24V34H4z" fill="#eda921"/></svg>
        <div class="file here" style="position:absolute;left:276px;top:66px;width:142px;padding:8px 0"><div style="width:106px;margin:0 auto;position:relative">${folder(106)}<b style="position:absolute;left:36px;top:44px;font-size:42px;line-height:1;color:#7c5a18">A</b></div>${w.applications}</div></div>`),
    'mac-3': step(3, w.openFromApplications, `<div class="win" style="left:30px;top:34px;width:420px;height:300px"><div class="bar">${w.applications}</div>
        <div class="file here" style="position:absolute;left:126px;top:66px;width:170px;padding:10px 0 10px"><div style="width:112px;margin:0 auto 6px">${app(112)}</div>${appName}</div></div>${hand(238, 170)}`),
    'mac-4': step(1, w.clickDone, `<div class="win" style="left:70px;top:12px;width:340px;height:296px;text-align:center;padding:12px 20px"><div style="width:58px;margin:0 auto">${app(58)}</div><div style="font-size:29px;font-weight:700;line-height:1.1;margin:4px 0 14px">${w.notOpened}</div>
        <div class="here" style="background:#e3efdc;font-weight:700;font-size:31px;line-height:54px">${w.done}</div><div style="background:#eef1e8;border-radius:12px;font-size:28px;line-height:48px;margin-top:16px;color:#5f6f66">${w.toTrash}</div></div>${hand(306, 174)}`),
    'mac-5': step(2, w.privacy, `<div class="win" style="left:30px;top:30px;width:420px;height:300px"><div class="bar">${w.settings}</div>
        <div style="padding:12px 24px;font-size:31px;line-height:56px">${w.general}<br><span class="here" style="background:#e3efdc;padding:5px 12px;margin-left:-12px;font-weight:700;white-space:nowrap">${w.privacySecurity}</span><br>${w.desktop}</div></div>${hand(280, 180)}`),
    'mac-6': step(3, w.openAnyway, `<div class="win" style="left:30px;top:30px;width:420px;height:268px"><div class="bar">${w.privacySecurity}</div>
        <div style="padding:18px 24px;font-size:30px;line-height:1.2">${w.wasBlocked}</div><div class="here" style="position:absolute;left:24px;bottom:22px;background:#e3efdc;font-weight:700;font-size:32px;line-height:58px;padding:0 20px">${w.openAnywayButton}</div></div>${hand(226, 258)}`),

    'phone-1': step(1, w.scan, `<div style="position:absolute;left:104px;top:22px;width:272px;height:272px;background:#fff;border-radius:16px;padding:16px">${icon('phone-address')}</div>`),
    'phone-2': step(2, w.share, `<div class="win here" style="left:24px;top:88px;width:92px;height:92px;padding:15px;color:#2c6e49"><svg viewBox="0 0 24 24"><path d="M12 1l5 5-1.500 1.500L13 5v10h-2V5L8.500 7.500 7 6zM5 9h4v2H7v9h10v-9h-2V9h4v13H5z"/></svg></div>
        <svg style="position:absolute;left:130px;top:118px" width="34" height="34" viewBox="0 0 34 34"><path d="M2 12h14V2l16 15-16 15V22H2z" fill="#eda921"/></svg>
        <div class="win" style="left:178px;top:36px;width:284px;padding:12px 8px;font-size:29px">${x(w.copyLink)}${x(w.addHome, 'background:#e3efdc;font-weight:700;margin:6px;padding:9px 8px;white-space:nowrap').replace('<div', '<div class="here"')}${x(w.bookmark)}</div>${finger(414, 158)}`),
    'phone-3': step(3, w.openIcon, `<div style="position:absolute;left:120px;top:26px;width:240px;height:330px;border-radius:40px 40px 0 0;background:#2c6e49;box-shadow:0 0 0 12px #1c2b24"><div class="file" style="position:absolute;left:52px;top:62px;width:136px;color:#fff;font-size:28px"><div class="here" style="width:112px;height:112px;margin:0 auto 14px;border-radius:26px">${app(112)}</div>Lizzie</div></div>${finger(284, 118)}`),

    'first-1': step(1, w.openGame, `<div style="position:absolute;left:30px;top:30px;width:420px;height:310px;border-radius:16px;background:#2c4137;box-shadow:0 0 0 3px #b9c6b1"></div>
        <div style="position:absolute;left:46px;top:44px;font-size:31px;color:#fbf8ee;font-weight:700"><span class="here" style="padding:2px 14px;display:inline-block">${w.menuFile}</span></div>
        <div class="win" style="left:46px;top:106px;width:260px;padding:12px 8px;font-size:31px">${x(w.menuOpen, 'background:#e3efdc;font-weight:700;margin:6px;padding:7px 10px').replace('<div', '<div class="here"')}${x(w.menuSave)}</div>${hand(236, 148)}`),
    'first-2': step(2, w.pressSpace, `<div style="position:absolute;left:40px;right:40px;top:104px;text-align:center"><span class="key" style="width:100%">${w.space}</span></div>`),
    'first-3': step(3, w.blueCircle, `<div style="position:absolute;inset:0;background:url(${own('best-move.webp')}) -257px -309px/1237px"></div>`),

    'can-best-move': feature(w, w.canBestMove, 'best-move.webp'),
    'can-grill-me': feature(w, w.canGrillMe, 'grill-me.webp'),
    'can-coach': feature(w, w.canCoach, 'ai-coach.webp'),
    'can-practice': feature(w, w.canPractice, 'practice.webp'),
    'can-fights': feature(w, w.canFights, 'fights.webp'),
    'can-progress': feature(w, w.canProgress, 'progress.webp'),
  };
}

/** Fails when words would be too small to read as GitHub shows the picture, or do not fit. */
const check = (page, name, picture) => page.evaluate(({ picture: { shown, big }, smallest }) => {
  const box = document.querySelector('#p').getBoundingClientRect();
  const wrong = [];
  const walker = document.createTreeWalker(document.querySelector('#p'), NodeFilter.SHOW_TEXT);
  while (walker.nextNode()) {
    const text = walker.currentNode.textContent.trim();
    if (!text || walker.currentNode.parentElement.closest('svg')) continue;
    const size = parseFloat(getComputedStyle(walker.currentNode.parentElement).fontSize) * shown / box.width;
    if (size < smallest - 0.05) wrong.push(`"${text}" is ${size.toFixed(1)} px`);
    const range = document.createRange();
    range.selectNodeContents(walker.currentNode);
    for (const r of range.getClientRects()) if (!big && (r.left < 0 || r.right > box.right - 6)) wrong.push(`"${text}" is cut off`);
  }
  for (const say of document.querySelectorAll('.say span')) if (say.offsetHeight > 124) wrong.push(`"${say.textContent}" is too long`);
  return wrong;
}, { picture, smallest: SMALLEST }).then((wrong) => wrong.map((one) => `${name}: ${one}`));

function playwright() {
  const places = [import.meta.url, `${execFileSync('npm', ['root', '-g'], { encoding: 'utf8' }).trim()}/x.js`];
  for (const place of places) try { return createRequire(place)('playwright'); } catch { /* the next place */ }
  throw new Error('Playwright is missing: npm install -g playwright');
}

const only = process.argv.slice(2);
const browser = await playwright().chromium.launch();
const wrong = [];
const target = join(HERE, 'pictures');
mkdirSync(target, { recursive: true });
const page = await browser.newPage({ viewport: { width: 1100, height: 700 }, deviceScaleFactor: 2 });
for (const [name, picture] of Object.entries(pictures(WORDS))) {
  if (only.length && !only.includes(name)) continue;
  await page.setContent(`<style>${STYLE}</style>${picture.html}`);
  await page.evaluate(() => document.fonts.ready);
  wrong.push(...await check(page, name, picture));
  const png = join(target, `${name}.png`);
  await page.locator('#p').screenshot({ path: png, omitBackground: true });
  execFileSync('convert', [png, '-quality', '84', '-define', 'webp:method=6', '-define', 'webp:alpha-quality=90', png.replace('.png', '.webp')]);
  rmSync(png);
}
await browser.close();
for (const one of wrong) console.log(one);
process.exit(wrong.length ? 1 : 0);
