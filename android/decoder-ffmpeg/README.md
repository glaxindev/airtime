# FFmpeg audio decoder

Plays AC-3, E-AC-3, DTS, TrueHD, MP2 and other sound that a device cannot decode or pass through.

| Part | Version | Licence |
| --- | --- | --- |
| Java and JNI code, copied unchanged from [Media3](https://github.com/androidx/media/tree/1.11.2/libraries/decoder_ffmpeg) | 1.11.2 | Apache-2.0 |
| [FFmpeg](https://github.com/FFmpeg/FFmpeg) libavcodec, libavutil, libswresample | n6.0.1 | LGPL-2.1 or later (no GPL parts enabled) |

`ExperimentalFfmpegVideoRenderer` is left out. FFmpeg 6.0 is the version Media3 recommends.

## Rebuild

Needs Docker. Downloads the Android NDK (720 MB) the first time.

```sh
docker build -o out native
cp -r out/arm64-v8a out/armeabi-v7a out/x86_64 src/main/jniLibs/
```

`native/build.sh` lists the enabled decoders. Checksums are in `src/main/jniLibs-SHA256SUMS`.
When Media3 changes version, copy its Java files and `ffmpeg_jni.cc` again and rebuild.
