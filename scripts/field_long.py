"""Reproduce the long real-only bank. Pass the three original Commons WebM files."""
import hashlib, pathlib, struct, subprocess, sys
sources=[
 ('a2422330715e413b9b01289417ca519abb049df87c7f1c70f9aaeab54db6274d',
  [(294.985,296.38),(105.105,106.70),(241.098,244.45)]),
 ('2b913cb43e9c4a83890fb23d8cb412a0848a95393a0ff4e295d69a259cba69c9',
  [(12.804,17.56)]),
 ('53a27f58417dd76c5d6efaa79faa3023134f219f47fa4e6b5d7419ff2057d581',
  [(57.716,60.66),(172.04,182.74),(172.04,174.90)])]
out=bytearray()
for path,(digest,intervals) in zip(sys.argv[1:4],sources):
    assert hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()==digest
    pcm=subprocess.check_output(['ffmpeg','-v','fatal','-i',path,'-map','0:a:0','-ac','1','-ar','44100','-f','s16le','-'])
    def edge(t):
        k=round(t*44100)
        return min(range(k-120,k+121),key=lambda j:abs(struct.unpack_from('<h',pcm,2*j)[0]))
    for t,end in intervals:
        a,b=edge(t),edge(end)
        assert 0<a<b<=len(pcm)//2
        out+=struct.pack('<I',b-a)+pcm[2*a:2*b]
        print(a,b)
assert len(sys.argv)>=4
target=pathlib.Path(__file__).resolve().parents[1]/'app/src/main/assets/field-long.bin'
if '--check' in sys.argv:assert target.read_bytes()==out
else:target.write_bytes(out)
print(len(out),hashlib.sha256(out).hexdigest())
