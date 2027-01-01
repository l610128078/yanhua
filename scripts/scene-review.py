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
W,H=(640,480)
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
from pathlib import Path
directory=Path("out/scene-review")
font=ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",20,index=2)
small=ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",14,index=2)
def render(f,background=False,night=False):
    G.glDisable(3089);G.glClearColor(F(.02),F(.028),F(.062),F(1));G.glClear(16384)
    if background and not night:
        # Matching synthetic contrast skyline fixture (not actual camera).
        G.glClearColor(F(.15),F(.23),F(.35),F(1));G.glClear(16384)
        G.glEnable(3089);G.glClearColor(F(.028),F(.031),F(.042),F(1))
        for x in range(64):
            top=32+6+(x//9)%3*4
            G.glScissor(x*10,0,10,int(top*H/64));G.glClear(16384)
        G.glDisable(3089)
    draw_stream(f,clouds,True);draw_stream(f,lights,False)
    G.glReadPixels(0,0,W,H,6408,5121,im)
    return Image.fromarray(np.frombuffer(im.raw,dtype=np.uint8).reshape(H,W,4)[::-1,:,:3].copy())
def ffmpeg(name,width,height,pcm=None):
    command=["ffmpeg","-y","-loglevel","error","-f","rawvideo","-pix_fmt","rgb24","-s",f"{width}x{height}","-r","20","-i","-"]
    if pcm:command+=["-f","s16le","-ar","44100","-ac","2","-i",str(directory/pcm),"-c:a","aac","-b:a","160k"]
    else:command+=["-an"]
    command+=["-c:v","libx264","-preset","veryfast","-crf","20","-pix_fmt","yuv420p","-movflags","+faststart",str(directory/name)]
    return subprocess.Popen(command,stdin=subprocess.PIPE)
names=["地面 · 1.5m","楼顶 · 60m","山顶 · 300m","江畔 · 对岸燃放","自定义 · 300m / 450m"]
ff=ffmpeg("SkyBloom-v1.10.0-review-Viewpoints.mp4",W,H+56,"scenes.pcm")
with (directory/"scenes.bin").open("rb") as f:
    for i in range(5*8*20):
        comp=Image.new("RGB",(W,H+56),(12,18,31));draw=ImageDraw.Draw(comp)
        draw.text((12,5),names[i//160],font=font,fill=(255,211,148))
        draw.text((300,10),"相同机位路径 / 模拟高度",font=small,fill=(208,216,235))
        comp.paste(render(f),(0,30))
        draw.text((12,H+34),"虚拟场景 · 同一随机种子、投影与转动路径 · 实际手机效果待测",font=small,fill=(208,216,235))
        ff.stdin.write(comp.tobytes())
ff.stdin.close();assert ff.wait()==0
ff=ffmpeg("SkyBloom-v1.10.0-review-Density.mp4",W*2,H+56,"density.pcm")
with (directory/"density.bin").open("rb") as f:
    for i in range(10*20):
        comp=Image.new("RGB",(W*2,H+56),(12,18,31));draw=ImageDraw.Draw(comp)
        draw.text((12,5),"旧版最高档",font=font,fill=(208,216,235));draw.text((W+12,5),"新版万家齐放 · 350%",font=font,fill=(255,211,148))
        comp.paste(render(f),(0,30));comp.paste(render(f),(W,30))
        draw.text((12,H+34),"同一视角、随机种子与主花配置 · 离线模拟 · 声音为新版",font=small,fill=(208,216,235))
        ff.stdin.write(comp.tobytes())
ff.stdin.close();assert ff.wait()==0
ff=ffmpeg("SkyBloom-v1.10.0-review-Skyline.mp4",W*2,H+56)
with (directory/"mask.bin").open("rb") as f:
    for i in range(8*20):
        dark=i>=100;comp=Image.new("RGB",(W*2,H+56),(12,18,31));draw=ImageDraw.Draw(comp)
        draw.text((12,5),"遮挡关闭",font=font,fill=(208,216,235));draw.text((W+12,5),"自动遮挡 · "+("模拟夜间回退" if dark else "合成轮廓"),font=font,fill=(255,211,148))
        comp.paste(render(f,True,dark),(0,30));comp.paste(render(f,True,dark),(W,30))
        draw.text((12,H+34),"合成相机采样测试（非实拍），夜间低置信度逐渐减弱遮挡",font=small,fill=(208,216,235))
        ff.stdin.write(comp.tobytes())
ff.stdin.close();assert ff.wait()==0
