"""Write store/demo.xml: a made-up XMLTV guide for the demo channels in store/demo.m3u.

Programme titles are invented. Re-run before a Play submission so the guide covers the
review period, then copy demo.xml next to demo.m3u on the website:

    python store/make_demo_epg.py [days]
"""
import datetime as dt
import pathlib
import sys
from xml.sax.saxutils import escape

DAYS = int(sys.argv[1]) if len(sys.argv) > 1 else 60
CHANNELS = {
    "demo.live": ("Live Test Channel", [
        ("Morning Test Card", "Colour bars and a running clock from the live test feed."),
        ("Signal Check", "A look at the live encoder, timecode and audio tone."),
        ("Live Ingest Hour", "Continuous live test signal for checking playback."),
        ("Evening Test Card", "Colour bars and timecode through the evening."),
    ]),
    "demo.bipbop": ("Test Pattern (HLS)", [
        ("Adaptive Bitrate Demo", "The picture steps between quality levels."),
        ("Bip Bop", "The classic HLS test pattern with a beeping tone."),
        ("Resolution Ladder", "Watch the player switch renditions as bandwidth changes."),
    ]),
}

start = dt.datetime.now(dt.timezone.utc).replace(minute=0, second=0, microsecond=0) - dt.timedelta(hours=6)
fmt = "%Y%m%d%H%M%S +0000"
lines = ['<?xml version="1.0" encoding="UTF-8"?>', '<tv generator-info-name="Vesper demo guide">']
for cid, (name, _) in CHANNELS.items():
    lines.append(f'  <channel id="{cid}"><display-name>{escape(name)}</display-name></channel>')
for cid, (_, shows) in CHANNELS.items():
    t = start
    i = 0
    while t < start + dt.timedelta(days=DAYS):
        title, desc = shows[i % len(shows)]
        end = t + dt.timedelta(hours=1)
        lines.append(
            f'  <programme start="{t.strftime(fmt)}" stop="{end.strftime(fmt)}" channel="{cid}">'
            f'<title>{escape(title)}</title><desc>{escape(desc)}</desc></programme>'
        )
        t, i = end, i + 1
lines.append("</tv>")
out = pathlib.Path(__file__).with_name("demo.xml")
out.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(f"wrote {out} ({DAYS} days from {start:%Y-%m-%d %H:%M} UTC)")
