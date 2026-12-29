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
MONTHS = {"pt": "Janeiro Fevereiro Março Abril Maio Junho Julho Agosto Setembro Outubro Novembro Dezembro".split(),
          "en": "January February March April May June July August September October November December".split()}

# Name, picture and what the mode does, in the order of the app.
MODES = {"pt": [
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
], "en": [
    ("photo", "Photo", "Merges several exposures without you noticing, in 4:3, 16:9, 1:1 or the shape of the screen.", "a giraffe"),
    ("night", "Night", "Up to 12 photos in a row, made into one. Just hold the phone for a few seconds.", "a city at night, by the river"),
    ("portrait", "Portrait", "Blurs what is behind people, with an aperture of your choice from f/1.0 to f/5.6.", "two statues in front of an arch"),
    ("pro", "Pro", "ISO, exposure time, focus and white balance by hand.", "a glass of hot tea at the window"),
    ("macro", "Macro", "Things that are very close. Tells you how near your phone can still focus.", "a green gecko on red wood"),
    ("high", "High resolution", "The largest size of your phone, including those that the app builds from several exposures.", "a brass instrument in front of a bookcase"),
    ("panorama", "Panorama", "Turn slowly in one direction. The parts are joined afterwards.", "a valley with stone houses"),
    ("document", "Document", "Cuts out the sheet, straightens it and evens the light.", "a shopping list on a sheet of paper"),
    ("raw", "RAW", "Stores the sensor data as DNG, and an ordinary photo of the same moment.", "a sunset over a garden"),
    ("video", "Video", "Stabilisation of its own, light and colour without jumps, and light that follows the person.", "a dog lying on the grass"),
    ("provideo", "Pro video", "The manual controls of Pro mode, while recording.", "a wave breaking on the beach"),
    ("timelapse", "Time-lapse", "Minutes become seconds. The finished video lasts about half a minute.", "clouds at sunset"),
    ("slow", "Slow motion", "Shows movement slowly. Missing frames are calculated.", "spray from a wave"),
]}

PAGES = {
    "index.html": {
        "source": "home.html", "path": "", "lang": "pt", "twin": "en/index.html",
        "title": "Precision Cam: aplicação de câmara para Android",
        "description": "Câmara gratuita para Android 6.0 ou mais recente. Junta várias fotografias numa só, reduz o ruído no próprio telemóvel e adapta-se a cada aparelho.",
    },
    "descarregar/index.html": {
        "source": "download.html", "path": "descarregar/", "lang": "pt", "twin": "en/download/index.html",
        "title": "Descarregar a Precision Cam: APK para Android",
        "description": "APK gratuito da Precision Cam, com instruções de instalação, novidades de cada versão, versões anteriores e códigos de verificação SHA-256.",
    },
    "404.html": {
        "source": "404.html", "path": None, "lang": "pt", "twin": "en/index.html",
        "title": "Página não encontrada | Precision Cam",
        "description": "Esta página não existe. Volte ao início ou descarregue a aplicação.",
    },
    "en/index.html": {
        "source": "en/home.html", "path": "en/", "lang": "en", "twin": "index.html",
        "title": "Precision Cam: a camera app for Android",
        "description": "Free camera for Android 6.0 or later. Merges several photos into one, reduces noise on the phone itself and adapts to every device.",
    },
    "en/download/index.html": {
        "source": "en/download.html", "path": "en/download/", "lang": "en", "twin": "descarregar/index.html",
        "title": "Download Precision Cam: APK for Android",
        "description": "Free APK of Precision Cam, with instructions, what is new in each version, earlier versions and SHA-256 checksums.",
    },
}

