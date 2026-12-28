"""Isolated emulator diagnostic only. Never run on a personal device or modify a release."""
import hashlib, json, math, os, pathlib, subprocess as sp, sys, struct, time
from fractions import Fraction
OUT=pathlib.Path("out/codec-ab")
N=531015
def check(c,msg):
    if not c: raise ValueError(msg)
def sha(b): return hashlib.sha256(b).hexdigest()
def cmd(a,*,data=None,timeout=90):
    return sp.run(a,input=data,stdout=sp.PIPE,stderr=sp.PIPE,timeout=timeout,check=True).stdout
def shell(s,**kw):return cmd(["adb","shell","-T",s],**kw)
def pull(label,name,maxbytes):
    b=cmd(["adb","exec-out","run-as","cn.sky.bloom","cat","cache/codec-ab/"+label+"/"+name],timeout=30)
    check(0<len(b)<=maxbytes,"missing/oversized "+name)
    path=OUT/label/name;path.write_bytes(b);return b
def inputs(rows,raw,m):
    rows=[x.split("\t") for x in rows.decode().splitlines()]
    check(len(raw)==N*4 and len(rows)==(N+1023)//1024+1,"wrong input length or batch count")
    for i,row in enumerate(rows):
        k,pos,n,pts,flags,cap=map(int,row[:6]);wantpos=min(i*1024,N);want=min(1024,N-wantpos)
        check(len(row)==7 and k==i and pos==wantpos and n==want and pts==pos*1000000//44100 and flags==(4 if n==0 else 0),"input / EOS contract")
        check(cap>=4*n and row[6]==sha(raw[pos*4:(pos+n)*4]),"source chunk differs")
    check(m["inputSha"]==sha(raw) and m["frames"]==N and m["inputs"]==len(rows),"full queued PCM differs")
    return rows
def media(f):
    args=["ffprobe","-v","error","-show_streams","-show_packets","-show_data_hash","sha256","-of","json",str(f)]
    p=json.loads(cmd(args));f.with_name("packets-streams.json").write_text(json.dumps(p,indent=2))
    check(len(p["streams"])==1,"not an audio-only diagnostic")
    s=p["streams"][0];ps=p["packets"];check(s["codec_name"]=="aac" and s["sample_rate"]=="44100" and s["channels"]==2 and ps,"AAC format")
    check(str(s.get("extradata_hash","")).startswith("SHA256:"),"missing codec configuration hash")
    au=[(x["pts"],x["dts"],x["duration"],x["flags"],x["size"],x["data_hash"]) for x in ps]
    check(all(x[5].startswith("SHA256:") for x in au) and all(b[0]>a[0] for a,b in zip(au,au[1:])),"packet timestamps or hashes")
    pcm=cmd(["ffmpeg","-v","error","-i",str(f),"-map","0:a:0","-acodec","pcm_s16le","-f","s16le","-"])
    check(len(pcm)%4==0 and len(pcm)>16384 and any(pcm[:16384]) and any(pcm[-16384:]),"decoded head/tail silent or missing")
    lo=int(ps[0]["pts"]);end=int(ps[-1]["pts"])+int(ps[-1]["duration"])
    check(abs(float(Fraction(end-lo)*Fraction(s["time_base"])-Fraction(N,44100)))<=.250,"AAC duration vs input target >250ms")
    desc={"codec":s["codec_name"],"profile":s["profile"],"rate":s["sample_rate"],"channels":s["channels"],"timeBase":s["time_base"],
          "start":s.get("start_pts"),"duration":s.get("duration_ts"),"extra":s.get("extradata_hash"),"side":s.get("side_data_list",[]),
          "firstPTS":lo,"endPTS":end,"AUCount":len(au),"AUHash":sha(json.dumps(au,separators=(",",":")).encode()),
          "nativePcmFrames":len(pcm)//4,"decodedPcmSha":sha(pcm),
          "packetEdits":[x.get("side_data_list") for x in ps if x.get("side_data_list")]}
    f.with_name("media.json").write_text(json.dumps(desc,indent=2));return desc
def equivalent(a,b):
    check(a[0]==b[0],"selected codec or complete per-input schema differs")
    check(a[1]==b[1],"AAC AU data/config/timing or decoded PCM differs (not proof of causation if A itself varies)")
def validate_arm(label,raw):
    folder=OUT/label;folder.mkdir(exist_ok=True)
    run=sp.run(["adb","shell","-T","am","instrument","-w","-r","-e","codecAB",label,
                "cn.sky.bloom.test/cn.sky.bloom.StartupNoticeInstrumentation"],stdout=sp.PIPE,stderr=sp.PIPE,timeout=160)
    (folder/"driver.txt").write_bytes(run.stdout);(folder/"driver-stderr.txt").write_bytes(run.stderr)
    meta=pull(label,"metrics.json",65536);m=json.loads(meta)
    check(run.returncode==0 and ("S2_CODEC_AB_OK "+label).encode() in run.stdout and b"INSTRUMENTATION_CODE: -1" in run.stdout and m["complete"],"driver failed: "+str(run.stdout[-1000:]))
    check(m["arm"]==label and m["parallel"] and 0<m["wallNs"]<=75_000_000_000 and m["eosIn"]==m["eosOut"]==m["format"]==1,"arm gate")
    ins=inputs(pull(label,"inputs.tsv",100000),raw,m)
    pull(label,"actual.m4a",2*1024*1024);desc=media(folder/"actual.m4a")
    check(m["released"]>=m["payload"]>0 and m["extraPayload"]<=m["extra"],"output accounting")
    print("CODEC_AB",label,m["codec"],"total_ms",round(m["wallNs"]/1e6,2),"cpu_ms",round(m["saveCpuNs"]/1e6,2),"eligible",m["paired"],"extra",m["extra"],"extra_data",m["extraPayload"],flush=True)
    return m,((m["codec"],ins),desc)
def gain(m):
    aa,b,c,d=[m[k]["wallNs"] for k in ["A0","B1","B2","A3"]]
    g=(aa-b,d-c);noise=max(1_000_000_000,.05*(aa+d)/2,abs(aa-d),abs(b-c))
    return g,noise,min(g)>noise
def run():
    check(shell("getprop ro.kernel.qemu").strip()==b"1","refusing non-synthetic device")
    OUT.mkdir(parents=True,exist_ok=True)
    f=pathlib.Path(os.environ["CODEC_FIXTURE"]);raw=(f/"reference.pcm").read_bytes()
    check(len(raw)==4*N,"wrong host reference")
    eventbytes=(f/"frozen.bin").read_bytes();check(12<len(eventbytes)<65536,"bad fixture")
    shell("run-as cn.sky.bloom mkdir -p cache/codec-ab")
    shell("run-as cn.sky.bloom sh -c 'cat > cache/codec-ab/frozen.bin'",data=eventbytes)
    (OUT/"fixture.json").write_text(json.dumps({"eventSHA256":sha(eventbytes),"referencePCM":sha(raw),"frames":N,"seed":20261229},indent=2))
    metrics={};control=None
    for lab in ["A0","B1","B2","A3"]:
        m,k=validate_arm(lab,raw);metrics[lab]=m
        if lab=="A0":
            control=k
            check(m["extra"]==0 and m["paired"]>=20 and m["pairedInputNs"]>=500_000_000,"HOLD insufficient baseline opportunities for observable effect")
        else:equivalent(control,k)
        if lab.startswith("B"):
            check(m["extra"]==m["paired"] and m["extraPayload"]>=max(5,(m["extraTry"]+9)//10),"HOLD too few useful extra outputs for attribution")
        else:check(m["extra"]==0,"control changed polling")
    gains,noise,ok=gain(metrics)
    summary={"pairGainsMs":[round(x/1e6,3) for x in gains],"minimumRequiredMs":round(noise/1e6,3),
             "boundedEvidence":"diagnostic only; no gallery/device/release claim","result":"coarse-benefit candidate" if ok else "HOLD no separable end-to-end benefit"}
    (OUT/"verdict.json").write_text(json.dumps(summary,indent=2));print(summary,flush=True);check(ok,summary["result"])
if __name__=="__main__":
    try:run()
    except Exception as e:
        OUT.mkdir(parents=True,exist_ok=True)
        if not (OUT/"verdict.json").exists():(OUT/"verdict.json").write_text(json.dumps({"result":"HOLD; no release inference","stoppedAt":str(e),"completedEvidence":[x.name for x in OUT.glob("*/metrics.json")]},indent=2))
        raise
