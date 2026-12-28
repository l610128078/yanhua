"""QA-only. Run on the disposable AOSP guest of the S2 workflow; never on a personal phone."""
import array, hashlib, json, math, pathlib, re, statistics, subprocess as sp, sys, time
from fractions import Fraction
import shutil
import xml.etree.ElementTree as ET
DIAG_ARG = "--final-landscapes-queue-diagnostic"
DIAG = sys.argv[1:]==[DIAG_ARG]
if sys.argv[1:] not in ([],[DIAG_ARG]): raise SystemExit("unknown QA arguments")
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
    # Pull only the diagnostic observer's bounded synthetic-app records; an early save can end before later samples.
    observed=[]
    for key in ("sample0","sample1","sample2","sample3","terminal"):
        name="phase-"+key+".txt"
        try:
            raw=adb("exec-out","run-as",APP,"cat","cache/s2-"+label+"/"+name,timeout=10)
            if raw.startswith(("probe="+key+" ").encode()) and len(raw)<192*1024:
                (folder/name).write_bytes(raw);observed.append(key)
        except sp.SubprocessError: pass
    # Runtime-only numeric telemetry from target's own synthetic sandbox, never private user assets.
    for name in ["event-coverage.txt"]+["appstate-"+tag+".txt" for tag in ("origin","sample0","sample1","sample2","sample3","terminal")]+["meter-"+tag+".txt" for tag in ("sample0","sample1","sample2","sample3","terminal")]:
        try:
            raw=adb("exec-out","run-as",APP,"cat","cache/s2-"+label+"/"+name,timeout=10)
            if raw and not raw.startswith(b"cat:") and len(raw)<1024*1024: (folder/name).write_bytes(raw)
        except sp.SubprocessError: pass
    (folder/"phase-index.json").write_text(json.dumps({"observed":observed,"unit":"uptime milliseconds","expected_ms":[2000,15000,40000,70000],"terminal":"observed only after the original published-row gate decided; cannot turn late success into pass"},indent=2))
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
def packet_diagnosis(m,folder,path):
    """Evidence first; report signed container and packet endpoints exactly in their timescales."""
    end={}; facts={}; tracks={}
    for s in m["streams"]:
        k=s["codec_type"]
        if k not in ("audio","video"): continue
        packets=[p for p in m["packets"] if p["stream_index"]==s["index"]]
        base=Fraction(s["time_base"])
        line={n:s.get(n) for n in ("index","codec_name","time_base","start_pts","start_time","duration_ts","duration","sample_rate","channels","initial_padding","trailing_padding","nb_frames","side_data_list")}
        line["packetCount"]=len(packets);line["first3"]=packets[:3];line["last3"]=packets[-3:]
        line["allPacketSideData"]=[{"pts":p.get("pts"),"side":p["side_data_list"]} for p in packets if p.get("side_data_list")]
        if len(packets)>=2 and all(p.get("pts") not in (None,"N/A") for p in packets):
            # Standard gate also checks monotonic demux-order PTS. Keep all raw DTS in packet sidecar.
            line["finalAdjacentPtsDeltaMs"]=float((int(packets[-1]["pts"])-int(packets[-2]["pts"]))*base*1000)
            if packets[-1].get("duration") not in (None,"N/A"):
                end[k+"Packet"]=(int(packets[-1]["pts"])+int(packets[-1]["duration"]))*base
                line["lastPacketDurationMs"]=float(int(packets[-1]["duration"])*base*1000)
        if s.get("duration_ts") not in (None,"N/A") and s.get("start_pts") not in (None,"N/A"):
            end[k+"Stream"]=(int(s["start_pts"])+int(s["duration_ts"]))*base
        if k=="video" and packets: end["lastVideoPts"]=int(packets[-1]["pts"])*base
        tracks[k]=line
    for k,t in end.items(): facts[k+"EndpointMs"]=round(float(t*1000),6)
    # Explicit sign convention: positive = video ends/duration longer, not that individual effects are late.
    for which in ("Packet","Stream"):
        if "video"+which in end and "audio"+which in end:
            facts["signedVideoMinusAudio"+which+"EndMs"]=round(float((end["video"+which]-end["audio"+which])*1000),6)
    if "lastVideoPts" in end and "audioStream" in end:
        facts["audioStreamEndMinusLastVideoPtsPlus33333usMs"]=round(float((end["audioStream"]-end["lastVideoPts"]-Fraction(33333,1000000))*1000),6)
    if "video" in tracks and "audio" in tracks:
        facts["signedVideoMinusAudioDurationMs"]=round((float(tracks["video"]["duration"])-float(tracks["audio"]["duration"]))*1000,6)
    out={"tracks":tracks,"endpoints":facts,"interpretation":"Container and packet CLOCK domains; sync of individual visible/audible events NOT inferred. Missing padding metadata is unknown, not zero."}
    (folder/"endpoint-evidence.json").write_text(json.dumps(out,indent=2))
    if "audio" in tracks:
        rate=int(tracks["audio"]["sample_rate"])
        native=cmd("ffmpeg","-v","error","-i",str(path),"-map","0:a:0","-vn","-ac","1","-ar",str(rate),"-f","s16le","-",timeout=90)
        out["actualDecodedNativeRate"]=rate;out["actualDecodedPcmSamplesPerChannel"]=len(native)//2
        afr=json.loads(cmd("ffprobe","-v","error","-select_streams","a:0","-show_frames","-show_entries","frame=pts,pts_time,nb_samples,duration","-of","json",str(path),timeout=100)).get("frames",[])
        out["actualDecodedAacFrames"]=len(afr);out["sumDecodedFrameSamples"]=sum(int(f["nb_samples"]) for f in afr if "nb_samples" in f)
        out["firstLastDecodedAudioFrames"]=[afr[:3],afr[-3:]]
        (folder/"endpoint-evidence.json").write_text(json.dumps(out,indent=2))
    print("S2_DIAG_ENDPOINTS",json.dumps(facts),flush=True)
    return out
