# Independent interrupted-mixer reproduction — #132 at 926bc6d5133f6c2f3b70409095f124133a771441

The independent VIS-QA owner intentionally withheld the combined UI CI on this revision. This test lives on the coordination branch only, not in the product or its test dependencies. [Initial review](https://github.com/l610128078/yanhua/pull/132#issuecomment-8160960136). No product, main, release, or audio media changed. The program constructs synthetic numeric PCM and does not output audible sound.

## Repeat (host JDK, from a disposable checkout of the exact revision)
Copy `IndependentMixInterruptReview.java` from this folder, then:
```sh
mkdir -p out/independent-interrupt
javac -d out/independent-interrupt app/src/main/java/cn/sky/bloom/{FieldAudio,Mix}.java IndependentMixInterruptReview.java
java -XX:ActiveProcessorCount=2 -DreviewHits=20000 -cp out/independent-interrupt cn.sky.bloom.IndependentMixInterruptReview
java -XX:ActiveProcessorCount=2 -DreviewHits=180000 -cp out/independent-interrupt cn.sky.bloom.IndependentMixInterruptReview
```
Each invocation has its own diagnostic and fails on this revision after joining the lingering helper. With `taskset` use two CPUs allowed for the host process. The artificial large cue count makes the observation reliable; it is not representative of a typical phone, and timing is not a pass criterion.

## Observed, independent host evidence
* Exact 164 repository source/test/asset blobs verified before compiling host tests, including the actual bundled non-musical sound assets. Original suite: 3,809,880 stereo values bit-identical. Additional density 12× boundary and one-sample shortfall, zero/nonaligned reads and untouched output sentinels passed. One 12-second deterministic test scenario (3fps synthetic cueing, 1255 events) on two pinned host CPUs: scalar 380.298 ms vs candidate 279.827 ms median over nine paired measurements. Only this scene benchmark, not the separate optional mixed-method `--bench`, was used.
* First in-flight interrupt: reader returned 0.526 ms after interrupt, interrupted flag set, IOException; real worker remained alive an additional 809.1 ms (wall). Subsequent evidence also collected worker stacks and JVM thread CPU, rather than equating wall time and CPU time.
* 20,000 simultaneous short test cues: `helperAliveAtClose=true`, stack in `Mix.render` → `ExportMix.fill`, ≥23.819 ms observed post-close CPU, 224.534 ms wall to final joined observation incl. measurement overhead.
* 180,000: `helperAliveAtClose=true`, same stack, ≥826.186 ms observed post-close worker CPU, 1,043.298 ms wall to final joined observation incl. sampling overhead. Both returned IOException and preserved interrupt status; the worker eventually ended, so **not a permanent deadlock** and **not proof of a gallery or PCM failure**.
* Original real UI 75s and 250ms, faithful effects and all device gates remain unchanged. No new integration CI is justified until the revised candidate passes an actual in-flight cancellation regression. Android build on the old candidate succeeded, but its AOSP workflow was path-filtered, not independently passed. 
