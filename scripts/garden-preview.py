"""Silent original side-by-side preview rendered from Java Show particle streams."""
import ctypes as c, io, os, re, random, struct, subprocess, sys, time, hashlib, json
import numpy as np
from PIL import Image,ImageDraw,ImageFont
os.environ["EGL_PLATFORM"]="surfaceless"
E=c.CDLL("libEGL.so.1")
G=c.CDLL("libGLESv2.so.2")
I=c.c_int; P=c.c_void_p; F=c.c_float
def ints(*xs): return (I*len(xs))(*xs)
for f in [E.eglGetDisplay,E.eglCreatePbufferSurface,E.eglCreateContext]: f.restype=P
midsummer=os.environ.get("MIDSUMMER")=="1"
qa=os.environ.get("GARDEN_QA")
if qa not in (None,"landscape","portrait"): raise ValueError("GARDEN_QA orientation")
W,H=(1920,1080) if qa=="landscape" else (1080,1920) if qa=="portrait" else (640,480)
D=P(E.eglGetDisplay(0)); assert E.eglInitialize(D,None,None)
config=P(); n=I()
assert E.eglChooseConfig(D,ints(12339,1,12352,4,12324,8,12323,8,12322,8,12344),c.byref(config),1,c.byref(n)) and n.value
surface=P(E.eglCreatePbufferSurface(D,config,ints(12375,W,12374,H,12344)))
context=P(E.eglCreateContext(D,config,None,ints(12440,2,12344)))
assert E.eglMakeCurrent(D,surface,surface,context)
G.glViewport(0,0,W,H)
source=open("app/src/main/java/cn/sky/bloom/Lens.java",encoding="utf8").read()
def program(block):
    # Split precisely on the separator between vertex and fragment literal arguments.
    vs,fs=re.split(r'"\s*,\s*"',block,maxsplit=1)
    vs=vs+'"'; fs='"'+fs
    p=G.glCreateProgram()
    for text,kind in [(vs,35633),(fs,35632)]:
        code="".join(re.findall(r'"([^"]*)"',text)).replace("\\n","\n")
        sh=G.glCreateShader(kind)
        ptr=c.c_char_p(code.encode());G.glShaderSource(sh,1,c.byref(ptr),None)
        G.glCompileShader(sh); ok=I();G.glGetShaderiv(sh,35713,c.byref(ok))
        if not ok.value:
            log=c.create_string_buffer(4096);G.glGetShaderInfoLog(sh,4096,None,log);raise RuntimeError(log.value)
        G.glAttachShader(p,sh)
    G.glLinkProgram(p);ok=I();G.glGetProgramiv(p,35714,c.byref(ok));assert ok.value
    return p
lights=program(source.split("static int lightProgram(){",1)[1].split("program(",1)[1].split(");\n    return lights;",1)[0])
clouds=program(source.split("static int gardenCloudProgram(){",1)[1].split("program(",1)[1].split(");\n  }",1)[0])
G.glEnable(3042)
im=c.create_string_buffer(W*H*4)
def draw_stream(f,p,cloud,fade=1,clip=(0,0,1)):
    nn=f.read(4)
    if len(nn)!=4:raise EOFError("particle header")
    count=int.from_bytes(nn,"big"); data=f.read(count*32)
    assert len(data)==count*32
    if not count:return
    block=c.create_string_buffer(data)
    G.glUseProgram(p)
    G.glBlendFunc(770,771) if cloud else G.glBlendFunc(1,1)
    G.glUniform1f(G.glGetUniformLocation(p,b"w"),F(W*.5))
    if cloud:G.glUniform1f(G.glGetUniformLocation(p,b"fade"),F(fade))
    G.glUniform3f(G.glGetUniformLocation(p,b"clipLine"),*[F(v) for v in clip])
    for name,offset,components in [(b"a",0,3),(b"rgb",12,3),(b"delta",24,2)]:
        loc=G.glGetAttribLocation(p,name)
        G.glEnableVertexAttribArray(loc)
        G.glVertexAttribPointer(loc,components,5126,0,32,c.byref(block,offset))
    G.glDrawArrays(0,0,count)
