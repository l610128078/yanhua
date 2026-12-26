# Extract standalone bursts from CC0 Kamakura underwater fireworks 2.webm
# and PD Fireworks.ogg. Place both input recordings in the working directory.
import numpy as np,subprocess
from pathlib import Path
from scipy.signal import butter,sosfilt
def load(f):
 return np.frombuffer(subprocess.check_output(['ffmpeg','-loglevel','error','-i',f,'-vn','-ac','1','-ar','44100','-f','f32le','-']),'<f4')
sea=load('ref4.webm')
street=load('ref0.ogg')
for i,(a,start,dur,cut) in enumerate([(street,15.18,.56,600),(sea,2.72,1.85,5600),(sea,6.13,1.89,6600),(sea,10.15,1.68,6200),(sea,12.75,1.68,7200),(sea,18.4,1.9,6900),(street,96.37,.78,7400),(street,64.91,1.4,7000),(street,91.15,1.22,1150)]):
 b=a[int(start*44100):int((start+dur)*44100)]
 b=sosfilt(butter(3,[46,cut],fs=44100,btype='bandpass',output='sos'),b)
 t=np.arange(len(b))/44100
 b*=np.minimum(1,t/.018)*np.maximum(0,1-t/dur)**1.3
 if 1<=i<=5:
  # Keep the bass decay, suppress spectator chatter behind the transient.
  low=sosfilt(butter(3,210,fs=44100,output='sos'),b)
  b=low+(b-low)*np.exp(-np.maximum(0,t-.16)*8)
  c=street[int(96.39*44100):int(96.39*44100)+len(b)]
  c=sosfilt(butter(2,[280,5300],fs=44100,btype='bandpass',output='sos'),c)
  b+=c*(1-t/dur)**2*(.6 if i%2 else .28)
 b=np.tanh(1.35*b/np.max(abs(b)))
 (Path(__file__).parent/'app/src/main/assets'/f'{i}.pcm').write_bytes((b*26500).astype('<i2').tobytes())

# Short independent transients for delayed crackle and a longer outdoor decay.
for i,(start,duration,lo,hi) in enumerate([(84.01,1.03,300,9800),(86.49,.43,390,8400),(88.46,.61,270,8900),(82.78,.53,70,6900)],9):
 x=street[round(start*44100):round((start+duration)*44100)]
 x=sosfilt(butter(2,[lo,hi],fs=44100,btype='bandpass',output='sos'),x)
 t=np.arange(len(x))/44100
 x*=np.minimum(1,t/.009)*np.minimum(1,(duration-t)/.15)
 x=np.tanh(1.45*x/max(.001,np.abs(x).max()))
 (Path(__file__).parent/'app/src/main/assets'/f'{i}.pcm').write_bytes((x*25500).astype('<i2').tobytes())
