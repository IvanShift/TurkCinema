"""Build two independent searchable sites from the GitHub guides and validate local links."""

from html.parser import HTMLParser
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
OUT = ROOT / "build" / "site"
REPO = "https://github.com/IvanShift/TurkCinema"
URL = "https://ivanshift.github.io/TurkCinema/"
TOPICS = (
    ("Начало работы", "Getting started", ("install", "controls", "home", "settings")),
    ("Каталог", "Catalogue", ("search", "posters", "episodes")),
    ("Библиотека", "Library", ("favorites", "alerts", "intervals", "history")),
    ("Просмотр", "Playback", ("players", "preferences", "intro")),
    ("Настройки", "Settings", ("network", "storage", "backup", "updates")),
    ("Помощь", "Help", ("diagnostics", "troubleshooting", "privacy")),
)


def put(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text.rstrip() + "\n", encoding="utf-8")


def read(name):
    return (DOCS / name).read_text(encoding="utf-8")


def github_link(match):
    """Open source code on GitHub. Only explicitly selected manuals go into the site."""
    path = match.group(1)
    target = ROOT / path
    if not target.exists() or not target.resolve().is_relative_to(ROOT):
        raise ValueError(f"Missing repository path {path}")
    kind = "tree" if target.is_dir() else "blob"
    return f"]({REPO}/{kind}/main/{path})"


def anchor(title):
    """GitHub derives the address of a heading from its text."""
    return re.sub(r"[^\w -]", "", title.lower()).replace(" ", "-")


