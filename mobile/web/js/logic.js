import '../logic/files.js';

/**
 * Lizzie's own code for the phone, made from the desktop's (mobile/logic), and the files it reads. Which
 * ones is found in the code when it is made, so a new tool of the desktop has what it needs here, too.
 */

/** The pictures of Progress and of the boss fights are many and large, and wait until they open. */
const LATER = '/assets/progress/';
const BOSSES = '/assets/boss/';
/** The desktop's fonts by the names the pages use, see Font of mobile/logic; another one keeps its own. */
const FACES = {
  'BarlowSemiCondensed-Medium': ['Lizzie Study', { weight: '500' }],
  'BarlowSemiCondensed-Bold': ['Lizzie Study', { weight: '700' }],
  'YujiSyuku-Plates': ['Lizzie Plates', {}],
  'MaShanZheng-Names': ['Lizzie Names', { unicodeRange: 'U+2E80-2FDF, U+3400-9FFF, U+F900-FAFF' }],
};
/** Letters for names in Chinese: a file of 4 MB, which the browser fetches when there is such a name. */
const NAMES = '/fonts/MaShanZheng-Names.ttf';
let loading = null;
let names = null;

export function logic() {
  loading ||= import('../logic/logic.js').catch((error) => {
    loading = null;
    throw error;
  });
  return loading;
}

async function text(path) {
  const files = globalThis.lizzieFiles ||= {};
  if (path in files) return;
  const answer = await fetch(`logic${path}`);
  if (!answer.ok) throw new Error('A part of Lizzie could not be loaded.');
  files[path] = await answer.text();
}

async function picture(path) {
  const pictures = globalThis.lizziePictures ||= {};
  if (path in pictures) return;
  const image = new Image();
  image.src = `logic${path}`;
  await image.decode();
  pictures[path] = image;
}

async function font(path) {
  const file = path.slice('/fonts/'.length).replace(/\.\w+$/, '');
  const [family, how] = FACES[file] || [file, {}];
  const face = new FontFace(family, `url(logic${path})`, how);
  document.fonts.add(face);
  if (path === NAMES) names = face.loaded;
  else await face.load();
}

function bring(path) {
  if (path.startsWith('/fonts/')) return font(path);
  return /\.(png|jpg|gif|webp)$/.test(path) ? picture(path) : text(path);
}

/** What the tools read from Lizzie's jar. */
export function files() {
  return Promise.all(globalThis.lizzieBrought.filter((path) => !path.startsWith(LATER) && !path.startsWith(BOSSES)).map(bring));
}

/** What Progress needs besides that; `arrived` is called once the letters of Chinese names are there. */
export function pictures(arrived) {
  if (names) names.then(arrived, () => {});
  return Promise.all(globalThis.lizzieBrought.filter((path) => path.startsWith(LATER)).map(bring));
}

/** The paintings of the boss fights. */
export function bosses() {
  return Promise.all(globalThis.lizzieBrought.filter((path) => path.startsWith(BOSSES)).map(bring));
}
