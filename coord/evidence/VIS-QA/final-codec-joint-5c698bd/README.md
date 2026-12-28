# Final targeted diagnostic — standard landscape then high landscape, no further CI

Original clean candidate pair 67e59a7 / 2e7c437 and release-gate six-state result **4/6 HOLD** (52364903055) remain unchanged. This isolated diagnostic 5c698bd24309fb166aad9c020658433b42e23f41 / app e95c80357d0935d7f3795b44d48c53d8ad871925 is altered for observation only. [Unique diagnostic job](https://github.com/l610128078/yanhua/actions/runs/52371448392/job/161988444156); independently verified original synthetic ZIP 18083390117, 720761 B, SHA256 f2712f0afbca0abe47cc32ed9e7f73d3508963eeea096844b5323bb1f79ec375. No changes to camera preview, event schedule, rendering settings, actual codec ordering/timeouts or real UI 75s/250ms thresholds. This is not the discarded fixed-camera test or a release acceptance.

| Observed | Standard landscape | High landscape |
|---|---:|---:|
| Real published album row (terminal ms) | 18 (24827) | 19 (22973) |
| Independent full AVC decode / distinct; AAC packets / decoded PCM samples per channel | 24/24; 533/545792 | 24/24; 523/535552 |
| Signed video minus audio end; final video sample | +8.886395 ms; 33.3333 ms | +20.585941 ms; 33.3333 ms |
| Real input calls, skipped after EOS, output 0us / 10000us | 804, 2, 803/3 | 788, 2, 787/3 |
| Input TRY_AGAIN; same iteration immediately returns writable AAC data | 269; **95** | 263; **82** |
| Paired TRY_AGAIN input wall / CPU; following 0us output wall / CPU | 2.6734s/0.0028s; 1.2755s/0.0066s | 2.1457s/0.0023s; 1.2431s/0.0092s |
| Paired input calls >=10ms / >=100ms | 75 / 2 | 60 / 2 |
| All 0us output calls >=10ms / >=100ms | 97 / 4 | 84 / 6 |
| Input capacity / PCM data queues; EOS queues | 4096 B / 534; 1 | 4096 B / 524; 1 |
| PCM put / queuePCM wall | 0.114s / 4.855s | 0.012s / 3.614s |
| getOut / mux.write / releaseOut wall | 0.040s / 1.182s / 2.852s | 0.183s / 1.294s / 2.488s |
| PCM render/read wall / save-thread CPU | 4.286s / 0.794s | 5.320s / 0.782s |
| Frozen events all / overlap, covered voice-samples / peak | 1248/1199, 111628293/383 | 1197/1132, 103448907/423 |
| App CPU origin→end (coarse 100Hz guest ticks, all app threads) | 20.37s over 24.399s | 18.47s over 22.810s |
| SkyCamera CPU first ~2s→terminal; mostly kernel ticks | 8.82s | 7.54s |

True failed-input-then-writable-output recurs in 35.3% and 31.2% of failed inputs (~11.8% and 10.4% of all true input calls). Worth a possible *future matched experiment*; not proof output was ready before the input request, of savings from queue reordering, or of causation for previous 75s failures. Genuine 0us output calls also exhibited long wall outliers; post-EOS waits were negligible. Distributions and CPU totals in the meter files; caller CPU is not codec-system, GPU or remote CPU. No final full-lifetime helper CPU after its exit.

UI/session snapshots showed resumed, not recording, ready session, movie/show/demo/opening absent, horizon AUTO=1, original ground configuration, ground view/sample absent, ongoing lastSample updates and intact rendering. All six SkyCamera 2s/15s/terminal stacks sampled eglSwapBuffers→Lens.draw. One standard terminal worker sampled Foreground.estimate→Lens.horizon. This is positive evidence that screen/foreground work can continue post-stop, not a time budget for horizon, actual GPU readback cost, proof of avoidable contention, or license to reduce camera fidelity. No system-wide GPU scheduling or physical phone evidence. Both successful diagnostic saves are distinct from the original two unreproduced failures. **Stop diagnostics; do not rerun these gates without new scope.**

Small numeric workload/queue dumps, shortened own stacks and publication integrity summaries were preserved here for handoff. No user camera/sound/credentials or raw videos are committed to coordination.