def build(lang):
    ru = lang == "ru"
    suffix = ".ru.md" if ru else ".md"
    base = ROOT / "build" / "guides" / lang
    docs = base / "content"
    shutil.copytree(DOCS / "assets", docs / "assets", dirs_exist_ok=True)
    sections = re.split(r"^## (?!#)", read("GUIDE" + suffix), flags=re.M)
    # Skip the Markdown-only language links and table of contents.
    intro = sections[0].split("\n\n", 2)[2].strip()
    sections = [section.strip().split("\n", 1) for section in sections[2:]]
    slugs = [slug for _, _, ids in TOPICS for slug in ids]
    if len(sections) != len(slugs):
        raise ValueError("Every guide chapter needs one navigation entry")
    pages = {anchor(title): f"{slug}.md" for (title, _), slug in zip(sections, slugs)}
    sections = iter(sections)
    install = "Установить" if ru else "Install"
    controls = "Управление" if ru else "Controls"
    label = "Руководство" if ru else "Guide"
    overview = "Обзор" if ru else "Overview"
    download = "Скачать APK" if ru else "Download APK"
    pitch = ("Турецкие сериалы с четырёх сайтов в одном приложении. Выберите сериал на телевизоре, "
             "сохраните его в избранном и продолжайте с последней серии." if ru else
             "Browse Turkish series from four sites in one app. Save your shows and pick up where "
             "you left off with a TV remote or touch controls.")
    cards = []
    nav = [{overview: "index.md"}]
    for title_ru, title_en, ids in TOPICS:
        links = []
        for slug in ids:
            title, body = next(sections)
            if slug == "privacy":
                body = re.sub(r"(?m)^\[.*?\]\(#.*?\).*$", "", body)
            # Chapters link to each other by heading on GitHub and by page on the site.
            body = re.sub(r"\]\(#([^)]+)\)", lambda link: f"]({pages[link.group(1)]})", body)
            picture = {"home": "simple", "episodes": "episodes"}.get(slug)
            if picture:
                body += f"\n\n![{title}](assets/{lang}-{picture}.jpg)"
            put(docs / f"{slug}.md", f"# {title}\n{body}")
            links.append({title: f"{slug}.md"})
        category = title_ru if ru else title_en
        nav.append({category: links})
        cards.append(f"- **{category}**\n\n" + " · ".join(
            f"    [{title}]({path})" if i == 0 else f"[{title}]({path})"
            for i, link in enumerate(links) for title, path in link.items()))
    dev = []
    for prefix, slug in (("DEVELOPMENT", "development"), ("SOURCES", "sources")):
        text = read(prefix + suffix)
        title = text.splitlines()[0][2:]
        text = re.sub(r"(?m)^\[.*?\]\((?:SOURCES|DEVELOPMENT).*?$", "", text)
        text = re.sub(r"\]\(\.\./([^)]+)\)", github_link, text)
        put(docs / f"{slug}.md", text)
        dev.append({title: f"{slug}.md"})
    nav.append({"Разработка" if ru else "Development": dev})
    put(docs / "index.md", f"""# Turk Cinema

{pitch}

[{download}]({REPO}/releases/latest){{ .md-button .md-button--primary }}
[{install}](install.md){{ .md-button }}
[{controls}](controls.md){{ .md-button }}

![Turk Cinema · Android 9](assets/{lang}-home.png)

{intro}

## {label} {{ #guide }}

""" + "\n\n".join(cards))
    config = {
        "site_name": f"Turk Cinema · {label}", "site_url": URL + lang + "/",
        "site_description": intro.split("\n")[0], "repo_url": REPO, "repo_name": "IvanShift/TurkCinema",
        "docs_dir": "content", "nav": nav, "theme": {
            "name": "material", "language": lang, "font": False, "logo": "assets/logo.svg",
            "favicon": "assets/logo.svg", "features": ["navigation.footer", "navigation.top",
            "navigation.sections", "navigation.tracking", "search.highlight", "content.code.copy"],
            "palette": [
                {"scheme": "slate", "primary": "custom", "toggle": {"icon": "material/weather-sunny",
                 "name": "Светлая тема" if ru else "Light theme"}},
                {"scheme": "default", "primary": "custom", "toggle": {"icon": "material/weather-night",
                 "name": "Тёмная тема" if ru else "Dark theme"}},
            ],
        },
        "plugins": [{"search": {"lang": ["ru", "en"] if ru else ["en"]}}],
        "markdown_extensions": ["attr_list", "tables", "pymdownx.superfences", "pymdownx.highlight"],
        "extra_css": ["assets/guide.css"],
        "extra": {"alternate": [{"name": name, "link": f"/TurkCinema/{code}/", "lang": code}
                                for name, code in (("Русский", "ru"), ("English", "en"))]},
    }
    path = base / "mkdocs.yml"
    put(path, json.dumps(config, ensure_ascii=False))
    subprocess.run([sys.executable, "-m", "mkdocs", "build", "--strict", "-f", str(path),
                    "--site-dir", str(OUT / lang)], check=True)
    # The theme needs locale roots in the head for sitemap discovery. Only the
    # visible language switcher should link directly to a translated chapter.
    for chapter in (OUT / lang).glob("*/index.html"):
        html = chapter.read_text(encoding="utf-8")
        for item in config["extra"]["alternate"]:
            root = item["link"]
            source = f'<a href="{root}" hreflang='
            if source not in html:
                raise ValueError(f"Missing language selector for {root} in {chapter}")
            html = html.replace(source, f'<a href="{root}{chapter.parent.name}/" hreflang=')
        put(chapter, html)


class Links(HTMLParser):
    def __init__(self, path):
        super().__init__()
        self.path = path

    def handle_starttag(self, tag, attrs):
        at = dict(attrs)
        url = at.get("src" if tag in ("img", "script") else "href", "")
        parts = urlsplit(url)
        if not parts.path or parts.netloc or parts.scheme:
            return
        target = unquote(parts.path)
        path = OUT / target[len("/TurkCinema/"):] if target.startswith("/TurkCinema/") else self.path.parent / target
        if not path.exists() or not path.resolve().is_relative_to(OUT):
            raise ValueError(f"Broken link {url} on {self.path}")


if __name__ == "__main__":
    for locale in ("ru", "en"):
        build(locale)
    put(OUT / "index.html", """<!doctype html>
<html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Turk Cinema · Русский / English</title>
<style>body{font:1.2rem system-ui;background:#101922;color:white;text-align:center;padding:10vh 1em}a{color:#6cf0c2}</style>
<h1>Turk Cinema</h1><a href="ru/">Русский</a> · <a href="en/">English</a>
<script>location.replace((navigator.language.startsWith("ru") ? "ru/" : "en/") + location.hash)</script>
</html>""")
    pages = list(OUT.rglob("*.html"))
    for page in pages:
        Links(page).feed(page.read_text(encoding="utf-8"))
    print(f"Checked local links on {len(pages)} pages")