# What the frame around every page says.
WORDS = {
    "pt": {
        "locale": "pt_PT", "home": BASE, "get": BASE + "descarregar/", "skip": "Saltar para o conteúdo", "main": "Principal",
        "share_alt": "Cinco aparelhos de tamanhos diferentes com a Precision Cam, todos a enquadrar o mesmo pôr-do-sol",
        "modes_id": "modos", "modes_name": "Modos", "phones_id": "telemoveis", "phones_name": "Telemóveis", "privacy_id": "privacidade", "privacy_name": "Privacidade",
        "get_name": "Descarregar", "get_name_version": "Descarregar a versão", "versions_id": "versoes", "versions_name": "Versões anteriores",
        "source_name": "Código-fonte no GitHub", "problem_name": "Comunicar um problema", "other": "en", "other_name": "English",
        "credits": "Os ecrãs são capturas da interface real da aplicação. As fotografias vêm do <a href=\"https://hdrplusdata.org/\">HDR+ Burst Photography Dataset</a> (Hasinoff e outros, 2016), com licença <a href=\"https://creativecommons.org/licenses/by-sa/4.0/deed.pt\">CC BY-SA</a>. Foram reveladas a partir dos dados do sensor e tratadas com o motor da Precision Cam num computador, e estão disponíveis com a mesma licença. Letra National Park, com licença SIL OFL.",
    },
    "en": {
        "locale": "en_GB", "home": BASE + "en/", "get": BASE + "en/download/", "skip": "Skip to the content", "main": "Main",
        "share_alt": "Five devices of different sizes with Precision Cam, all framing the same sunset",
        "modes_id": "camera-modes", "modes_name": "Modes", "phones_id": "phones", "phones_name": "Phones", "privacy_id": "privacy", "privacy_name": "Privacy",
        "get_name": "Download", "get_name_version": "Download version", "versions_id": "versions", "versions_name": "Earlier versions",
        "source_name": "Source code on GitHub", "problem_name": "Report a problem", "other": "pt", "other_name": "Português",
        "credits": "The screens are captures of the app's real interface, in Portuguese; the app speaks English too. The photographs come from the <a href=\"https://hdrplusdata.org/\">HDR+ Burst Photography Dataset</a> (Hasinoff and others, 2016), licensed <a href=\"https://creativecommons.org/licenses/by-sa/4.0/\">CC BY-SA</a>. They were developed from the sensor data and processed with Precision Cam's engine on a computer, and are available under the same licence. Typeface National Park, licensed SIL OFL.",
    },
}


def day(iso, lang="pt"):
    year, month, date = iso.split("-")
    name = MONTHS[lang][int(month) - 1]
    return f"{int(date)} de {name} de {year}" if lang == "pt" else f"{int(date)} {name} {year}"


def megabytes(size, lang="pt"):
    return f"{size / 1_000_000:.1f}".replace(".", "," if lang == "pt" else ".") + " MB"


def told(version, lang):
    """What a version says about itself. The English texts begin with the versions that could be downloaded when the English pages were made."""
    return version if lang == "pt" else version["en"]


def load():
    """versions.json, with the size and the checksum read from the files themselves. A version without a file is history: only its text and checksum stay."""
    data = json.loads((HERE / "versions.json").read_text("utf-8"))
    for version in data["versions"]:
        if "file" not in version:
            continue
        content = (HERE / "apk" / version["file"]).read_bytes()
        version |= {"size": len(content), "sha256": hashlib.sha256(content).hexdigest(), "url": f"{BASE}apk/{version['file']}"}
    return data


def older(versions, lang):
    get, of, gone, more = ("Descarregar", "a versão", "Já não se descarrega", "Novidades e código de verificação") if lang == "pt" else ("Download", "version", "No longer available", "What is new, and the checksum")
    out = []
    for v in versions:
        if lang != "pt" and "en" not in v:
            continue
        text = told(v, lang)
        download = f"""<a class="link-download" href="{v['url']}" download>{get} <span class="hidden">{of} {html.escape(v['name'])}</span> ({megabytes(v['size'], lang)})</a>""" if "file" in v else f'<p class="link-gone">{gone}</p>'
        why = f'<p class="withdrawn">{html.escape(text["withdrawn"])}</p>' if "withdrawn" in text else ""
        changes = "".join(f"<li>{html.escape(c)}</li>" for c in text["changes"])
        out.append(f"""<li class="version" id="v{v['id'].replace('.', '-')}">
  <div class="version-head"><h3>{html.escape(v['name'])}</h3><p><time datetime="{v['date']}">{day(v['date'], lang)}</time></p></div>
  <div class="version-body">{why}<p>{html.escape(text['summary'])}</p>
    <details><summary>{more}</summary><ul>{changes}</ul><p class="hash"><span>SHA-256</span> <code>{v['sha256']}</code></p></details></div>
  {download}
</li>""")
    return "\n".join(out)


def modes(lang):
    out = []
    for i, (key, name, text, scene) in enumerate(MODES[lang]):
        alt = f"Modo {name} da Precision Cam a enquadrar {scene}" if lang == "pt" else f"{name} mode of Precision Cam framing {scene}"
        out.append(f"""<li{' class="on"' if i == 0 else ''}><button type="button" aria-pressed="{'true' if i == 0 else 'false'}"><span class="mode-name">{name}</span> <span class="mode-text">{text}</span></button>
<div class="mode-screen"><div class="device device-d"><img class="full" src="{BASE}assets/img/modo-{key}.webp" alt="{alt}" width="576" height="1248" loading="lazy" decoding="async"></div></div></li>""")
    return "\n".join(out)