def metrics(path,folder,land,quality):
    m=json.loads(cmd("ffprobe","-v","error","-show_streams","-show_packets","-of","json",str(path),timeout=100))
    if DIAG:
        (folder/"ffprobe-streams-packets.json").write_text(json.dumps(m))
        diag=packet_diagnosis(m,folder,path)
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
    if DIAG:
        diag["actualDecodedVideoFrames"]=len(hashes); diag["distinctDecodedVideoHashes"]=len(set(hashes))
        diag["decodedPcm8kPeakS16"]=peak;diag["decodedPcm8kSamples"]=len(pcm)
        diag["demuxVideoPackets"]=len(vp);diag["demuxAudioPackets"]=len(audioPTS)
        (folder/"endpoint-evidence.json").write_text(json.dumps(diag,indent=2))
    # Small actual decoded frame for independent inspection. Only synthetic virtual camera.
    cmd("ffmpeg","-y","-v","error","-ss",str(round(duration*.65,3)),"-i",str(path),"-frames:v","1","-threads","1","-vf","scale=300:-2",str(folder/"sample.png"))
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
    return result
def retain_published(outfile,f,label,row):
    size=outfile.stat().st_size
    with outfile.open("rb") as src: digest=hashlib.file_digest(src,"sha256").hexdigest() if hasattr(hashlib,"file_digest") else hashlib.sha256(src.read()).hexdigest()
    publication={"case":label,"galleryID":row,"uri":"content://media/external/video/media/"+str(row),"isPending":False,
        "bytes":size,"sha256":digest,"retentionDays":1,"scope":"synthetic disposable AVD; ordered final landscape diagnostics; altered profiling tree not eligible for release"}
    (f/"publication.json").write_text(json.dumps(publication,indent=2))
    if size>8*1024**2: raise RuntimeError("diagnostic MP4 exceeds 8 MiB per case (48 MiB total); do not declare success")
    shutil.copyfile(outfile,f/"actual-gallery.mp4")

def validate_joint(folder):
    # Only after successful real UI/file gates. Fail closed if the diagnostic has no coherent terminal evidence.
    txt=(folder/"meter-terminal.txt").read_text()
    assert "snapshot raced" not in txt and "active=outside " in txt
    tot={k:int(v) for k,v in re.findall(r"(\w+)=(\d+)",next(l for l in txt.splitlines() if l.startswith("loopPairs=")))}
    rows=[]
    for l in txt.splitlines():
        hit=re.fullmatch(r"joint in=(\w+) out=(\w+) requestedOutUs=(\d+) \[(.*)\]",l)
        if hit:
            counts=[int(z.strip()) for z in hit[4].split(",")];assert len(counts)==11
            rows.append((hit[1],hit[2],int(hit[3]),counts))
    stage={name:int(v) for name,v in re.findall(r"^(\w+) count=(\d+)",txt,re.M)}
    assert tot["loopPairs"]==sum(x[3][0] for x in rows)==tot["postEosInputSkip"]+tot["in5000Actual"]
    assert stage["inputDequeue5000us"]==tot["in5000Actual"] and sum(x[3][0] for x in rows if x[0]=="postEOSSkipped")==tot["postEosInputSkip"]
    assert stage["outputDequeue0us"]==tot["out0Actual"] and stage["outputDequeue10000us"]==tot["out10000Actual"]
    assert sum(x[3][0] for x in rows if x[2]==10000)==tot["out10000Actual"] and tot["out0Actual"]+tot["out10000Actual"]==tot["loopPairs"]
    assert tot["inEOS"]==tot["outEOS"]==1 and stage["queueEOS"]==1
    frames=int(re.search(r"framesTarget=(\d+)",txt)[1]);assert tot["inputBytes"]==4*frames and f"submitted={frames} " in txt
    assert stage["getOutBuffer"]==stage["muxWrite"]==tot["writablePackets"] and stage["releaseMux"]==1
    assert (folder/"event-coverage.txt").stat().st_size>0
    print("JOINT_TERMINAL_VERIFIED",folder.name,"frames",frames,"checks",tot,flush=True)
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
    if DIAG: retain_published(outfile,f,label,row)
    report=metrics(outfile,f,land,quality); report["galleryID"]=row; report["case"]=label
    validate_joint(f)
    print("VISIBLE_S2_VIRTUAL_EXPORT",json.dumps(report),flush=True)
    outfile.unlink(missing_ok=True)
    return report
if __name__=="__main__":
    if shell("getprop ro.kernel.qemu").strip()!=b"1": raise RuntimeError("test allowed only on a disposable AVD")
    if not DIAG: raise RuntimeError("only ordered standard landscape then high landscape; stop on first failure")
    rows=[]; failures=[]
    stop=False
    for quality in (1,2):
        for land in (True,):
            try: rows.append(one(quality,land))
            except Exception as e:
                failures.append([quality,land,repr(e)]); print("S2_UNVERIFIED",failures[-1],flush=True)
                if failures:
                    stop=True;break
        if stop: break
    summary={"singleCaseDiagnosticOnly":False,"finalLandscapePairOnly":True,"candidateFullMatrix":False,"releaseGate":"HOLD","device":"AOSP Android 30 emulator, synthetic camera; NOT PHYSICAL","cases":rows,"failures":failures,
             "limits":"Decoded gallery/media integrity smoke; measured cadence is not a physical FPS, semantic A/V sync or thermal acceptance."}
    (OUT/"summary.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2))
    if failures or len(rows)!=2: sys.exit(1)
