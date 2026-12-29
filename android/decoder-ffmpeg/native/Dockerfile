# Rebuilds the prebuilt decoder in ../src/main/jniLibs. See ../README.md.
FROM debian:12-slim AS build
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl unzip git make perl gcc libc6-dev && rm -rf /var/lib/apt/lists/*
ENV NDK=/opt/android-ndk-r28c
RUN curl -fsSL https://dl.google.com/android/repository/android-ndk-r28c-linux.zip -o /tmp/ndk.zip \
 && sha256sum /tmp/ndk.zip && unzip -q /tmp/ndk.zip -d /opt && rm /tmp/ndk.zip
RUN git clone -q --depth 1 --branch n6.0.1 https://github.com/FFmpeg/FFmpeg /ffmpeg \
 && test "$(git -C /ffmpeg rev-parse n6.0.1)" = 62d282d866b20c5c5f23c3d6fc407be4febd9660
COPY ffmpeg_jni.cc build.sh /src/
RUN sed -i 's/\r$//' /src/build.sh && bash /src/build.sh

FROM scratch
COPY --from=build /out/ /