def structured(name, page, data):
    latest, lang = data["versions"][0], page["lang"]
    english = lang == "en"
    home, get = ("en/", "en/download/") if english else ("", "descarregar/")
    app = {
        "@type": "MobileApplication", "@id": URL + "#app", "name": "Precision Cam", "url": URL,
        "description": PAGES[home + "index.html"]["description"], "applicationCategory": "MultimediaApplication",
        "operatingSystem": f"Android {data['minimum_android']} " + ("or later" if english else "ou mais recente"), "softwareVersion": latest["name"],
        "datePublished": latest["date"], "fileSize": megabytes(latest["size"], lang), "inLanguage": ["pt", "en"],
        "downloadUrl": URL + "apk/" + latest["file"], "releaseNotes": URL + get,
        "image": URL + "assets/img/icone-512.png", "isAccessibleForFree": True,
        "screenshot": [URL + f"assets/img/modo-{m}.webp" for m in ("photo", "night", "portrait", "pro")],
        "featureList": ["Merging of several exposures", "Noise reduction", "Night mode", "Portrait with adjustable aperture", "Manual controls",
                        "Panorama", "Video stabilisation", "Photo editor", "RAW as DNG"] if english else ["Junção de várias exposições", "Redução de ruído", "Modo Noite", "Retrato com abertura ajustável",
                        "Controlos manuais", "Panorâmica", "Estabilização de vídeo", "Editor de fotografias", "RAW em DNG"],
        "offers": {"@type": "Offer", "price": "0", "priceCurrency": "MZN"},
    }
    if page["path"] == home:
        graph = [{"@type": "WebSite", "@id": URL + "#site", "url": URL, "name": "Precision Cam", "inLanguage": ["pt", "en"]}, app]
    elif page["path"] == get:
        graph = [app, {"@type": "BreadcrumbList", "itemListElement": [
            {"@type": "ListItem", "position": 1, "name": "Precision Cam", "item": URL + home},
            {"@type": "ListItem", "position": 2, "name": WORDS[lang]["get_name"], "item": URL + get}]}]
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
    def values(lang):
        text = told(latest, lang)
        return WORDS[lang] | {
            "lang": lang, "base": BASE, "repository": REPOSITORY, "css": named["sitecss"], "js": named["sitejs"], "android": data["minimum_android"],
            "version": latest["name"], "version_date": day(latest["date"], lang), "version_iso": latest["date"], "version_url": latest["url"],
            "version_size": megabytes(latest["size"], lang), "version_sha": latest["sha256"], "version_summary": html.escape(text["summary"]),
            "version_changes": "".join(f"<li>{html.escape(c)}</li>" for c in text["changes"]),
            "older": older(data["versions"][1:], lang), "modes": modes(lang), "certificate": data["certificate_sha256"],
        }
    both = {lang: values(lang) for lang in WORDS}
    layout = Template((HERE / "pages" / "layout.html").read_text("utf-8"))
    for name, page in PAGES.items():
        words, twin = both[page["lang"]], PAGES[page["twin"]]
        body = Template((HERE / "pages" / page["source"]).read_text("utf-8")).substitute(words)
        head = structured(name, page, data)
        if page["path"] is None:
            head += '<meta name="robots" content="noindex">'
        else:
            head += f'<link rel="canonical" href="{URL}{page["path"]}">'
            # Search engines show each visitor the page in their language. Whoever reads neither gets the English one.
            pair = {page["lang"]: page["path"], twin["lang"]: twin["path"]}
            head += "".join(f'<link rel="alternate" hreflang="{code}" href="{URL}{path}">' for code, path in sorted(pair.items()) + [("x-default", pair["en"])])
            if SEARCH_CONSOLE:
                head += f'<meta name="google-site-verification" content="{html.escape(SEARCH_CONSOLE)}">'
        text = layout.substitute(words | {"title": html.escape(page["title"]), "description": html.escape(page["description"]),
                                           "url": URL + (page["path"] or ""), "head": head, "body": body, "site": URL, "other_url": BASE + (twin["path"] or ""),
                                           "page": "home" if page["path"] == words["home"].removeprefix(BASE) else "inner"})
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
