/** Lizzie's boards and stones. The pictures are made by make_images.py from the desktop's. */
export const THEMES = {
  default: { name: 'Default', black: 1, white: 1, falloff: 0 },
  'hon-kaya': { name: 'Hon-kaya', black: 4, white: 8, falloff: 0.05 },
  'shin-kaya': { name: 'Shin-kaya', black: 1, white: 3, falloff: 0.05 },
  bamboo: { name: 'Bamboo', black: 1, white: 3, falloff: 0.05 },
};

const picture = (src) => new Promise((yes, no) => {
  const image = new Image();
  image.onload = () => yes(image);
  image.onerror = () => no(new Error('The board pictures could not be loaded.'));
  image.src = src;
});

export async function load(key) {
  const theme = THEMES[key] || THEMES.default;
  const folder = `themes/${THEMES[key] ? key : 'default'}`;
  const stones = (colour) => Promise.all(Array.from({ length: theme[colour] }, (_, i) => picture(`${folder}/${colour}${i}.webp`)));
  const [board, black, white] = await Promise.all([picture(`${folder}/board.jpg`), stones('black'), stones('white')]);
  return { board, black, white, falloff: theme.falloff };
}
