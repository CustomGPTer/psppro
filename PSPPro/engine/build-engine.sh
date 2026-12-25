#!/bin/sh
# Builds the PSP engine (PPSSPP 1.20.4 + PSPPro bridge and network guard) for arm64 phones
# and copies it into the app. Needs the Android NDK 29.0.14206865 and CMake 3.31.
set -e
HERE=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK}
NDK=$SDK/ndk/29.0.14206865
SRC=${PPSSPP_SRC:-$HERE/ppsspp}
if [ ! -d "$SRC" ]; then
  git clone --depth 1 --branch v1.20.4 https://github.com/hrydgard/ppsspp.git "$SRC"
  (cd "$SRC" && git submodule update --init --recursive --depth 1)
fi
cp "$HERE/psppro_bridge.cpp" "$HERE/psppro_netguard.cpp" "$SRC/android/jni/"
(cd "$SRC" && (git apply --check "$HERE/ppsspp-psppro.patch" 2>/dev/null && git apply "$HERE/ppsspp-psppro.patch") || true)
mkdir -p "$HERE/build-arm64"
cd "$HERE/build-arm64"
"$SDK/cmake/3.31.6/bin/cmake" -G Ninja "$SRC" -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID=true -DANDROID_STL=c++_shared -DANDROID_CPP_FEATURES= \
  -DCMAKE_BUILD_TYPE=Release -DCMAKE_C_FLAGS="-ffile-prefix-map=$SRC=ppsspp -ffile-prefix-map=$HERE/build-arm64=build -ffile-prefix-map=$NDK=ndk" -DCMAKE_CXX_FLAGS="-ffile-prefix-map=$SRC=ppsspp -ffile-prefix-map=$HERE/build-arm64=build -ffile-prefix-map=$NDK=ndk" -DUSE_DISCORD=OFF -DUSE_MINIUPNPC=OFF -DCMAKE_MAKE_PROGRAM="$SDK/cmake/3.31.6/bin/ninja"
"$SDK/cmake/3.31.6/bin/ninja" ppsspp_jni
JNI="$HERE/../app/src/main/jniLibs/arm64-v8a"
mkdir -p "$JNI"
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" -o "$JNI/libppsspp_jni.so" libppsspp_jni.so
cp "$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$JNI/"
echo "Engine built and copied to app/src/main/jniLibs/arm64-v8a"
