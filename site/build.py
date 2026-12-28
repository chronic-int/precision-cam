#!/usr/bin/env python3
"""Builds the website into site/dist from pages/, assets/, apk/ and versions.json. Standard library only.

    python3 site/build.py            build
    python3 site/build.py --serve    build and show it at http://localhost:8000/precision-cam/
"""
import argparse
import hashlib
import html
import json
import re
import shutil
from pathlib import Path
from string import Template

HERE = Path(__file__).resolve().parent
URL = "https://chronic-int.github.io/precision-cam/"
BASE = "/precision-cam/"
REPOSITORY = "https://github.com/chronic-int/precision-cam"
# The code of Google Search Console, when the owner has one: the content of its google-site-verification tag.
SEARCH_CONSOLE = "x5ukCnFILYtE2RcPQM5yo8ho4OYpoOGihVE7eMRIUuM"
MONTHS = "Janeiro Fevereiro Março Abril Maio Junho Julho Agosto Setembro Outubro Novembro Dezembro".split()

# Name, picture and what the mode does, in the order of the app.
MODES = [
    ("photo", "Foto", "Junta várias exposições sem que dê por isso, em 4:3, 16:9, 1:1 ou no formato do ecrã.", "uma girafa"),
    ("night", "Noite", "Até 12 fotografias seguidas numa só. Basta segurar o telemóvel uns segundos.", "uma cidade à noite, junto ao rio"),
    ("portrait", "Retrato", "Desfoca o fundo atrás das pessoas, com abertura à escolha de f/1.0 a f/5.6.", "duas estátuas em frente de um arco"),
    ("pro", "Pro", "ISO, tempo de exposição, foco e balanço de brancos à mão.", "um copo de chá quente à janela"),
    ("macro", "Macro", "Objectos muito perto. Diz a que distância o seu telemóvel ainda foca.", "uma osga verde sobre madeira vermelha"),
    ("high", "Alta resolução", "O maior tamanho do seu telemóvel, incluindo os que a aplicação constrói com várias exposições.", "um instrumento de latão diante de uma estante"),
    ("panorama", "Panorâmica", "Rode devagar numa direcção. As partes são juntadas depois.", "um vale com casas de pedra"),
    ("document", "Documento", "Recorta a folha, endireita-a e uniformiza a luz.", "uma lista de compras numa folha de papel"),
    ("raw", "RAW", "Guarda os dados do sensor em DNG e uma fotografia normal do mesmo momento.", "um pôr-do-sol sobre um jardim"),
    ("video", "Vídeo", "Estabilização própria, luz e cor sem saltos, e luz que segue a pessoa.", "um cão deitado na relva"),
    ("provideo", "Vídeo Pro", "Os controlos manuais do modo Pro, a gravar.", "uma onda a rebentar na praia"),
    ("timelapse", "Intervalos", "Minutos passam a segundos. O vídeo final dura cerca de meio minuto.", "nuvens ao pôr-do-sol"),
    ("slow", "Câmara lenta", "Mostra o movimento devagar. Onde faltam imagens, são calculadas.", "salpicos de uma onda"),
]

PAGES = {
    "index.html": {
        "source": "home.html", "path": "",
        "title": "Precision Cam: aplicação de câmara para Android",
        "description": "Câmara gratuita para Android 6.0 ou mais recente. Junta várias fotografias numa só, reduz o ruído no próprio telemóvel e adapta-se a cada aparelho.",
    },
    "descarregar/index.html": {
        "source": "download.html", "path": "descarregar/",
        "title": "Descarregar a Precision Cam: APK para Android",
        "description": "APK gratuito da Precision Cam, com instruções de instalação, novidades de cada versão, versões anteriores e códigos de verificação SHA-256.",
    },
    "404.html": {
        "source": "404.html", "path": None,
        "title": "Página não encontrada | Precision Cam",
        "description": "Esta página não existe. Volte ao início ou descarregue a aplicação.",
    },
}


