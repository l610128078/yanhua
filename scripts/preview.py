import ctypes as c,os,re,numpy as np,subprocess
os.environ['EGL_PLATFORM']='surfaceless'
E=c.CDLL('libEGL.so.1');G=c.CDLL('libGLESv2.so.2')
P=c.c_void_p;I=c.c_int;F=c.c_float
def arr(*a):return (I*len(a))(*a)
for f in [E.eglGetDisplay,E.eglCreatePbufferSurface,E.eglCreateContext]:f.restype=P
d=P(E.eglGetDisplay(0));assert E.eglInitialize(d,None,None)
config=P();n=I();assert E.eglChooseConfig(d,arr(12339,1,12352,4,12324,8,12323,8,12322,8,12344),c.byref(config),1,c.byref(n)) and n.value
atlas=os.environ.get('ATLAS')=='1'
spinner=os.environ.get('SPINNER')=='1'
w,h=(640,640) if atlas else (960,1280)
s=P(E.eglCreatePbufferSurface(d,config,arr(12375,w,12374,h,12344)))
context=P(E.eglCreateContext(d,config,None,arr(12440,2,12344)))
assert E.eglMakeCurrent(d,s,s,context)
src=open('app/src/main/java/cn/sky/bloom/Lens.java').read()
src=re.sub(r'"\s*\+\s*"','',src).replace(' =\n        program(\n            ','=program(')
for pair in ['camera','lights']:
 p=G.glCreateProgram()
 for code,k in zip(re.findall('"([^"]+)"',src.split(pair+'=program(')[1].split('");')[0]+'"'),[35633,35632]):
  sh=G.glCreateShader(k);a=c.c_char_p(code.replace('\\n','\n').encode())
  G.glShaderSource(sh,1,c.byref(a),None);G.glCompileShader(sh);G.glAttachShader(p,sh)
  buf=c.create_string_buffer(4096);G.glGetShaderInfoLog(sh,4096,None,buf);print(buf.value)
 G.glLinkProgram(p);G.glGetProgramiv(p,35714,c.byref(n));assert n.value
G.glUseProgram(p);G.glEnable(3042);G.glBlendFunc(1,1);G.glUniform1f(G.glGetUniformLocation(p,b'w'),F(w*.5));G.glClearColor(F(.016),F(.028),F(.068),F(1))
if atlas:
 ff=subprocess.Popen("ffmpeg -y -loglevel error -f rawvideo -pix_fmt rgba -s 640x640 -i - -vf vflip,scale=256:256,tile=8x6 -frames:v 1 -q:v 2 app/src/main/assets/flowers.jpg".split(),stdin=subprocess.PIPE)
elif spinner: ff=subprocess.Popen('ffmpeg -y -loglevel error -f rawvideo -pix_fmt rgba -s 960x1280 -r 30 -i - -vf vflip -pix_fmt yuv420p -c:v libx264 -preset veryfast -crf 17 -movflags +faststart out/spinner-preview.mp4'.split(),stdin=subprocess.PIPE)
else: ff=subprocess.Popen('ffmpeg -y -loglevel error -y -f rawvideo -pix_fmt rgba -s 960x1280 -r 30 -i - -f s16le -ar 44100 -ac 2 -i out/demo.pcm -vf vflip -pix_fmt yuv420p -c:v libx264 -preset veryfast -crf 16 -c:a aac -movflags +faststart out/preview.mp4'.split(),stdin=subprocess.PIPE)
f=open('out/particles','rb');im=c.create_string_buffer(w*h*4)
for i in range(48 if atlas else 220 if spinner else 420):
 count=int.from_bytes(f.read(4),'big');b=c.create_string_buffer(f.read(count*32))
 G.glClear(16384)
 for key,offset in [(b'a',0),(b'rgb',12),(b'delta',24)]:
  loc=G.glGetAttribLocation(p,key);G.glEnableVertexAttribArray(loc);G.glVertexAttribPointer(loc,2 if offset==24 else 3,5126,0,32,c.byref(b,offset))
 G.glDrawArrays(0,0,count);G.glReadPixels(0,0,w,h,6408,5121,im);ff.stdin.write(im.raw)
ff.stdin.close();assert ff.wait()==0
