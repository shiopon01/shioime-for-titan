# Mozc のビルド

Shio-Keyboard は [固定リビジョンの Mozc](https://github.com/google/mozc/tree/849994351a2f420191d147ae61ddd97b573c6c0b) を `third_party/mozc` で管理する。IME は常に `:mozc` を含む。

## 再ビルド

Apple Silicon Mac、Command Line Tools、Python 3.12 以上、Bazelisk、[README の Android 開発環境](../README.md#ビルドとインストール) を使用する。ルートから実行するスクリプトは `.local/bin` を PATH の先頭に追加する。そこにツールがなければ既存の PATH を使う。

```sh
git submodule update --init --depth 1 third_party/mozc
scripts/build-mozc.sh
./gradlew testDebugUnitTest assembleDebug lintDebug
```

## ビルドの内訳

- [公式 Android 手順](https://github.com/google/mozc/blob/849994351a2f420191d147ae61ddd97b573c6c0b/docs/build_mozc_for_android.md) に沿って Mozc のサブモジュール内に NDK r30 を用意する。初回には依存取得のため通信が必要。実行時の INTERNET 権限は付与しない。
- Bazelisk が Mozc の .bazeliskrc に従い Bazel 9.0.2 を使用。公式 package のうち //android/jni:mozc.arm64 をビルドする。辞書 //data_manager/oss:mozc.data は Mac 用生成ツールが必要なので oss_macos で別途ビルドする。
- 中間生成物は .local/ とサブモジュール内の無視対象に置く。ライブラリ、辞書、ライセンスを .local/mozc-android へ集め、Gradle がサブモジュールと生成物のリビジョンの一致を確認する。更新時はスクリプトから再実行する。
- Protobuf 4.37.0 の Java Lite を使用し、同じ Mozc の protocol/ 以下の4ファイルからコードを生成する。JNI は公式クラス名と静的メソッドの署名を維持する。
- [Mozc の LICENSE](https://github.com/google/mozc/blob/849994351a2f420191d147ae61ddd97b573c6c0b/LICENSE) と辞書の表示、Abseil、Protobuf、utf8_range、zlib、用例辞書、NDK のライセンス文書を APK 内 assets/licenses に収録。個人用の検証ビルドで、一般配布時の全依存の確認は別途行う。
