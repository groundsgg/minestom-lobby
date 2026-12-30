import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

from build_cinematic_dialogue_pack import ROOT, FONT, build


class CinematicPackTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        root = Path(tmp.name)
        self.base = root / "base.zip"
        self.lobby = root / "lobby.jar"
        self.output = root / "combined.zip"
        self.font = FONT + "hud_below_10_3.json"
        self.texture = "assets/dialogue/textures/font/panel.png"
        self.assets = {
            self.font: json.dumps({"providers": [
                {"type": "bitmap", "file": "dialogue:font/panel.png", "ascent": 94},
                {"type": "space", "advances": {" ": 3}},
            ]}).encode(),
            FONT + "mask.json": b'{"providers":[]}',
            FONT + "spacing.json": b'{"providers":[]}',
            self.texture: b"texture",
        }
        with ZipFile(self.base, "w") as base:
            base.writestr("pack.mcmeta", b"original")

    def write_lobby(self, corrupt=False):
        hashes = {k: hashlib.sha256(v).hexdigest() for k, v in self.assets.items()}
        with ZipFile(self.lobby, "w") as jar:
            jar.writestr(ROOT + "manifest.json", json.dumps({"files": hashes, "pin": "test"}))
            for path, data in self.assets.items():
                jar.writestr(ROOT + path, b"tampered" if corrupt and path == self.texture else data)

    def test_only_cinematic_alias_moves(self):
        self.write_lobby()
        build(self.base, self.lobby, self.output)
        with ZipFile(self.output) as pack:
            self.assertEqual(pack.read("pack.mcmeta"), b"original")
            for path, data in self.assets.items():
                self.assertEqual(pack.read(path), data)
            alias = json.loads(pack.read("assets/grounds/font/cinematic/hud_below_10_3.json"))
            expected = json.loads(self.assets[self.font])
            expected["providers"][0]["ascent"] = 30
            self.assertEqual(alias, expected)

    def test_invalid_texture_fails_before_output(self):
        self.write_lobby(corrupt=True)
        with self.assertRaisesRegex(ValueError, "texture hash"):
            build(self.base, self.lobby, self.output)
        self.assertFalse(self.output.exists())
