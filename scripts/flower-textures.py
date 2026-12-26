"""Produce four non-musical SFX texture clips exclusively from the existing field-recorded PCM assets."""
from pathlib import Path
import numpy as np
from scipy.signal import butter,sosfilt,resample_poly
root=Path(__file__).parents[1]/'app/src/main/assets'
rate=44100
rng=np.random.default_rng(1824)
def source(i):
    return np.fromfile(root/f'{i}.pcm',dtype='<i2').astype(np.float32)/32768
def band(x,lo,hi):
    return sosfilt(butter(3,[lo,hi],fs=rate,btype='bandpass',output='sos'),x)
def output(i,y,peak=.78):
    t=np.arange(len(y))/rate
    y=y*np.minimum(1,t/.012)*np.minimum(1,(len(y)/rate-t)/.12)
    y=np.tanh(1.35*y/max(.001,np.max(np.abs(y))))*peak
    (root/f'{i}.pcm').write_bytes((y*32767).astype('<i2').tobytes())
def lay(dst,src,at,gain):
    start=int(at*rate); n=min(len(src),len(dst)-start)
    if n>0:dst[start:start+n]+=src[:n]*gain
# Airy, whirling hiss based on existing outdoor-recorded swishes (18).
a=np.zeros(int(1.16*rate),np.float32)
for i,at,g in [(0,0,.55),(7,.19,.33),(8,.41,.32),(0,.65,.22)]:
    clip=source(i)
    if i==0:clip=resample_poly(clip,4,5)
    lay(a,band(clip,650,4300),at,g)
t=np.arange(len(a))/rate
output(18,a*(.76+.24*np.sin(2*np.pi*(11*t+3*t*t))),.58)
# Fine rain-like glitter with irregular small fragments of the recorded crackles (19).
a=np.zeros(int(1.85*rate),np.float32)
for i in range(36):
    sample=source([9,10,11][i%3]); start=rng.integers(0,max(1,len(sample)-2200))
    clip=sample[start:start+int(rng.uniform(.03,.085)*rate)]
    clip=band(clip,650,9000)*np.hanning(len(clip))
    lay(a,clip,float(rng.uniform(.01,1.68)),float(rng.uniform(.14,.64)))
output(19,a,.68)
# Soft rolling bass decay from original recordings (20).
a=np.zeros(int(1.45*rate),np.float32)
for i,at,g in [(2,0,.65),(5,.145,.40),(1,.34,.20)]:
    lay(a,band(source(i),37,260),at,g)
output(20,a,.82)
# Short dry report; preserve the field-recorded transient and fade the tail (21).
a=np.zeros(int(.33*rate),np.float32)
lay(a,band(source(10),420,9300),0,.64)
lay(a,band(source(11),300,7400),.024,.30)
output(21,a,.74)
