"""Makes the phone's pictures from the desktop's: boards, stones and icons. Run after a theme changes."""
import json
import pathlib

from PIL import Image

HERE = pathlib.Path(__file__).parent
ASSETS = HERE.parent / 'src/main/resources/assets'
THEMES = HERE.parent / 'src/main/resources/themes'
OUT = HERE / 'web/themes'
BOARD, STONE = 1200, 192


def stone(source, target):
    image = Image.open(source).convert('RGBA')
    if image.width > STONE:
        image = image.resize((STONE, STONE), Image.LANCZOS)
    image.save(target, quality=90, method=6)


def default():
    folder = OUT / 'default'
    folder.mkdir(parents=True, exist_ok=True)
    # the desktop repeats this picture over the board
    tile = Image.open(ASSETS / 'board.png').convert('RGB')
    board = Image.new('RGB', (BOARD, BOARD))
    for x in range(0, BOARD, tile.width):
        for y in range(0, BOARD, tile.height):
            board.paste(tile, (x, y))
    board.save(folder / 'board.jpg', quality=82, optimize=True)
    stone(ASSETS / 'black0.png', folder / 'black0.webp')
    stone(ASSETS / 'white0.png', folder / 'white0.webp')
    return {'black': 1, 'white': 1, 'falloff': 0}


def bundled(name):
    folder = OUT / name.lower()
    folder.mkdir(parents=True, exist_ok=True)
    theme = json.loads((THEMES / name / 'theme.txt').read_text())
    board = Image.open(THEMES / name / 'board.jpg').convert('RGB').resize((BOARD, BOARD), Image.LANCZOS)
    board.save(folder / 'board.jpg', quality=82, optimize=True)
    counts = {'falloff': theme.get('light-falloff', 0)}
    for colour in ('black', 'white'):
        files = theme.get(f'{colour}-stone-variants') or [f'{colour}.png']
        for i, file in enumerate(files):
            stone(THEMES / name / file, folder / f'{colour}{i}.webp')
        counts[colour] = len(files)
    return counts


def icons():
    folder = HERE / 'web/icons'
    folder.mkdir(exist_ok=True)
    logo = Image.open(ASSETS / 'logo.png').convert('RGBA')
    # phones cut their own corners, so the logo's rounded card fills the whole square
    page = Image.new('RGBA', logo.size, '#ead7b0')
    page.alpha_composite(logo)
    page = page.crop((24, 24, 488, 488)).convert('RGB')
    for size in (180, 192, 512):
        page.resize((size, size), Image.LANCZOS).save(folder / f'icon-{size}.png', optimize=True)


if __name__ == '__main__':
    print('default', default())
    for theme_name in ('Hon-kaya', 'Shin-kaya', 'Bamboo'):
        print(theme_name.lower(), bundled(theme_name))
    icons()
