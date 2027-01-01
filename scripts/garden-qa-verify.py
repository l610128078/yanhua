"""Inspect the actual two independently encoded host test video files."""
import json, subprocess, pathlib, math
root=pathlib.Path("out/garden/qa")
def run(*args):
    return subprocess.check_output(args)
for orientation,wh in (("landscape",(1920,1080)),("portrait",(1080,1920))):
    fn=str(root/(orientation+".mp4"))
    info=json.loads(run("ffprobe","-v","error","-show_streams","-show_format","-of","json",fn))
    video=[s for s in info["streams"] if s["codec_type"]=="video"]
    audio=[s for s in info["streams"] if s["codec_type"]=="audio"]
    assert len(video)==len(audio)==1
    v,a=video[0],audio[0]
    assert (v["width"],v["height"])==wh and int(v["nb_frames"])==900 and v["r_frame_rate"]=="30/1",v
    assert int(a["sample_rate"])==44100 and a["channels"]==2,a
    assert abs(float(v["duration"])-30)<1e-5 and abs(float(a["duration"])-30)<.025,(v,a)
    assert abs(float(v["start_time"]))<.001 and abs(float(a["start_time"]))<.025
    frames=json.loads(run("ffprobe","-v","error","-select_streams","v:0","-show_frames","-show_entries","frame=best_effort_timestamp_time","-of","json",fn))["frames"]
    pts=[float(f["best_effort_timestamp_time"]) for f in frames]
    assert len(pts)==900 and max(abs(t-i/30) for i,t in enumerate(pts))<1e-5
    lines=run("ffmpeg","-v","error","-i",fn,"-map","0:v:0","-f","framemd5","-").decode().splitlines()
    hashes=[l.split(",")[-1].strip() for l in lines if l and not l.startswith("#")]
    assert len(hashes)==900 and len(set(hashes))>880
    repetitions=sum(x==y for x,y in zip(hashes,hashes[1:]))
    assert repetitions<20
    pcm=run("ffmpeg","-v","error","-i",fn,"-map","0:a:0","-f","s16le","-acodec","pcm_s16le","-")
    sample_frames=len(pcm)//4
    assert abs(sample_frames-30*44100)<=1024
    metrics=json.loads((root/(orientation+".json")).read_text())
    metrics.update({"video_codec":v["codec_name"],"audio_codec":a["codec_name"],"video_duration":float(v["duration"]),"audio_duration":float(a["duration"]),
        "video_pts_max_error_s":max(abs(t-i/30) for i,t in enumerate(pts)),"encoded_decoded_unique":len(set(hashes)),
        "encoded_consecutive_repeat":repetitions,"decoded_audio_sample_frames":sample_frames,"duration_difference_ms":1000*abs(float(v["duration"])-float(a["duration"]))})
    print(orientation,json.dumps(metrics,ensure_ascii=False),flush=True)
    (root/(orientation+"-verified.json")).write_text(json.dumps(metrics,indent=2),encoding="utf8")
