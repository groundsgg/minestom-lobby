"""Combine a cinematic pack and the Lobby SDK's HUD without changing ordinary dialogue fonts."""

import argparse
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = "grounds-dialogue/grounds-26.3/"
FONT = "assets/dialogue/font/"
# The 26.4.1 action bar sits 68 GUI pixels above the bottom. Leave room for the hint.
OFFSET = 64


def build(base: Path, lobby: Path, output: Path) -> None:
    with ZipFile(lobby) as jar, ZipFile(base) as original:
        manifest = json.loads(jar.read(ROOT + "manifest.json"))
        entries = {}
        required = {FONT + name for name in ("hud_below_10_3.json", "spacing.json", "mask.json")}
        for path, digest in manifest["files"].items():
            if not (path.startswith(FONT + "hud_") or path in required):
                continue
            data = jar.read(ROOT + path)
            if hashlib.sha256(data).hexdigest() != digest:
                raise ValueError(f"Invalid dialogue font hash for {path}")
            entries[path] = data
            font = json.loads(data)
            for provider in font["providers"]:
                if provider["type"] != "bitmap":
                    continue
                texture = provider["file"].replace("dialogue:", "assets/dialogue/textures/")
                image = jar.read(ROOT + texture)
                if hashlib.sha256(image).hexdigest() != manifest["files"][texture]:
                    raise ValueError(f"Invalid dialogue texture hash for {texture}")
                entries[texture] = image
                provider["ascent"] -= OFFSET
            if path.startswith(FONT + "hud_"):
                alias = path.replace(FONT, "assets/grounds/font/cinematic/")
                entries[alias] = json.dumps(font, separators=(",", ":")).encode()

        if not required.issubset(entries):
            raise ValueError("Missing native HUD fonts")
        with ZipFile(output, "x", ZIP_DEFLATED) as result:
            for item in original.infolist():
                data = original.read(item)
                if entries.pop(item.filename, data) != data:
                    raise ValueError(f"Conflicting pack asset {item.filename}")
                result.writestr(item, data)
            for path, data in sorted(entries.items()):
                result.writestr(path, data)
        print("Dialogue asset pin", manifest["pin"])
        print("Pack SHA-1", hashlib.sha1(output.read_bytes()).hexdigest())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("base", "lobby", "output"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    build(args.base, args.lobby, args.output)
