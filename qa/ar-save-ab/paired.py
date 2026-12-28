#!/usr/bin/env python3
"""Only the disposable API30 guest; validate every published arm before authorizing the next."""
import array, hashlib, json, os, pathlib, re, statistics, struct, subprocess as sp, sys, time, zlib
from fractions import Fraction
OUT=pathlib.Path("out/ar-ab"); OUT.mkdir(parents=True,exist_ok=True)
DIR="cache/ar-abba"; APP="cn.sky.bloom"; TAGS=("0A","1B","2B","3A")
def call(*args,timeout=100): return sp.check_output(args,timeout=timeout)
def write(name,data): (OUT/name).write_text(json.dumps(data,indent=2))
def marker_png(path):
    def chunk(t,b): return struct.pack(">I",len(b))+t+b+struct.pack(">I",zlib.crc32(t+b)&0xffffffff)
    w,h=640,480
    palette=((212,35,30),(25,208,35),(28,35,214),(210,200,24))
    row=lambda y: b"\0"+b"".join(bytes(palette[(x>=w//2)+2*(y>=h//2)]) for x in range(w))
    data=b"\x89PNG\r\n\x1a\n"+chunk(b'IHDR',struct.pack(">2I5B",w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(b''.join(map(row,range(h))),9))+chunk(b'IEND',b'')
    path.write_bytes(data);print("fixed camera PNG sha256",hashlib.sha256(data).hexdigest(),flush=True)
def validate(file, source=False):
    probe=json.loads(call("ffprobe","-v","error","-show_streams","-show_packets","-show_data_hash","sha256","-of","json",str(file)))
    streams=probe["streams"]
    assert sorted((s["codec_type"],s["codec_name"]) for s in streams)==([("video","h264")] if source else [("audio","aac"),("video","h264")])
    v=next(s for s in streams if s["codec_type"]=="video")
    assert int(v["width"])==1280 and int(v["height"])<1280
    if not source:
        a=next(s for s in streams if s["codec_type"]=="audio"); avms=(float(v["duration"])-float(a["duration"]))*1000
        assert abs(avms)<=250,("original 250ms gate",avms)
    def signature(s):
        b=Fraction(s["time_base"]); seq=[p for p in probe["packets"] if p["stream_index"]==s["index"]]
        sig=[(int(p["pts"])*b,int(p["dts"])*b,p["flags"],int(p["size"]),p["data_hash"]) for p in seq]
        assert sig and all(y[0]>x[0] for x,y in zip(sig,sig[1:]))
        return sig
    vs=signature(v); dur=float(vs[-1][0]-vs[0][0]); assert dur>=6
    if source: return vs
    # Full native-size decode (no FPS conversion) and complete native stereo PCM.
    frames=call("ffmpeg","-nostdin","-v","error","-i",str(file),"-map","0:v","-fps_mode","passthrough","-f","framemd5","-").decode()
    vhash=tuple(s.split(",")[-1].strip() for s in frames.splitlines() if s and not s.startswith("#"))
    assert len(vhash)==len(vs) and len(set(vhash))>2
    pcm=call("ffmpeg","-nostdin","-v","error","-i",str(file),"-map","0:a","-ac","2","-ar","44100","-f","s16le","-")
    aa=array.array("h");aa.frombytes(pcm);peak=max(map(abs,aa),default=0);assert peak>0 and len(aa)>=6*2*44100
    summary=dict(videoFrames=len(vs),distinctFrames=len(set(vhash)),decodedPCMHash=hashlib.sha256(pcm).hexdigest(),
                 audioPeak=peak,avEndMs=avms,videoSeconds=dur,audioPackets=len(signature(a)))
    return vs,signature(a),vhash,summary
def shell(*args):return call("adb","shell","-T",*args,timeout=15)
def file_on_guest(name):
    p=sp.run(["adb","exec-out","run-as",APP,"cat",DIR+"/"+name],stdout=sp.PIPE,stderr=sp.DEVNULL,timeout=12)
    return p.stdout if p.returncode==0 and not p.stdout.startswith((b"cat: ",b"run-as: ")) else b""
def permit(tag,passed):shell("run-as",APP,"touch",DIR+"/"+("pass-" if passed else "fail-")+tag)
def seed():
    show={"openingDemoSeen":True,"screenMode":1,"k68":1,"k23":1,"k19":0,"k45":0,"k47":0,"k6":2,"k22":1,"k0":2,"k2":0,"k8":1,"k36":1}
    for name,flags in (("show",show),("updates",{"checkOnLaunch":False,"includeBetaUpdates":False})):
        data='<?xml version="1.0" encoding="utf-8"?><map>'+''.join('<%s name="%s" value="%s"/>'%("boolean" if isinstance(v,bool) else "int",k,str(v).lower()) for k,v in flags.items())+'</map>'
        sp.run(["adb","shell","-T","run-as "+APP+" sh -c 'mkdir -p shared_prefs; cat > shared_prefs/"+name+".xml'"],input=data.encode(),check=True)
def main():
    seed();results=[];control=src=None; log=open(OUT/"instrumentation.txt","w")
    cmd=["adb","shell","-T","am","instrument","-w","-r","-e","arAb","1","cn.sky.bloom.test/cn.sky.bloom.StartupNoticeInstrumentation"]
    proc=sp.Popen(cmd,stdout=log,stderr=sp.STDOUT);tag=None
    try:
        for tag in TAGS:
            limit=time.monotonic()+(210 if tag=="0A" else 115);raw=b""
            while time.monotonic()<limit and proc.poll() is None:
                raw=file_on_guest("ready-"+tag+".json")
                if raw:break
                time.sleep(.35)
            if not raw:raise RuntimeError("arm did not reach original gates: "+tag)
            rec=json.loads(raw);write(tag+"-raw.json",rec)
            if src is None:
                data=file_on_guest("source.mp4");assert 0<len(data)<=8*1024**2 and hashlib.sha256(data).hexdigest()==rec["inputSha"]
                path=OUT/"source.mp4";path.write_bytes(data);src=validate(path,True)
            row=int(rec["row"]);assert row>0
            f=OUT/(tag+".mp4");data=call("adb","exec-out","content","read","--uri","content://media/external/video/media/"+str(row))
            assert 0<len(data)<=8*1024**2;f.write_bytes(data)
            vs,ass,vhash,summary=validate(f);assert vs==src,"saved AVC changed vs frozen original"
            eq=(vs,ass,vhash,summary["decodedPCMHash"],rec["inputSha"],rec["timelineSha"],rec["lastVideoPts"],rec["exportOffset"],rec["eventCount"])
            if control is None:control=eq
            assert eq==control,"AVC/AAC/PCM or frozen workload differed"
            rec.update(summary);results.append(rec);write("observations.json",results)
            permit(tag,True);print(tag,rec,flush=True)
        proc.wait(timeout=30);log.flush();assert "AR_ABBA_ALL_PASS" in (OUT/"instrumentation.txt").read_text()
        a,b,c,d=[r["rowWallMs"] for r in results];bands=max(abs(a-d),abs(b-c))
        print("paired A0-B1 / A3-B2 ms:",a-b,d-c,"max within-arm spread",bands,
             "consistent simulator timing signal",min(a-b,d-c)>max(.05*max(a,d),bands),flush=True)
    except BaseException:
        if tag:
            try:
                partial=file_on_guest("progress-"+tag+".json")
                if partial:(OUT/(tag+"-progress.json")).write_bytes(partial)
                permit(tag,False)
            except Exception:pass
        try:proc.wait(timeout=8)
        except sp.TimeoutExpired:proc.terminate()
        raise
    finally:log.close()
if __name__=="__main__":
    if len(sys.argv)==3 and sys.argv[1]=="--camera":marker_png(pathlib.Path(sys.argv[2]))
    else:main()
