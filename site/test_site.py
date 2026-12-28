"""The website must be complete, findable and truthful about its downloads before it is published."""
import hashlib
import json
import re
import struct
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ElementTree
import zipfile
from html.parser import HTMLParser
from pathlib import Path

SITE = Path(__file__).resolve().parent
sys.path.insert(0, str(SITE))
import build  # noqa: E402

VOID = {"meta", "link", "img", "input", "br", "path", "circle", "rect", "hr"}
# Spellings of the 1990 agreement or of Brazil, which the site does not use.
WRONG = re.compile(r"\b(projet\w+|objet\w+|diret\w+|direç\w+|atual\w*|ativ\w+|ação|ações|seleç\w+|proteç\w+|correç\w+|ótim\w+|otimiz\w+|exceç\w+|"
                   r"exat\w+|eletr\w+|setor\w*|telas?|arquivos?|celular\w*|aplicativos?|usuári\w+|baixar|salvar|deletar|câmera\w*|você\w*)\b", re.I)


class Page(HTMLParser):
    def __init__(self, text):
        super().__init__()
        self.open, self.ids, self.links, self.sources, self.images, self.headings = [], [], [], [], [], []
        self.meta, self.text, self.title, self.json, self.canonical = {}, [], "", "", None
        self.feed(text)

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag not in VOID:
            self.open.append(tag)
        if "id" in a:
            self.ids.append(a["id"])
        if tag == "a":
            self.links.append(a["href"])
        if tag == "link":
            self.sources.append(a["href"])
            if a["rel"] == "canonical":
                self.canonical = a["href"]
        if tag in ("img", "script") and "src" in a:
            self.sources.append(a["src"])
        for part in a.get("srcset", "").split(","):
            if part.strip():
                self.sources.append(part.split()[0])
        if tag == "img":
            self.images.append(a)
        if tag == "meta":
            self.meta[a.get("name") or a.get("property")] = a.get("content")
        if re.fullmatch("h[1-6]", tag):
            self.headings.append(int(tag[1]))

    def handle_startendtag(self, tag, attrs):
        self.handle_starttag(tag, attrs)
        if tag not in VOID:
            self.open.pop()

    def handle_endtag(self, tag):
        assert self.open and self.open[-1] == tag, f"</{tag}> closes {self.open[-1:]}"
        self.open.pop()

    def handle_data(self, data):
        if self.open and self.open[-1] == "title":
            self.title += data
        elif self.open and self.open[-1] == "script":
            self.json += data
        else:
            self.text.append(data)


class SiteTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.folder = tempfile.TemporaryDirectory()
        cls.out = build.build(Path(cls.folder.name) / "dist")
        cls.pages = {name: Page((cls.out / name).read_text("utf-8")) for name in build.PAGES}
        cls.data = json.loads((SITE / "versions.json").read_text("utf-8"))

    @classmethod
    def tearDownClass(cls):
        cls.folder.cleanup()

    def target(self, address):
        path, _, anchor = address.removeprefix(build.URL).removeprefix(build.BASE).partition("#")
        return self.out / (path + "index.html" if path == "" or path.endswith("/") else path), anchor

    def test_every_internal_address_exists(self):
        for name, page in self.pages.items():
            for address in page.links + page.sources:
                if address.startswith("#"):
                    self.assertIn(address[1:], page.ids)
                    continue
                if address.startswith("https://") and not address.startswith(build.URL):
                    continue
                self.assertTrue(address.startswith((build.BASE, build.URL)), f"{name}: {address}")
                file, anchor = self.target(address)
                self.assertTrue(file.is_file(), f"{name}: {address}")
                if anchor:
                    self.assertIn(anchor, self.pages[file.relative_to(self.out).as_posix()].ids, address)
        for name in re.findall(r"url\(([^)]+)\)", next(self.out.glob("assets/site.*.css")).read_text("utf-8")):
            self.assertTrue(self.target(name)[0].is_file(), name)

    def test_pages_can_be_found_and_shared(self):
        titles, descriptions = set(), set()
        for name, page in self.pages.items():
            self.assertEqual(page.open, [], name)
            self.assertEqual(len(page.ids), len(set(page.ids)), name)
            self.assertLessEqual(len(page.title), 60, name)
            self.assertLessEqual(len(page.meta["description"]), 160, name)
            titles.add(page.title)
            descriptions.add(page.meta["description"])
            self.assertEqual(page.headings.count(1), 1, name)
            self.assertTrue(all(b <= a + 1 for a, b in zip(page.headings, page.headings[1:])), f"{name}: {page.headings}")
            self.assertTrue(self.target(page.meta["og:image"])[0].is_file())
            for image in page.images:
                self.assertIn("alt", image)
                self.assertTrue(image["width"] and image["height"])
        self.assertEqual(len(titles), len(self.pages))
        self.assertEqual(len(descriptions), len(self.pages))
        self.assertEqual(self.pages["404.html"].meta["robots"], "noindex")
        listed = [e.text for e in ElementTree.parse(self.out / "sitemap.xml").iter("{http://www.sitemaps.org/schemas/sitemap/0.9}loc")]
        self.assertEqual(listed, [p.canonical for p in self.pages.values() if p.canonical])

    def test_structured_data_names_the_latest_download(self):
        for name in ("index.html", "descarregar/index.html", "en/index.html", "en/download/index.html"):
            app = next(e for e in json.loads(self.pages[name].json)["@graph"] if e["@type"] == "MobileApplication")
            self.assertEqual(app["softwareVersion"], self.data["versions"][0]["name"])
            for address in [app["downloadUrl"], app["image"], *app["screenshot"]]:
                self.assertTrue(self.target(address)[0].is_file(), address)
            self.assertNotIn("aggregateRating", app)

    def test_downloads_are_real_and_carry_their_checksum(self):
        page = (self.out / "descarregar/index.html").read_text("utf-8")
        dates = [v["date"] for v in self.data["versions"]]
        self.assertEqual(dates, sorted(dates, reverse=True))
        self.assertGreater(len(dates), 1)
        self.assertEqual({p.name for p in (SITE / "apk").iterdir()}, {v["file"] for v in self.data["versions"] if "file" in v})
        # The five newest can be downloaded, except what was withdrawn. What came before is history: its text and checksum stay.
        offered = [v for v in self.data["versions"] if "withdrawn" not in v]
        self.assertEqual([i < 5 for i in range(len(offered))], ["file" in v for v in offered])
        for v in self.data["versions"]:
            if "withdrawn" in v:
                self.assertNotIn("file", v); self.assertIn(v["withdrawn"], page); self.assertIn("withdrawn", v.get("en", v))
        for v in self.data["versions"]:
            if "file" not in v:
                self.assertRegex(v["sha256"], r"^[0-9a-f]{64}$")
                self.assertIn(v["sha256"], page)
                continue
            file = self.out / "apk" / v["file"]
            self.assertIn(hashlib.sha256(file.read_bytes()).hexdigest(), page)
            self.assertIn(f'href="{build.BASE}apk/{v["file"]}" download', page)
            with zipfile.ZipFile(file) as apk:
                self.assertIn("AndroidManifest.xml", apk.namelist())
            self.assertEqual(self.certificate(file), self.data["certificate_sha256"], v["file"])

    def test_installed_apps_learn_about_the_latest_version(self):
        text = (self.out / "versao.json").read_text("utf-8")
        latest = self.data["versions"][0]; apk = (self.out / "apk" / latest["file"]).read_bytes()
        self.assertLess(len(text), 4096)
        self.assertEqual(json.loads(text), {"version": latest["name"], "minimum_sdk": 23, "bytes": len(apk), "sha256": hashlib.sha256(apk).hexdigest()})
        self.assertRegex(self.data["versions"][0]["name"], r"^\d+\.\d+\.\d+$")
        source = (SITE.parent / "app/src/main/kotlin/com/precisioncam/app/UpdateCheck.kt").read_text("utf-8")
        self.assertIn(f'"{build.URL}"', source)
        self.assertIn('"versao.json"', source)
        self.assertIn('"descarregar/"', source)

    @staticmethod
    def certificate(file):
        """The signer's certificate, from the APK signature scheme v2 block. All versions must install over each other."""
        content = file.read_bytes()
        directory = struct.unpack_from("<I", content, content.rindex(b"PK\5\6") + 16)[0]
        assert content[directory - 16:directory] == b"APK Sig Block 42"
        size = struct.unpack_from("<Q", content, directory - 24)[0]
        at, end = directory - size, directory - 24
        while at < end:
            length, kind = struct.unpack_from("<QI", content, at)
            if kind == 0x7109871A:
                # signers > signer > signed data > digests, certificates > certificate; each behind its length.
                part = at + 12 + 4 + 4 + 4
                digests = struct.unpack_from("<I", content, part)[0]
                first = part + 4 + digests + 4
                return hashlib.sha256(content[first + 4:first + 4 + struct.unpack_from("<I", content, first)[0]]).hexdigest()
            at += 8 + length
        raise AssertionError("No v2 signature")

    def test_every_page_exists_in_both_languages(self):
        for name, page in build.PAGES.items():
            text = (self.out / name).read_text("utf-8")
            self.assertIn(f'<html lang="{page["lang"]}">', text)
            twin = build.PAGES[page["twin"]]
            self.assertNotEqual(twin["lang"], page["lang"])
            if page["path"] is None:
                continue
            self.assertEqual(twin["twin"], name)
            pairs = dict(re.findall(r'<link rel="alternate" hreflang="([^"]+)" href="([^"]+)">', text))
            english = page if page["lang"] == "en" else twin
            self.assertEqual(pairs, {page["lang"]: build.URL + page["path"], twin["lang"]: build.URL + twin["path"], "x-default": build.URL + english["path"]})
        # Words that only one of the two languages has, to catch a text that was forgotten.
        for name, page in self.pages.items():
            words = " ".join(page.text + [page.title, page.meta["description"], page.meta["og:image:alt"]] + [i["alt"] for i in page.images])
            other = r"\b(the|with|your|and)\b" if build.PAGES[name]["lang"] == "pt" else r"\b(uma|fotografias?|não|dos|das?|para|com|telemóve\w+)\b"
            self.assertEqual(re.findall(other, words.replace("HDR+ Burst Photography Dataset", ""), re.I), [], name)
        for v in self.data["versions"]:
            if "file" in v:
                self.assertEqual(len(v["en"]["changes"]), len(v["changes"]), v["name"])

    def test_the_text_keeps_to_one_spelling(self):
        for name, page in self.pages.items():
            text = " ".join(page.text + [page.title, page.meta["description"]] + [i["alt"] for i in page.images])
            self.assertEqual(WRONG.findall(text), [], name)


if __name__ == "__main__":
    unittest.main()
