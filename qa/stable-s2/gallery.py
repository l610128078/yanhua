"""QA-only. Run on the disposable AOSP guest of the S2 workflow; never on a personal phone."""
import array, hashlib, json, math, pathlib, re, statistics, subprocess as sp, sys, time
import xml.etree.ElementTree as ET
OUT = pathlib.Path("out/s2")
OUT.mkdir(parents=True, exist_ok=True)
APP = "cn.sky.bloom"
def cmd(*args, data=None, timeout=40):
    return sp.run(list(args), input=data, stdout=sp.PIPE, stderr=sp.PIPE, check=True, timeout=timeout).stdout
def adb(*args, **kw): return cmd("adb", *args, **kw)
def shell(s, **kw): return adb("shell", "-T", s, **kw)
def prefs(flags):
    tree=ET.Element("map")
    for name,value in flags.items():
        if isinstance(value,bool): ET.SubElement(tree,"boolean",name=name,value=str(value).lower())
        else: ET.SubElement(tree,"int",name=name,value=str(value))
    return ET.tostring(tree,encoding="utf-8",xml_declaration=True)
def seed(quality,land):
    # Only the disposable guest's debug app sandbox, never user media or credentials.
    shell("am force-stop "+APP)
    shell("run-as "+APP+" mkdir -p shared_prefs")
    for name,flags in [("show",{"openingDemoSeen":True, "screenMode":1 if land else 2, "k68":1,
                            "k23":quality,"k19":0,"k45":0,"k47":0,"k6":2,"k22":1,
                            "k0":2,"k2":0,"k8":1,"k36":1}),
                       ("updates",{"checkOnLaunch":False,"includeBetaUpdates":False})]:
        shell("run-as "+APP+" sh -c 'cat > shared_prefs/"+name+".xml'",data=prefs(flags))
class EntryBlocked(Exception): pass
def collect(folder,label):
    # Device and input are entirely synthetic. Preserve view and driver diagnostics before/alongside OS state.
    for name in ("screen.png","tree.txt","windows.txt","failure.txt"):
        try:
            raw=adb("exec-out","run-as",APP,"cat","cache/s2-"+label+"/"+name,timeout=12)
            if raw and (name!="screen.png" or raw.startswith(b"\x89PNG\r\n\x1a\n")): (folder/("driver-"+name)).write_bytes(raw)
        except sp.SubprocessError as ex: (folder/(name+"-err.txt")).write_text(repr(ex))
    if not (folder/"driver-screen.png").is_file():
        try:
            png=adb("exec-out","screencap","-p",timeout=15)
            if png.startswith(b"\x89PNG\r\n\x1a\n"): (folder/"shell-after-failure.png").write_bytes(png)
        except sp.SubprocessError: pass
    for name,line in (("window","dumpsys window windows"),("activity","dumpsys activity activities"),
                      ("camera","dumpsys media.camera"),("app","dumpsys package cn.sky.bloom")):
        try: (folder/(name+".txt")).write_bytes(shell(line,timeout=20)[:250000])
        except sp.SubprocessError as ex: (folder/(name+"-err.txt")).write_text(repr(ex))
def actual_ui(label,folder):
    args=["adb","shell","-T","am","instrument","-w","-r","-e","label",label,"qa.sky.s2/qa.sky.s2.StableS2Driver"]
    try:
        p=sp.run(args,stdout=sp.PIPE,stderr=sp.PIPE,timeout=270)
        stdout,stderr=p.stdout,p.stderr
    except sp.TimeoutExpired as ex: stdout,stderr=ex.stdout or b"",ex.stderr or b""
    (folder/"driver-output.txt").write_bytes(stdout); (folder/"command-stderr.txt").write_bytes(stderr)
    msg=stdout.decode(errors="replace")
    print(msg[-2400:],flush=True)
    if "S2_REAL_UI_GALLERY_OK "+label+" row=" not in msg or "INSTRUMENTATION_CODE: -1" not in msg:
        collect(folder,label)
        if "S2_STAGE real tap 点火 " not in msg: raise EntryBlocked("observer did not establish a real enabled shutter tap; stop matrix")
        raise RuntimeError("actual UI gallery save incomplete; see exact driver output and diagnostics")
def saved():
    s=shell("content query --uri content://media/external/video/media --projection _id:_display_name:is_pending:relative_path").decode()
    out={}
    for l in s.splitlines():
        row=re.search(r"\b_id=(\d+)",l); name=re.search(r"\b_display_name=(Sky_\d+\.mp4)",l)
        if row and name and re.search(r"\bis_pending=0\b",l) and "relative_path=Movies/SkyBloom" in l: out[int(row[1])]=name[1]
    return out
