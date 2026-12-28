"""Offline evidence-gate controls. No Android execution, no network, no user media."""
import pathlib,sys,tempfile,subprocess,copy,shutil
import run as ab
def bad(fn):
    try:fn()
    except (ValueError,AssertionError):return
    raise AssertionError("negative control was not rejected")
def main(src):
    raw=pathlib.Path(src).read_bytes()
    rows=[];pos=0
    while True:
        n=min(1024,ab.N-pos);rows.append([str(len(rows)),str(pos),str(n),str(pos*1000000//44100),str(4 if n==0 else 0),"4096",ab.sha(raw[pos*4:(pos+n)*4])])
        pos+=n
        if not n:break
    meta={"inputSha":ab.sha(raw),"frames":ab.N,"inputs":len(rows)}
    def enc(a):return ("\n".join("\t".join(r) for r in a)+"\n").encode()
    ab.inputs(enc(rows),raw,meta);controls=0
    for row,k,val in [(0,1,"1"),(1,2,"1"),(3,3,"0"),(0,4,"4"),(-1,4,"0"),(1,5,"64"),(5,6,"wrong")]:
        y=copy.deepcopy(rows);y[row][k]=val;bad(lambda:ab.inputs(enc(y),raw,meta));controls+=1
    bad(lambda:ab.inputs(enc(rows[:-1]),raw,meta));bad(lambda:ab.inputs(enc(rows),bytes([raw[0]^1])+raw[1:],meta))
    with tempfile.TemporaryDirectory() as d:
        d=pathlib.Path(d)
        for name,volume in [("gold","1.0"),("changed","0.7")]:
            f=d/(name+".m4a")
            ab.cmd(["ffmpeg","-nostdin","-v","error","-f","s16le","-ar","44100","-ac","2","-i",str(src),"-af","volume="+volume,"-c:a","aac","-b:a","192k",str(f)])
        gold=ab.media(d/"gold.m4a");c=ab.media(d/"changed.m4a")
        ab.equivalent((("fixed",rows),gold),(("fixed",rows),gold))
        bad(lambda:ab.equivalent((("fixed",rows),gold),(("fixed",rows),c)))
        for k in ["AUHash","decodedPcmSha","duration","extra","endPTS"]:
            other=dict(gold);other[k]="bad";bad(lambda:ab.equivalent((("fixed",rows),gold),(("fixed",rows),other)))
        bad(lambda:ab.equivalent((("fixed",rows),gold),(("other",rows),gold)))
    def gain(a):
        return ab.gain({k:{"wallNs":int(v*1e9)} for k,v in zip(["A0","B1","B2","A3"],a)})[-1]
    assert gain([22,18,18.2,22.1]) and not gain([22,21.4,21.5,22]) and not gain([23,18,22.5,21.5]) and not gain([26,19,19.5,22])
    print("OFFLINE_AB_GATES_PASS paired PCM/n/PTS/short/EOS, wrong AU/decoded/config/timestamps/codec controls, ABBA drift/sign thresholds",controls)
if __name__=="__main__":main(sys.argv[1])
