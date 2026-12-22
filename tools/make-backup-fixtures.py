#!/usr/bin/env python3
"""Generates the committed backup v1 compatibility fixtures.

The fixtures are small, real ZIP files in the exact canonical v1 format defined by
BackupFormat/BackupArchive:
  manifest/settings  canonical sorted text (UTF-8 percent-encoded values)
  photo.jpg          optional 2x2 JPEG
  tile_art/<64hex>.img optional tile art asset (SHA-256 of a package)
ZIP entries are stored (uncompressed) with fixed timestamps and regular-file modes so
regenerating yields byte-identical files. Tests load the committed ZIPs from disk and
never regenerate them.
"""

import base64
import hashlib
import os
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "test", "fixtures")

# 2x2 JPEG, generated once from a solid colour; valid bounds for PhotoStore/TileArtFiles.
PHOTO = base64.b64decode(
    "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAYEBQYFBAYGBQYHBwYIChAKCgkJChQODwwQFxQYGBcUFhYaHSUf"
    "GhsjHBYWICwgIyYnKSopGR8tMC0oMCUoKSj/2wBDAQcHBwoIChMKChMoGhYaKCgoKCgoKCgoKCgoKCgo"
    "KCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCgoKCj/wAARCAACAAIDASIAAhEBAxEB/8QAHwAAAQUB"
    "AQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1Fh"
    "ByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNk"
    "ZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT"
    "1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL"
    "/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYk"
    "NOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImK"
    "kpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3"
    "+Pn6/9oADAMBAAIRAxEAPwDoaKKK988U/9k="
)


def unreserved(byte):
    c = chr(byte)
    return (
        "A" <= c <= "Z"
        or "a" <= c <= "z"
        or "0" <= c <= "9"
        or c in "._-~"
    )


def encode_value(value):
    if isinstance(value, bool):
        return "b:" + ("true" if value else "false")
    if isinstance(value, int):
        return "i:%d" % value
    if isinstance(value, str):
        return "s:" + "".join(
            chr(b) if unreserved(b) else "%%%02X" % b
            for b in value.encode("utf-8")
        )
    if isinstance(value, set):
        items = sorted(value)
        return "S:%d:%s" % (
            len(items),
            ",".join(
                "".join(chr(b) if unreserved(b) else "%%%02X" % b for b in item.encode("utf-8"))
                for item in items
            ),
        )
    raise TypeError(type(value))


def encode_settings(settings):
    lines = []
    for key in sorted(settings):
        lines.append(key + "=" + encode_value(settings[key]))
    return "".join(line + "\n" for line in lines)


def manifest_text(app, schema, assets):
    lines = ["format=1", "app=" + app, "schema=%d" % schema]
    lines.extend("asset=" + asset for asset in sorted(assets))
    return "".join(line + "\n" for line in lines)


def write_zip(path, entries):
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_STORED) as archive:
        for name, data in entries:
            info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_STORED
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            archive.writestr(info, data)


def make_091():
    settings = {
        "ambient": True,
        "app_names": "com.example.solo|Solo % 100\ncom.example.two|Two, 2",
        "apps_below": True,
        "apps_sort": "manual",
        "calm": True,
        "clock": True,
        "folders": "fun|Fun % 100|com.example.one,com.example.two",
        "glass": False,
        "glass_strength": 2,
        "hidden": {"com.example.hidden"},
        "home_layout": "f:fun\na:com.example.solo",
        "home_layout_rows": 2,
        "home_rows": "recent,apps",
        "home_style": "content",
        "layout_size": "cozy",
        "look": "oled",
        "motion": False,
        "name": "Ada ✓ 100%",
        "names_mode": "always",
        "now_playing_chip": False,
        "offline": False,
        "order": "com.example.one,com.example.two,com.example.hidden,com.example.solo",
        "perf": 2,
        "photo": False,
        "posters": 1,
        "setup_done": True,
        "sound": True,
        "stage": True,
        "status_mode": "alerts",
        "temp_unit": "c",
        "tile_shape": "squircle",
        "wallpaper": 3,
        "weather": True,
        "widget_off": "music",
        "widget_order": "weather,upnext",
    }
    entries = [
        ("manifest", manifest_text("0.9.1", 3, []).encode("utf-8")),
        ("settings", encode_settings(settings).encode("utf-8")),
    ]
    write_zip(os.path.join(OUT, "backup-v1-0.9.1.zip"), entries)


