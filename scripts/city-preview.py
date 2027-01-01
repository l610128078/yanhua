"""Silent original side-by-side preview rendered from Java Show particle streams."""
import ctypes as c, os, re, random, subprocess
import numpy as np
from PIL import Image,ImageDraw,ImageFont
os.environ["EGL_PLATFORM"]="surfaceless"
E=c.CDLL("libEGL.so.1")
G=c.CDLL("libGLESv2.so.2")
I=c.c_int; P=c.c_void_p; F=c.c_float
def ints(*xs): return (I*len(xs))(*xs)
for f in [E.eglGetDisplay,E.eglCreatePbufferSurface,E.eglCreateContext]: f.restype=P
midsummer=os.environ.get("MIDSUMMER")=="1"
W,H=(1008,672) if midsummer else (640,480)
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
clouds=program(source.split("static int cloudProgram(){",1)[1].split("program(",1)[1].split(");\n  }",1)[0])
G.glEnable(3042)
im=c.create_string_buffer(W*H*4)
def draw_stream(f,p,cloud):
    nn=f.read(4)
    if len(nn)!=4:raise EOFError("particle header")
    count=int.from_bytes(nn,"big"); data=f.read(count*32)
    assert len(data)==count*32
    if not count:return
    block=c.create_string_buffer(data)
    G.glUseProgram(p)
    G.glBlendFunc(770,771) if cloud else G.glBlendFunc(1,1)
    G.glUniform1f(G.glGetUniformLocation(p,b"w"),F(W*.5))
    for name,offset,components in [(b"a",0,3),(b"rgb",12,3),(b"delta",24,2)]:
        loc=G.glGetAttribLocation(p,name)
        G.glEnableVertexAttribArray(loc)
        G.glVertexAttribPointer(loc,components,5126,0,32,c.byref(block,offset))
    G.glDrawArrays(0,0,count)
# Original, independently drawn generic skyline, used as a common comparison
# background. No pixels or music from third-party footage are used.
rng=random.Random(947)
bg=Image.new("RGB",(W,H)); pix=bg.load()
for y in range(H):
    v=y/H
    for x in range(W):
        pix[x,y]=(int(6+8*v),int(9+10*v),int(20+15*v))
d=ImageDraw.Draw(bg)
for layer in range(3):
    x=-4
    while x<W:
        ww=rng.randint(8,26)
        y=(H-35+layer*16-rng.randint(8,32)) if midsummer else 304+layer*26-rng.randint(8,62)
        d.rectangle((x,y,x+ww,H),fill=(9-layer,13-layer,22-layer*3))
        for wy in range(y+6,H,7+layer):
            for wx in range(x+3,x+ww-2,5):
                if rng.random()<.16-layer*.02:
                    col=rng.choice([(62,54,41),(44,45,40),(83,57,33),(31,40,55)])
                    d.rectangle((wx,wy,wx+1,wy+1),fill=col)
        x+=ww+rng.randint(1,5)
background=np.asarray(bg,dtype=np.uint16)
font=ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",22,index=2)
small=ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",15,index=2)
def render(f):
    G.glClearColor(F(0),F(0),F(0),F(1));G.glClear(16384)
    draw_stream(f,clouds,True);draw_stream(f,lights,False)
    G.glReadPixels(0,0,W,H,6408,5121,im)
    raw=np.frombuffer(im.raw,dtype=np.uint8).reshape(H,W,4)[::-1,:,:3]
    return Image.fromarray(np.clip(raw.astype(np.uint16)+background,0,255).astype(np.uint8))
if midsummer:
    ff=subprocess.Popen(["ffmpeg","-y","-loglevel","error","-f","rawvideo","-pix_fmt","rgb24","-s",f"{W}x{H}",
        "-r","24","-i","-","-f","s16le","-ar","44100","-ac","2","-i","out/demo.pcm","-c:a","aac","-c:v","libx264","-preset","veryfast","-crf","17","-pix_fmt","yuv420p",
        "-movflags","+faststart","out/Midsummer.mp4"],stdin=subprocess.PIPE)
    with open("out/midsummer","rb") as f:
        for i in range(816):
            ff.stdin.write(render(f).tobytes())
    ff.stdin.close()
    raise SystemExit(ff.wait())
ff=subprocess.Popen(["ffmpeg","-y","-loglevel","error","-f","rawvideo","-pix_fmt","rgb24","-s","1280x536",
   "-r","20","-i","-","-an","-c:v","libx264","-preset","veryfast","-crf","18","-pix_fmt","yuv420p",
   "-movflags","+faststart","out/SkyBloom-1.8.7-CityComparison.mp4"],stdin=subprocess.PIPE)
with open("out/city-particles","rb") as f:
    for i in range(160):
        comp=Image.new("RGB",(1280,536),(13,17,31))
        draw=ImageDraw.Draw(comp)
        draw.text((15,4),"原满天 · 最高档",font=font,fill=(225,231,247))
        draw.text((655,4),"新版除夕 · 万家齐放",font=font,fill=(255,205,142))
        comp.paste(render(f),(0,34));comp.paste(render(f),(640,34))
        draw.line((639,0,639,514),fill=(172,171,183),width=1)
        draw.text((15,516),"同一模拟视角 · 原创城市示意背景 · 非实拍 · 无配乐",font=small,fill=(174,185,209))
        if i==60:comp.save("out/SkyBloom-1.8.7-CityComparison.jpg",quality=95)
        ff.stdin.write(comp.tobytes())
ff.stdin.close()
assert ff.wait()==0