def day(iso):
    year, month, date = iso.split("-")
    return f"{int(date)} de {MONTHS[int(month) - 1]} de {year}"


def megabytes(size):
    return f"{size / 1_000_000:.1f}".replace(".", ",") + " MB"


def load():
    """versions.json, with the size and the checksum read from the files themselves. A version without a file is history: only its text and checksum stay."""
    data = json.loads((HERE / "versions.json").read_text("utf-8"))
    for version in data["versions"]:
        if "file" not in version:
            continue
        content = (HERE / "apk" / version["file"]).read_bytes()
        version |= {"size": len(content), "sha256": hashlib.sha256(content).hexdigest(), "url": f"{BASE}apk/{version['file']}"}
    return data


def older(versions):
    out = []
    for v in versions:
        download = f"""<a class="link-download" href="{v['url']}" download>Descarregar <span class="hidden">a versão {html.escape(v['name'])}</span> ({megabytes(v['size'])})</a>""" if "file" in v else '<p class="link-gone">Já não se descarrega</p>'
        changes = "".join(f"<li>{html.escape(c)}</li>" for c in v["changes"])
        out.append(f"""<li class="version" id="v{v['id'].replace('.', '-')}">
  <div class="version-head"><h3>{html.escape(v['name'])}</h3><p><time datetime="{v['date']}">{day(v['date'])}</time></p></div>
  <div class="version-body"><p>{html.escape(v['summary'])}</p>
    <details><summary>Novidades e código de verificação</summary><ul>{changes}</ul><p class="hash"><span>SHA-256</span> <code>{v['sha256']}</code></p></details></div>
  {download}
</li>""")
    return "\n".join(out)


def modes():
    out = []
    for i, (key, name, text, scene) in enumerate(MODES):
        out.append(f"""<li{' class="on"' if i == 0 else ''}><button type="button" aria-pressed="{'true' if i == 0 else 'false'}"><span class="mode-name">{name}</span> <span class="mode-text">{text}</span></button>
<div class="mode-screen"><div class="device device-d"><img class="full" src="{BASE}assets/img/modo-{key}.webp" alt="Modo {name} da Precision Cam a enquadrar {scene}" width="576" height="1248" loading="lazy" decoding="async"></div></div></li>""")
    return "\n".join(out)


def structured(name, page, data):
    latest = data["versions"][0]
    app = {
        "@type": "MobileApplication", "@id": URL + "#app", "name": "Precision Cam", "url": URL,
        "description": PAGES["index.html"]["description"], "applicationCategory": "MultimediaApplication",
        "operatingSystem": f"Android {data['minimum_android']} ou mais recente", "softwareVersion": latest["name"],
        "datePublished": latest["date"], "fileSize": megabytes(latest["size"]), "inLanguage": "pt",
        "downloadUrl": URL + "apk/" + latest["file"], "releaseNotes": URL + "descarregar/",
        "image": URL + "assets/img/icone-512.png", "isAccessibleForFree": True,
        "screenshot": [URL + f"assets/img/modo-{m}.webp" for m in ("photo", "night", "portrait", "pro")],
        "featureList": ["Junção de várias exposições", "Redução de ruído", "Modo Noite", "Retrato com abertura ajustável",
                        "Controlos manuais", "Panorâmica", "Estabilização de vídeo", "Editor de fotografias", "RAW em DNG"],
        "offers": {"@type": "Offer", "price": "0", "priceCurrency": "MZN"},
    }
    if name == "index.html":
        graph = [{"@type": "WebSite", "@id": URL + "#site", "url": URL, "name": "Precision Cam", "inLanguage": "pt"}, app]
    elif name.startswith("descarregar"):
        graph = [app, {"@type": "BreadcrumbList", "itemListElement": [
            {"@type": "ListItem", "position": 1, "name": "Precision Cam", "item": URL},
            {"@type": "ListItem", "position": 2, "name": "Descarregar", "item": URL + "descarregar/"}]}]
    else:
        return ""
    text = json.dumps({"@context": "https://schema.org", "@graph": graph}, ensure_ascii=False, separators=(",", ":"))
    return '<script type="application/ld+json">' + text.replace("</", "<\\/") + "</script>"