def metrics(path,folder,land,quality):
    m=json.loads(cmd("ffprobe","-v","error","-show_streams","-show_packets","-of","json",str(path),timeout=100))
    streams=m["streams"]
    assert sorted((s["codec_type"],s["codec_name"]) for s in streams)==[("audio","aac"),("video","h264")], "tracks"
    v=next(s for s in streams if s["codec_type"]=="video"); a=next(s for s in streams if s["codec_type"]=="audio")
    w,h=int(v["width"]),int(v["height"])
    assert (w>h if land else h>w) and max(w,h)==(960 if quality==0 else 1280), (w,h,land,quality)
    vp=[float(p["pts_time"]) for p in m["packets"] if p["stream_index"]==v["index"]]
    audioPTS=[float(p["pts_time"]) for p in m["packets"] if p["stream_index"]==a["index"]]
    deltas=[b-a for a,b in zip(vp,vp[1:])]
    assert deltas and all(d>0 for d in deltas) and all(b>a for a,b in zip(audioPTS,audioPTS[1:])), "timestamps"
    # Decode complete actual file, measuring frame cadence rather than trusting 30 FPS codec metadata.
    dec=cmd("ffmpeg","-v","error","-i",str(path),"-an","-vf","scale=160:-2","-fps_mode","passthrough","-f","framemd5","-",timeout=90).decode()
    hashes=[line.split(",")[-1].strip() for line in dec.splitlines() if line.strip() and not line.startswith("#")]
    pcm=array.array("h"); pcm.frombytes(cmd("ffmpeg","-v","error","-i",str(path),"-vn","-ac","1","-ar","8000","-f","s16le","-",timeout=90))
    peak=max(map(abs,pcm),default=0); duration=vp[-1]-vp[0]
    assert duration>=6 and len(set(hashes))>2 and len(hashes)==len(vp) and peak>0, ("short/still/silent",duration,len(hashes),peak)
    skew=abs(float(a["duration"])-float(v["duration"]))
    assert skew<=.25, ("A/V end skew >250ms",skew)
    delta=sorted(deltas)
    result={"width":w,"height":h,"codec":"h264+aac","audioPeakS16":peak,"videoFrames":len(vp),
            "distinctDecodedHashes":len(set(hashes)),"avEndSkewMs":round(skew*1000,2),
            "videoSeconds":round(duration,3),"observedFPS":round((len(vp)-1)/duration,2),
            "p50IntervalMs":round(statistics.median(delta)*1000,2),"p95IntervalMs":round(delta[int(.95*(len(delta)-1))]*1000,2),
            "worstIntervalMs":round(max(delta)*1000,2),"sha256":hashlib.sha256(path.read_bytes()).hexdigest()}
    (folder/"stream-metrics.json").write_text(json.dumps(result,indent=2))
    # Small actual decoded frame for independent inspection. Only synthetic virtual camera.
    cmd("ffmpeg","-y","-v","error","-ss",str(round(duration*.65,3)),"-i",str(path),"-frames:v","1","-threads","1","-vf","scale=300:-2",str(folder/"sample.png"))
    return result
def one(quality,land):
    label=("low","standard","high")[quality]+"-"+("landscape" if land else "portrait")
    f=OUT/label; f.mkdir(exist_ok=True)
    seed(quality,land); before=saved()
    actual_ui(label,f)
    until=time.monotonic()+75
    while time.monotonic()<until:
        delta=saved().keys()-before.keys()
        if len(delta)==1: break
        if len(delta)>1: raise RuntimeError("ambiguous gallery row")
        time.sleep(.7)
    else: raise RuntimeError("no new published MediaStore row")
    row=next(iter(delta)); outfile=pathlib.Path("/tmp/s2-"+label+".mp4")
    # Read the actual published gallery URI. The app's cache intermediary is not accepted.
    with outfile.open("wb") as out: sp.run(["adb","exec-out","content","read","--uri","content://media/external/video/media/"+str(row)],stdout=out,check=True,timeout=45)
    report=metrics(outfile,f,land,quality); report["galleryID"]=row; report["case"]=label
    print("VISIBLE_S2_VIRTUAL_EXPORT",json.dumps(report),flush=True)
    # Only two original, short audit files; never allow retaining large quota-consuming output.
    if (quality==0 and not land or quality==2 and land) and outfile.stat().st_size<=14*1024**2:
        (f/"actual-gallery.mp4").write_bytes(outfile.read_bytes())
    outfile.unlink(missing_ok=True)
    return report
if shell("getprop ro.kernel.qemu").strip()!=b"1": raise RuntimeError("test allowed only on a disposable AVD")
rows=[]; failures=[]
stop=False
for quality in (0,1,2):
    for land in (False,True):
        try: rows.append(one(quality,land))
        except Exception as e:
            failures.append([quality,land,repr(e)]); print("S2_UNVERIFIED",failures[-1],flush=True)
            if isinstance(e,EntryBlocked):
                stop=True;break
    if stop: break
summary={"device":"AOSP Android 30 emulator, synthetic camera; NOT PHYSICAL","cases":rows,"failures":failures,
         "limits":"Decoded gallery/media integrity smoke; measured cadence is not a physical FPS, semantic A/V sync or thermal acceptance."}
(OUT/"summary.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2))
if failures: sys.exit(1)
