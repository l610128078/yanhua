"""From repo root run python scripts/check-foreground-gl.py with NumPy + Mesa EGL/GLES2.
Compile the external-camera shader, then exercise its compositing code with
a 2D texture standing in for camera input. The bottom half simulates a lit
building with a large exposure change since the previous camera sample.
"""
import ctypes as c, os, re
import numpy as np

os.environ["EGL_PLATFORM"]="surfaceless"
E=c.CDLL("libEGL.so.1")
G=c.CDLL("libGLESv2.so.2")
I=c.c_int; P=c.c_void_p; F=c.c_float
def ints(*xs): return (I*len(xs))(*xs)
for f in [E.eglGetDisplay,E.eglCreatePbufferSurface,E.eglCreateContext]: f.restype=P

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
src=source.split("    camera =",1)[1].split("program(",1)[1].split(");\n    lights",1)[0]
program(src)
p=program(src.replace("samplerExternalOES","sampler2D"))
G.glUseProgram(p)
def loc(name):return G.glGetUniformLocation(p,name.encode())
quad=np.array([[-1,-1,0,0],[1,-1,1,0],[-1,1,0,1],[1,1,1,1]],dtype='f')
a=G.glGetAttribLocation(p,b'a')
G.glVertexAttribPointer(a,4,5126,0,16,P(quad.ctypes.data));G.glEnableVertexAttribArray(a)
for n,key in [(3,'warp'),(4,'m')]:
    mat=np.eye(n,dtype='f')
    getattr(G,'glUniformMatrix%dfv'%n)(loc(key),1,0,P(mat.ctypes.data))
G.glUniform1f(loc('opening'),F(1));G.glUniform1f(loc('restore'),F(1))
G.glUniform1i(loc("matte"),1);G.glUniform1i(loc("tex"),0)
G.glEnable(3042);G.glBlendFunc(770,771)
def tex(unit,data):
    G.glActiveTexture(33984+unit);G.glBindTexture(3553,unit+1)
    for param,v in [(10240,9729),(10241,9729),(10242,33071),(10243,33071)]:G.glTexParameteri(3553,param,v)
    G.glTexImage2D(3553,0,6408,160,160,0,6408,5121,P(data.ctypes.data))
def draw(camera,mask,w,h):
    tex(0,camera);tex(1,mask)
    G.glViewport(0,0,w,h);G.glClearColor(F(1),F(0),F(1),F(1));G.glClear(16384)
    G.glDrawArrays(5,0,4)
    output=np.empty((h,w,4),dtype='uint8')
    G.glReadPixels(0,0,w,h,6408,5121,P(output.ctypes.data))
    assert G.glGetError()==0
    return output
for w,h in [(240,480),(640,320)]:
    mask=np.zeros((160,160,4),'u1');mask[:80,:]=[20,20,20,255];mask[80:,:]=[100,175,220,0]
    data=mask.copy();data[:80,:,:]=[230,170,100,255]
    result=draw(data,mask,w,h)
    assert np.all(result[:h//2-4,:,1]==170)
    assert np.all(result[h//2+4:,:,1]==0)
    mask[:80,:,3]=180
    G.glUniform1f(loc("restore"),F(2))
    floor=draw(data,mask,w,h)
    assert np.all(floor[:h//2-4,:,1]==0)
    mask[:80,:,3]=255
    wall=draw(data,mask,w,h)
    assert np.all(wall[:h//2-4,:,1]==170)
    G.glUniform1f(loc("restore"),F(1))
# One texel of residual motion after reprojection. The current camera
# edge overrides a stale mask on either side without blurring the camera.
mask=np.zeros((160,160,4),'u1')
mask[:,:80]=[55,54,52,255];mask[:,80:]=[130,185,231,0]
for offset in [-1,1]:
    frame=np.roll(mask,offset,axis=1)
    result=draw(frame,mask,160,160)
    assert np.all(result[:,3:80+offset,1]==54)
    assert np.all(result[:,80+offset:-3,1]==0)
print("PASS GLES shader linkage + two target aspects + lit facade")