from pathlib import Path
directory=Path("out/garden/qa" if qa else "out/garden")
def render(f,background=False,night=False):
    G.glDisable(3089);G.glClearColor(F(.006),F(.01),F(.022),F(1));G.glClear(16384)
    if background and not night:
        # Matching synthetic contrast skyline fixture (not actual camera).
        G.glClearColor(F(.15),F(.23),F(.35),F(1));G.glClear(16384)
        G.glEnable(3089);G.glClearColor(F(.028),F(.031),F(.042),F(1))
        for x in range(64):
            top=32+6+(x//9)%3*4
            G.glScissor(x*10,0,10,int(top*H/64));G.glClear(16384)
        G.glDisable(3089)
    bands=int.from_bytes(f.read(4),"big")
    assert 3<=bands<=6
    for band in range(bands):
        draw_stream(f,clouds,True);draw_stream(f,lights,False)
    G.glReadPixels(0,0,W,H,6408,5121,im)
    return Image.fromarray(np.frombuffer(im.raw,dtype=np.uint8).reshape(H,W,4)[::-1,:,:3].copy())
def ffmpeg(name,width,height,pcm=None):
    command=["ffmpeg","-y","-loglevel","error","-f","rawvideo","-pix_fmt","rgb24","-s",f"{width}x{height}","-r","30" if qa else "20","-i","-"]
    if pcm:command+=["-f","s16le","-ar","44100","-ac","2","-i",str(directory/pcm),"-c:a","aac","-b:a","160k"]
    else:command+=["-an"]
    command+=["-c:v","libx264","-preset","veryfast","-crf","20","-pix_fmt","yuv420p","-movflags","+faststart",str(directory/name)]
    return subprocess.Popen(command,stdin=subprocess.PIPE)

if qa:
    # Every frame is generated from the real host Show buffer, not expanded
    # from the 20 fps preview; export never uses any reference video/audio.
    start=time.perf_counter();elapsed=[];digests=set();repeat=0;previous=None
    with (directory/(qa+".bin")).open("rb") as f:
        ff=ffmpeg(qa+".mp4",W,H,qa+".pcm")
        for i in range(900):
            tick=time.perf_counter();img=render(f);raw=img.tobytes()
            digest=hashlib.sha256(raw).digest();digests.add(digest)
            if digest==previous:repeat+=1
            previous=digest
            elapsed.append((time.perf_counter()-tick)*1000)
            ff.stdin.write(raw)
            if i in (189,300,480,504,505,507,899):img.save(directory/f"{qa}-{i}.jpg",quality=92)
            if (i+1)%150==0:print(qa,i+1,"/900",flush=True)
        assert f.read(1)==b"","unexpected extra frames"
        ff.stdin.close();assert ff.wait()==0
    result={"direction":qa,"width":W,"height":H,"frames":900,"raw_unique":len(digests),"consecutive_repeat":repeat,
        "GLES_host_ms_p50":float(np.percentile(elapsed,50)),"GLES_host_ms_p95":float(np.percentile(elapsed,95)),
        "GLES_host_ms_max":float(max(elapsed)),"elapsed_s":time.perf_counter()-start,
        "audio_pcm_bytes":(directory/(qa+".pcm")).stat().st_size}
    assert len(digests)>880 and repeat<20 and result["audio_pcm_bytes"]==30*44100*4,result
    (directory/(qa+".json")).write_text(json.dumps(result,indent=2),encoding="utf8")
    print(json.dumps(result),flush=True);sys.exit(0)

# Exact GLES shaders + blend modes on a deterministic overlapping fixture.
# Draw a red virtual spark behind/in front of blue smoke and compare its
# contribution. No actual camera image, no source-video pixels.
def one(values):
    return io.BytesIO(struct.pack(">I",1)+struct.pack("=8f",*values))
def probe(order,fade=1,clip=(0,0,1)):
    G.glClearColor(F(0),F(0),F(0),F(1));G.glClear(16384)
    for kind in order:
        if kind=="smoke":draw_stream(one((0,0,.55,.06,.17,.78,.90,2.3)),clouds,True,fade,clip)
        else:draw_stream(one((0,0,.16,.82,.05,.03,0,0)),lights,False,1,clip)
    G.glReadPixels(W//2,H//2,1,1,6408,5121,im)
    return tuple(im.raw[:3])
behind=probe(("spark","smoke"));front=probe(("smoke","spark"))
bare=probe(("spark",));faded=probe(("smoke",),0);clipped=probe(("spark","smoke"),1,(0,0,-1))
assert front[0]>behind[0]+30,(behind,front)
assert front[2]>bare[2]+30,(front,bare)
assert faded==(0,0,0) and clipped==(0,0,0),(faded,clipped)
print("PASS GLES overlapping smoke occludes rear spark, front spark remains bright, zero fade and horizon clip",behind,front,bare)
# Verify aspect and orientation from the exact shader, not a mock.
def form(seed,mask=False):
    G.glClearColor(F(0),F(0),F(0),F(1));G.glClear(16384)
    draw_stream(one((0,0,.64,.70,.70,.70,.92,seed)),clouds,True)
    G.glReadPixels(0,0,W,H,6408,5121,im)
    gray=np.frombuffer(im.raw,dtype=np.uint8).reshape(H,W,4)[:,:,0]
    ys,xs=np.where(gray>max(8,gray.max()*.15))
    return (gray>max(8,gray.max()*.15)).copy() if mask else (xs.max()-xs.min()+1,ys.max()-ys.min()+1,len(xs))
puff=form(2.3);horizontal=form(-1.05);vertical=form(-1.45);veil=form(-17.05)
assert horizontal[0]>horizontal[1]*2.6 and vertical[1]>vertical[0]*2.6,(horizontal,vertical)
assert veil[1]>horizontal[1]*1.5 and veil[1]<puff[1]*.85,(veil,horizontal,puff)
print("PASS GLES soft puff, oriented wisp and translucent veil",puff,horizontal,vertical,veil)
# Real shader morphology has seeded non-circular texture and stable silhouettes.
masks=[form(seed,True) for seed in [.42,1.22,2.3,3.18,4.07]]
overlap=[np.sum(a&b)/np.sum(a|b) for i,a in enumerate(masks) for b in masks[i+1:]]
assert min(overlap)<.88 and min(overlap)>.45,overlap
assert np.array_equal(masks[2],form(2.3,True)),"stable detached morph"
print("PASS GLES irregular independent smoke masks, min IoU",round(min(overlap),3))

# Real shader: six adjacent short luminous chords form a continuous line.
G.glClearColor(F(0),F(0),F(0),F(1));G.glClear(16384)
for k in range(6):
    # width .014 NDC, chord .12 NDC. The actual shader covers the full chord
    # at this fixed projected length and each adjacent pair shares an endpoint.
    draw_stream(one((-.30+k*.12,0,.014,.75,.85,1.,.12/.014,0)),lights,False)
G.glReadPixels(0,0,W,H,6408,5121,im)
pixels=np.frombuffer(im.raw,dtype=np.uint8).reshape(H,W,4)
row=pixels[H//2,int(W*.33):int(W*.67),2]
assert np.min(row)>14,("gap in actual luminous chord chain",row.min())
print("PASS GLES continuous virtual filament chain min blue",int(row.min()))
# Five actual independent previews, with the same depth composition as live rendering.
with (directory/"tiles.bin").open("rb") as f:
    tiles=Image.new("RGB",(1280,256))
    for i in range(5):
        im2=render(f).resize((256,256),Image.Resampling.LANCZOS)
        tiles.paste(im2,(i*256,0))
    tiles.save("app/src/main/assets/rainbow.jpg",quality=94)
with (directory/"full.bin").open("rb") as f:
    ff=ffmpeg("garden-preview.mp4",W,H)
    for i in range(337):
        img=render(f)
        if i in (126,180,200,229,300,320,334):img.save(directory/f"frame{i}.jpg",quality=94)
        ff.stdin.write(img.tobytes())
    ff.stdin.close()
    assert ff.wait()==0
