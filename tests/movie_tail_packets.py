#!/usr/bin/env python3
r"""FFmpeg control for MP4 terminal sample duration, NOT a substitute for Android QA.
Run: python3 tests/movie_tail_packets.py [fixture.mp4] (Linux, ffmpeg + ffprobe).
The 2.7 KiB test-only fixture uses five generated gray cards and a short 660 Hz test tone:
ffmpeg -f lavfi -i 'nullsrc=s=32x32:r=5,geq=lum=16+16*N:cb=128:cr=128' \
  -f lavfi -i 'aevalsrc=if(lt(t\,0.20)\,0.08*sin(2*PI*660*t)\,0):s=44100:d=1.01' \
  -frames:v 5 -c:v libx264 -threads 1 -g 1 -pix_fmt yuv420p -bsf:v filter_units=remove_types=6 \
  -c:a aac -b:a 32k -use_editlist 0 -map_metadata -1 movie-tail-fixture.mp4
"""
import hashlib
import json
import os
import subprocess
import sys
from pathlib import Path

fixture = Path(sys.argv[1]) if len(sys.argv) > 1 else (
    Path(__file__).resolve().parents[1] / "app/src/androidTest/assets/movie-tail-fixture.mp4")


def cmd(args, fd):
    return subprocess.check_output(args, pass_fds=(fd,))


def variant(gap, hold):
    fd = os.memfd_create("vfr-tail-test")
    try:
        path = f"/proc/self/fd/{fd}"
        pts = f"'if(eq(N,0),0,if(eq(N,1),9000,if(eq(N,2),27000,if(eq(N,3),{90000-gap},90000))))'"
        timing = f"setts=time_base=1/90000:pts={pts}:dts={pts}:duration='if(eq(N,4),{hold},3000)'"
        cmd(["ffmpeg", "-nostdin", "-v", "error", "-y", "-i", str(fixture), "-map", "0:v", "-map", "0:a",
             "-c", "copy", "-bsf:v", timing, "-video_track_timescale", "90000", "-use_editlist", "0", "-f", "mp4", path], fd)
        probe = json.loads(cmd(["ffprobe", "-v", "error", "-show_packets", "-show_streams",
                                "-show_data_hash", "sha256", "-of", "json", path], fd))
        v, a = probe["streams"]
        video, audio = ([p for p in probe["packets"] if p["stream_index"] == i] for i in (0, 1))
        assert v["time_base"] == "1/90000" and a["time_base"] == "1/44100" and int(v["duration_ts"]) == 90000+hold
        assert [p["pts"] for p in video] == [0, 9000, 27000, 90000-gap, 90000] and len(audio) == 44
        xv = cmd(["ffmpeg", "-nostdin", "-v", "error", "-i", path, "-map", "0:v:0", "-fps_mode", "passthrough",
                  "-enc_time_base", "1/90000", "-pix_fmt", "yuv420p", "-f", "rawvideo", "pipe:1"], fd)
        xa = cmd(["ffmpeg", "-nostdin", "-v", "error", "-i", path, "-map", "0:a:0", "-f", "s16le", "pipe:1"], fd)
        assert len(xv) == 1536*5 and len(set(xv[i:i+1536] for i in range(0,len(xv),1536))) == 5 and any(xa)
        delta = (float(v["duration"])-float(a["duration"]))*1000.
        assert (abs(delta) < 30) if hold == 3000 else (delta > 250)
        print(f"gap={gap/90:.3f} ms hold={hold/90:.3f} ms video-audio={delta:.3f} ms")
        fields = [(p["pts"], p["dts"], p["flags"], p["size"], p["data_hash"]) for p in video+audio]
        return fields, [p["duration"] for p in audio], hashlib.sha256(xv).digest(), hashlib.sha256(xa).digest()
    finally:
        os.close(fd)


for g in (3000, 27000, 54000):
    assert variant(g, g) == variant(g, 3000), "PTS, compressed bytes, decoded pixels or PCM changed"
print("PASS: 5 unique AVC frames, 44 AAC packets unchanged across every pair")