def make_094():
    tile_pkg = "com.example.one"
    tile_name = "tile_art/" + hashlib.sha256(tile_pkg.encode("utf-8")).hexdigest() + ".img"
    profiles = (
        "me|Alex|adult|com.example.one%2Ccom.example.two%2Ccom.example.hidden|"
        "com.example.hidden|fun%7CFun %25 100%7Ccom.example.one|content|cozy|4|Hello ✓\n"
        "kid1|Kids|kid|com.kid.one|||widgets|compact|1|Hi"
    )
    settings = {
        "active_profile": "me",
        "ambient": True,
        "clock": False,
        "language": "en",
        "motion": True,
        "offline": False,
        "p.kid1.home_style": "widgets",
        "p.kid1.kid_allowed": {"com.kid.one"},
        "p.kid1.layout_size": "compact",
        "p.kid1.locked": {"com.kid.one"},
        "p.kid1.name": "Hi",
        "p.kid1.order": "com.kid.one",
        "p.kid1.wallpaper": 1,
        "p.me.app_names": "com.example.one|One % 100",
        "p.me.apps_below": False,
        "p.me.apps_sort": "az",
        "p.me.calm": True,
        "p.me.folders": "fun|Fun % 100|com.example.one",
        "p.me.glass": False,
        "p.me.glass_strength": 2,
        "p.me.hidden": {"com.example.hidden"},
        "p.me.home_layout": "f:fun\na:com.example.two",
        "p.me.home_layout_rows": 2,
        "p.me.home_rows": "continue,recent,apps",
        "p.me.home_style": "content",
        "p.me.layout_size": "cozy",
        "p.me.look": "oled",
        "p.me.name": "Hello ✓",
        "p.me.now_playing_chip": False,
        "p.me.order": "com.example.one,com.example.two,com.example.hidden",
        "p.me.posters": 1,
        "p.me.tile_shape": "squircle",
        "p.me.wallpaper": 4,
        "p.me.widget_off": "music",
        "p.me.widget_order": "weather,upnext",
        "perf": 1,
        "photo": True,
        "profiles": profiles,
        "setup_done": True,
        "sound": True,
        "stage": False,
        "status_mode": "all",
        "temp_unit": "auto",
        "update_check": True,
        "weather": True,
    }
    assets = ["photo.jpg", tile_name]
    entries = [
        ("manifest", manifest_text("0.9.4", 4, assets).encode("utf-8")),
        ("settings", encode_settings(settings).encode("utf-8")),
        ("photo.jpg", PHOTO),
        (tile_name, PHOTO),
    ]
    write_zip(os.path.join(OUT, "backup-v1-0.9.4.zip"), entries)


def make_094_photo():
    """A schema-4 backup whose active profile had "Your photo" saved at the old index 11."""
    profiles = "me|Me|adult||||widgets|comfortable|11|"
    settings = {
        "active_profile": "me",
        "photo": True,
        "p.me.wallpaper": 11,
        "profiles": profiles,
    }
    entries = [
        ("manifest", manifest_text("0.9.4", 4, ["photo.jpg"]).encode("utf-8")),
        ("settings", encode_settings(settings).encode("utf-8")),
        ("photo.jpg", PHOTO),
    ]
    write_zip(os.path.join(OUT, "backup-v1-0.9.4-photo.zip"), entries)


def main():
    os.makedirs(OUT, exist_ok=True)
    make_091()
    make_094()
    make_094_photo()


if __name__ == "__main__":
    main()