def build(out):
    data = load()
    latest = data["versions"][0]
    if out.exists():
        shutil.rmtree(out)
    shutil.copytree(HERE / "assets", out / "assets")
    (out / "apk").mkdir()
    for v in (v for v in data["versions"] if "file" in v):
        shutil.copy2(HERE / "apk" / v["file"], out / "apk")
    # Styles and scripts carry their content's hash, so a visitor never mixes an old one with a new page.
    named = {}
    for name in ("site.css", "site.js"):
        content = (HERE / "assets" / name).read_bytes()
        stem, suffix = name.split(".")
        named[stem + suffix] = f"{BASE}assets/{stem}.{hashlib.sha256(content).hexdigest()[:10]}.{suffix}"
        (out / "assets" / name).unlink()
        (out / named[stem + suffix][len(BASE):]).write_bytes(content.replace(b"{BASE}", BASE.encode()))
    values = {
        "base": BASE, "repository": REPOSITORY, "css": named["sitecss"], "js": named["sitejs"], "android": data["minimum_android"],
        "version": latest["name"], "version_date": day(latest["date"]), "version_iso": latest["date"], "version_url": latest["url"],
        "version_size": megabytes(latest["size"]), "version_sha": latest["sha256"], "version_summary": html.escape(latest["summary"]),
        "version_changes": "".join(f"<li>{html.escape(c)}</li>" for c in latest["changes"]),
        "older": older(data["versions"][1:]), "modes": modes(), "certificate": data["certificate_sha256"],
    }
    layout = Template((HERE / "pages" / "layout.html").read_text("utf-8"))
    for name, page in PAGES.items():
        body = Template((HERE / "pages" / page["source"]).read_text("utf-8")).substitute(values)
        head = structured(name, page, data)
        if page["path"] is None:
            head += '<meta name="robots" content="noindex">'
        else:
            head += f'<link rel="canonical" href="{URL}{page["path"]}">'
            if SEARCH_CONSOLE:
                head += f'<meta name="google-site-verification" content="{html.escape(SEARCH_CONSOLE)}">'
        text = layout.substitute(values | {"title": html.escape(page["title"]), "description": html.escape(page["description"]),
                                           "url": URL + (page["path"] or ""), "head": head, "body": body, "site": URL,
                                           "page": "home" if name == "index.html" else "inner"})
        target = out / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(re.sub(r"\n\s*\n+", "\n", text), "utf-8")
    entries = "".join(f"<url><loc>{URL}{p['path']}</loc><lastmod>{latest['date']}</lastmod></url>" for p in PAGES.values() if p["path"] is not None)
    (out / "sitemap.xml").write_text(f'<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">{entries}</urlset>\n', "utf-8")
    # Installed apps read this once a day to tell their owners about a new version, and compare the file with it when they fetch it.
    (out / "versao.json").write_text(json.dumps({"version": latest["name"], "minimum_sdk": data["minimum_sdk"], "bytes": latest["size"], "sha256": latest["sha256"]}) + "\n", "utf-8")
    (out / "robots.txt").write_text(f"User-agent: *\nAllow: /\nSitemap: {URL}sitemap.xml\n", "utf-8")
    return out


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, default=HERE / "dist")
    parser.add_argument("--serve", action="store_true")
    options = parser.parse_args()
    result = build(options.out.resolve())
    print(f"Built {sum(1 for f in result.rglob('*') if f.is_file())} files in {result}")
    if options.serve:
        import functools
        import http.server

        class Handler(http.server.SimpleHTTPRequestHandler):
            def translate_path(self, path):
                return super().translate_path(path.removeprefix(BASE.rstrip("/")) or "/")
        http.server.ThreadingHTTPServer(("127.0.0.1", 8000), functools.partial(Handler, directory=str(result))).serve_forever()
