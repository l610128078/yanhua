"""Usage: python scripts/field_extra.py EEIM.webm Almanta.webm [--check]. See THIRD_PARTY_NOTICES.md."""
import hashlib, pathlib, struct, subprocess, sys
sources=[
    ('6f99cd7f72271a95c732665b1f9cc582fc2f7121839c399301521c21dc7fd765',
     [(5.35,5.94),(6.53,7.30),(8.20,8.98), # isolated spray
      (7.31,7.94),(9.01,9.90),(5.958,6.47), # volleys
      (7.65,7.93),(9.34,9.51),(8.075,8.26)]),
    ('53a27f58417dd76c5d6efaa79faa3023134f219f47fa4e6b5d7419ff2057d581',
     [(.149,.87),(1.49,1.926),(5.095,5.56),(6.45,6.74),(9.012,9.94),(2.22,2.86)])]
bank=bytearray()
for i,(digest,cuts) in enumerate(sources):
    path=sys.argv[i+1]
    assert hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()==digest
    pcm=subprocess.check_output(['ffmpeg','-v','error','-i',path,'-map','0:a:0','-ac','1','-ar','44100','-f','s16le','-'])
    def edge(t):
        pos=round(t*44100)
        return min(range(pos-100,pos+100),key=lambda n:abs(struct.unpack_from('<h',pcm,n*2)[0]))
    for x,y in cuts:
        a,b=edge(x),edge(y)
        bank+=struct.pack('<I',b-a)+pcm[2*a:2*b]
target=pathlib.Path(__file__).resolve().parents[1]/'app/src/main/assets/field-extra.bin'
if '--check' in sys.argv:assert target.read_bytes()==bank
else:target.write_bytes(bank)
print(len(bank),hashlib.sha256(bank).hexdigest())
