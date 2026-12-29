#!/bin/bash
# Builds libffmpegJNI.so for each ABI. Runs inside the Docker image; see ../README.md.
# Based on Media3 1.11.2 build_ffmpeg.sh (Apache-2.0). Changes: no 32-bit x86,
# out-of-tree parallel builds, JNI wrapper linked here instead of by Gradle.
set -euo pipefail
TOOLS="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
API=24
DECODERS="aac mp3 ac3 eac3 truehd dca vorbis opus flac alac amrnb amrwb pcm_mulaw pcm_alaw"
JOBS=$(( ($(nproc) + 2) / 3 ))

build() {
  local abi=$1 triple=$2 arch=$3 cpu=$4; shift 4
  local dir="/build/$abi" flags=() d
  for d in $DECODERS; do flags+=("--enable-decoder=$d"); done
  mkdir -p "$dir" "/out/$abi"; cd "$dir"
  /ffmpeg/configure --prefix="$dir/install" --target-os=android --enable-cross-compile \
    --arch="$arch" --cpu="$cpu" --cross-prefix="$TOOLS/$triple$API-" \
    --nm="$TOOLS/llvm-nm" --ar="$TOOLS/llvm-ar" --ranlib="$TOOLS/llvm-ranlib" --strip="$TOOLS/llvm-strip" \
    --enable-pic --enable-static --disable-shared --disable-doc --disable-programs --disable-everything \
    --disable-avdevice --disable-avformat --disable-swscale --disable-postproc --disable-avfilter \
    --disable-symver --enable-swresample --disable-v4l2-m2m --disable-vulkan \
    "${flags[@]}" "$@"
  make -j"$JOBS"
  "$TOOLS/$triple$API-clang++" -std=c++11 -O2 -fPIC -shared -fvisibility=hidden -fvisibility-inlines-hidden \
    -I/ffmpeg -I"$dir" /src/ffmpeg_jni.cc \
    libswresample/libswresample.a libavcodec/libavcodec.a libavutil/libavutil.a \
    -static-libstdc++ -landroid -llog -lm \
    -Wl,-soname,libffmpegJNI.so -Wl,-Bsymbolic -Wl,--gc-sections -Wl,--no-undefined \
    -Wl,-z,max-page-size=16384 -s -o "/out/$abi/libffmpegJNI.so"
}

build armeabi-v7a armv7a-linux-androideabi arm armv7-a --extra-cflags="-march=armv7-a -mfloat-abi=softfp" > /tmp/arm.log 2>&1 & a=$!
build arm64-v8a aarch64-linux-android aarch64 armv8-a > /tmp/arm64.log 2>&1 & b=$!
build x86_64 x86_64-linux-android x86_64 x86-64 --disable-asm > /tmp/x64.log 2>&1 & c=$!
ok=0
for p in "$a:arm" "$b:arm64" "$c:x64"; do
  wait "${p%%:*}" || { echo "FAILED ${p##*:}"; tail -40 "/tmp/${p##*:}.log"; ok=1; }
done
[ $ok = 0 ]
grep -h '^License:' /tmp/*.log | sort -u | tee /out/ffmpeg-license.txt
cd /out && sha256sum */libffmpegJNI.so | tee SHA256SUMS
