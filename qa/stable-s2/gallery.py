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
    shell("am start -W -n cn.sky.bloom/.Main")
def tap(xy): shell("input tap %d %d"%xy)
def control(label,folder,limit=65):
    until=time.monotonic()+limit;last=""
    while time.monotonic()<until:
        try:
            shell("uiautomator dump --compressed /sdcard/s2-current.xml",timeout=14)
            last=shell("cat /sdcard/s2-current.xml").decode();tree=ET.fromstring(last)
            for n in tree.iter("node"):
                if n.get("text")==label and n.get("package")==APP and n.get("enabled")=="true":
                    (x,y,X,Y)=map(int,re.findall(r"\d+",n.attrib["bounds"]))
                    (folder/("control-"+str(abs(sum(map(ord,label))))+".xml")).write_text(last)
                    return ((x+X)//2,(y+Y)//2)
        except (sp.SubprocessError, ET.ParseError, OSError, ValueError): pass
        time.sleep(.4)
    (folder/"last-ui.xml").write_text(last)
    raise RuntimeError("No enabled real UI control: "+label)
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
    tap(control("点火",f)); time.sleep(12)
    # Use the actual stop and save UI, not Session internals or a synthetic movie writer.
    tap(control("结束",f,35)); tap(control("保存到相册",f))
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
for quality in (0,1,2):
    for land in (False,True):
        try: rows.append(one(quality,land))
        except Exception as e:
            failures.append([quality,land,repr(e)]); print("S2_UNVERIFIED",failures[-1],flush=True)
summary={"device":"AOSP Android 30 emulator, synthetic camera; NOT PHYSICAL","cases":rows,"failures":failures,
         "limits":"Decoded gallery/media integrity smoke; measured cadence is not a physical FPS, semantic A/V sync or thermal acceptance."}
(OUT/"summary.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2))
if failures: sys.exit(1)
