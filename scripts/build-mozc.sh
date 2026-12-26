#!/usr/bin/env bash
# Apple Silicon host, Android arm64-v8a target.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
local_dir="$root/.local"
export PATH="$local_dir/bin:$PATH"
export BAZELISK_HOME="$local_dir/bazelisk"
cd "$root/third_party/mozc/src"
python3 -c 'import sys; assert sys.version_info >= (3, 12), "Python 3.12+ required"'
ndk=third_party/ndk/android-ndk-r30
tools="$ndk/toolchains/llvm/prebuilt/darwin-x86_64/bin"
if [[ ! -x "$tools/llvm-strip" || ! -d "$tools/../sysroot/usr/include" ]]; then
    python3 build_tools/update_deps.py --noqt --noninja
fi
bazel=(bazelisk --output_user_root="$local_dir/bzl")
android=(--config oss_android --config release_build)
dest="$local_dir/mozc-android"
mkdir -p "$dest/jniLibs/arm64-v8a" "$dest/assets/licenses"
"${bazel[@]}" build //android/jni:mozc.arm64 "${android[@]}" --jobs=7
lib=$("${bazel[@]}" cquery //android/jni:mozc.arm64 "${android[@]}" --output=files)
test -s "$lib"
"$tools/llvm-strip" --strip-unneeded -o "$dest/jniLibs/arm64-v8a/libmozc.so" "$lib"

# Dictionary generators run on the host. Bazel's default host target (10.11)
# lacks aligned allocation, required by Abseil.
"${bazel[@]}" build //data_manager/oss:mozc.data --config oss_macos --config release_build \
    --macos_minimum_os=13.0 --host_copt=-target --host_copt=arm64-apple-macos13.0 \
    --host_linkopt=-target --host_linkopt=arm64-apple-macos13.0 --jobs=7
install -m 644 bazel-bin/data_manager/oss/mozc.data "$dest/assets/mozc.data"
notices="$dest/assets/licenses"
cp ../LICENSE "$notices/mozc.txt"
cp data/dictionary_oss/README.txt "$notices/dictionary.txt"
cp "$ndk/NOTICE" "$ndk/NOTICE.toolchain" "$notices/"
for package in abseil-cpp+ protobuf+ protobuf+/third_party/utf8_range zlib+ +http_archive+ja_usage_dict; do
    cp "bazel-src/external/$package/LICENSE" "$notices/${package##*/}.txt"
done
git rev-parse HEAD > "$dest/assets/mozc-revision"
