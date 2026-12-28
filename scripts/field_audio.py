"""Rebuild the lossless PCM bank from the CC0 video, no effects or synthetic layers."""
import hashlib, pathlib, struct, subprocess, sys
video=pathlib.Path(sys.argv[1])
assert hashlib.sha256(video.read_bytes()).hexdigest()=='2b913cb43e9c4a83890fb23d8cb412a0848a95393a0ff4e295d69a259cba69c9'
pcm=subprocess.check_output(['ffmpeg','-v','error','-i',str(video),'-map','0:a:0','-ac','1','-ar','44100','-f','s16le','-'])
# Seconds in decoded audio. Start and end near zero crossings to avoid clicks.
cuts=[(2.786,3.735),(6.188,7.125),(10.214,11.204),(12.807,13.863),(18.462,19.02),
      (2.09,2.55),(5.514,5.96),(9.54,9.96),(12.128,12.57),
      (16.36,16.68),(19.055,19.38),(23.497,23.798)]
def edge(t):
    pos=round(t*44100)
    return min(range(pos-130,pos+130),key=lambda n:abs(struct.unpack_from('<h',pcm,n*2)[0]))
bank=bytearray()
for x,y in cuts:
    a,b=edge(x),edge(y)
    print(a,b)
    bank+=struct.pack('<I',b-a)+pcm[2*a:2*b]
target=pathlib.Path(__file__).resolve().parents[1]/'app/src/main/assets/kamakura.bin'
if '--check' in sys.argv:assert target.read_bytes()==bank
else:target.write_bytes(bank)
print(hashlib.sha256(bank).hexdigest())
