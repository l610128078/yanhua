"""Headless software proof: Show point buffers + Mix PCM, H.264/AAC, decoded onset measurements.
Not an Android camera/MediaCodec/AudioTrack test."""
import ctypes as c,csv,os,re,subprocess,numpy as np
from pathlib import Path
os.environ['EGL_PLATFORM']='surfaceless'
E=c.CDLL('libEGL.so.1');G=c.CDLL('libGLESv2.so.2')
P=c.c_void_p;I=c.c_int;F=c.c_float
def arr(*a):return (I*len(a))(*a)
for f in [E.eglGetDisplay,E.eglCreatePbufferSurface,E.eglCreateContext]:f.restype=P
display=P(E.eglGetDisplay(0));assert E.eglInitialize(display,None,None)
config=P();n=I()
assert E.eglChooseConfig(display,arr(12339,1,12352,4,12324,8,12323,8,12322,8,12344),c.byref(config),1,c.byref(n)) and n.value
w,h=480,640;surface=P(E.eglCreatePbufferSurface(display,config,arr(12375,w,12374,h,12344)))
ctx=P(E.eglCreateContext(display,config,None,arr(12440,2,12344)))
assert E.eglMakeCurrent(display,surface,surface,ctx)
src=Path('app/src/main/java/cn/sky/bloom/Lens.java').read_text()
src=re.sub(r'"\s*\+\s*"','',src).replace(' =\n        program(\n            ','=program(')
p=G.glCreateProgram()
for code,kind in zip(re.findall('"([^"]+)"',src.split('lights=program(')[1].split('");')[0]+'"'),[35633,35632]):
    sh=G.glCreateShader(kind);a=c.c_char_p(code.replace('\\n','\n').encode())
    G.glShaderSource(sh,1,c.byref(a),None);G.glCompileShader(sh);G.glAttachShader(p,sh)
    status=I();G.glGetShaderiv(sh,35713,c.byref(status));assert status.value
G.glLinkProgram(p);G.glGetProgramiv(p,35714,c.byref(n));assert n.value
G.glUseProgram(p);G.glEnable(3042);G.glBlendFunc(1,1);G.glUniform1f(G.glGetUniformLocation(p,b'w'),F(w*.5));G.glClearColor(F(.016),F(.028),F(.068),F(1))
directory=Path('out/audio-sync')
rows=list(csv.DictReader((directory/'anchors.csv').open()))
# Render actual scene points. Captions identify case and anchor time, not an added flash.
filters=['vflip']
for row in rows:
    k=int(row['case']);mode='SYNC' if row['mode']=='0' else 'SPEED OF SOUND'
    label=f"{mode} | {row['range_m']} m | {'held 2 frames' if int(row['held_frames']) else '30 fps'}"
    filters.append(f"drawtext=text='{label}':x=14:y=14:fontsize=16:fontcolor=white:box=1:boxcolor=black@0.5:enable='between(t,{k*8},{(k+1)*8-.001})'")
cmd=['ffmpeg','-y','-loglevel','error','-f','rawvideo','-pix_fmt','rgba','-s',f'{w}x{h}','-r','30','-i','-','-f','s16le','-ar','44100','-ac','2','-i',str(directory/'demo.pcm'),'-vf',','.join(filters),'-c:v','libx264','-preset','veryfast','-crf','20','-pix_fmt','yuv420p','-c:a','aac','-b:a','192k','-movflags','+faststart','-shortest',str(directory/'AudioSync-proof.mp4')]
ff=subprocess.Popen(cmd,stdin=subprocess.PIPE)
with (directory/'particles.bin').open('rb') as f:
    im=c.create_string_buffer(w*h*4)
    for i in range(len(rows)*8*30):
        count=int.from_bytes(f.read(4),'big');b=c.create_string_buffer(f.read(count*32))
        G.glClear(16384)
        for key,offset,size in [(b'a',0,3),(b'rgb',12,3),(b'delta',24,2)]:
            loc=G.glGetAttribLocation(p,key);G.glEnableVertexAttribArray(loc);G.glVertexAttribPointer(loc,size,5126,0,32,c.byref(b,offset))
        G.glDrawArrays(0,0,count);G.glReadPixels(0,0,w,h,6408,5121,im);ff.stdin.write(im.raw)
ff.stdin.close();assert ff.wait()==0
# Decode actual muxed AAC, not the pre-encode byte array. Read frame PTS and
# compare onset of isolated primary burst against the first rendered flash.
movie=directory/'AudioSync-proof.mp4'
pcm=np.frombuffer(subprocess.check_output(['ffmpeg','-v','error','-i',str(movie),'-vn','-f','s16le','-ar','44100','-ac','2','-']),dtype='<i2').reshape(-1,2).astype(float)
import json
probe=json.loads(subprocess.check_output(['ffprobe','-v','error','-select_streams','v:0','-show_frames','-show_entries','frame=best_effort_timestamp_time','-of','json',str(movie)]))
pts=[float(x['best_effort_timestamp_time']) for x in probe['frames']]
out=['case,mode,range_m,visual_pts_s,audio_onset_s,signed_audio_minus_visual_ms,expected_travel_ms,residual_ms,bright_prev2,bright_prev1,bright_flash']
for row in rows:
    k=int(row['case']);flash=int(row['flash_frame'])+k*240;v=pts[flash]
    target=float(row['audio_target_s'])+k*8;start=max(0,round((target-.05)*44100));end=min(len(pcm),round((target+.10)*44100))
    threshold=100;window=220
    hits=[i for i in range(start,end-window,window) if np.sqrt(np.mean(pcm[i:i+window]**2))>=threshold]
    assert hits, row
    onset=hits[0]/44100;travel=float(row['distance_m'])/343 if row['mode']=='1' else 0
    residual=(onset-v-travel)*1000
    # Check the actual decoded frame ROI, excluding the diagnostic title.
    raw=subprocess.check_output(['ffmpeg','-v','error','-i',str(movie),'-vf',
        f'select=between(n\\,{flash-2}\\,{flash+1}),crop=320:460:80:100','-vsync','0','-f','rawvideo','-pix_fmt','rgb24','-'])
    pixels=np.frombuffer(raw,np.uint8).reshape(-1,460,320,3)
    bright=[int((np.max(frame,axis=2)>175).sum()) for frame in pixels]
    assert bright[0]==bright[1]==0 and bright[2]>50,(row,bright)
    out.append(f"{k},{row['mode']},{row['range_m']},{v:.6f},{onset:.6f},{(onset-v)*1000:+.2f},{travel*1000:.2f},{residual:+.2f},{bright[0]},{bright[1]},{bright[2]}")
    assert abs(residual)<=1000/30,(row,residual)
# First and last cases use the same type, range and sync mode. More than
# one AAC frame of difference would indicate accumulating drift.
first=float(out[1].split(',')[7]);last=float(out[-1].split(',')[7])
assert abs(last-first)<=1000/30,(first,last)
(directory/'decoded-timing.csv').write_text('\n'.join(out)+'\n')
print('\n'.join(out))
