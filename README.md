# Shio-Keyboard

Unihertz Titan 2 Elite の物理キーボード用日本語 IME です。標準のキー操作では直接入力できない記号も、好きなキーの組み合わせに割り当てて入力できます。日本語変換には Mozc を使い、オフラインで動作します。

[ビルドとインストール](#ビルドとインストール) ・ [要件](docs/requirements.md) ・ [設計](docs/architecture.md) ・ [Mozc](docs/mozc.md) ・ [開発状況](docs/roadmap.md)

## 使い方

1. 「キーボードの有効化と切り替え」で Shio-Keyboard を有効にし、「使用するキーボードを選ぶ」で「日本語　Shio-Keyboard」を選びます。
2. 「キー割り当て」で画面上のキーをタップし、入力したい文字や操作を設定します。「＋ 追加」では1〜3個のキーを組み合わせられます。
3. 「入力テスト」で日英切り替えの操作を確認し、入力を試します。日本語モードで `nihongo` と入力し、Space で「日本語」を選んで Enter で確定します。

「変更分」から個別に割り当てを戻せます。すべての割り当てを初期化しても、「入力設定と学習」の記号一覧のオン・オフは維持されます。

## 日本語入力と学習

候補バーの「あ」は日本語、「A」は英数です。最後に選んだモードは入力欄やアプリを移動しても維持されます。パスワード欄や数値欄では一時的に英数になります。

候補をタップするか、変換後に Enter で確定すると、次回から同じ読みでその候補を優先します。学習内容は端末内に最大1,000件保存し、「入力設定と学習」から削除できます。パスワード欄や学習禁止の入力欄では学習データを参照・更新しません。

入力全文のログは残しません。キーに割り当てた文字列は端末内に保存されるため、秘密情報の登録は避けてください。

## ビルドとインストール

対象は Apple Silicon Mac と arm64-v8a の Titan 2 Elite です。IME の最小 API は 28、コンパイル・ターゲット SDK は 35 です。初回の依存取得にはネットワークが必要です。IME はオフラインで動作します。

### 1. 開発環境を用意する

- Git、JDK 17、Android SDK Platform 35、Build Tools 35.0.0、Platform Tools を使用します。既存環境の `JAVA_HOME`、`ANDROID_HOME` と `PATH` を確認し、`adb` を実行できるようにします。
- Mozc のビルドには Xcode Command Line Tools、Python 3.12 以上、Bazelisk を使用します。NDK はスクリプトが Mozc 内に用意します。
- 既存の開発環境で `.local/env` を用意済みの場合だけ、ルートで `source .local/env` を実行できます。このファイルは Git 管理外です。

SDK Command-line Tools があり、必要なパッケージが不足している場合は、対象を選んで利用規約を確認します。

```sh
sdkmanager --sdk_root="$ANDROID_HOME" 'platforms;android-35' 'build-tools;35.0.0' 'platform-tools'
```

### 2. IME をビルドする

リポジトリのルートで、初回と Mozc の固定リビジョン変更時に次を実行します。ライブラリと辞書の生成手順は [Mozc のビルド](docs/mozc.md) にまとめています。

```sh
git submodule update --init --depth 1 third_party/mozc
scripts/build-mozc.sh
```

Gradle Wrapper で単体テスト、デバッグ版のビルド、Lint を実行します。

```sh
./gradlew testDebugUnitTest assembleDebug lintDebug
```

### 3. Shio-Keyboard を実機に入れる

端末で USB デバッグを有効にして接続し、Mac の認証を許可します。`adb devices -l` で対象の USB 端末が1台だけ `device` と表示されたら、以下の手順でデバッグ版をインストールします。

```sh
adb devices -l
adb -d install -r ime/build/outputs/apk/debug/ime-debug.apk
adb -d shell am start -n dev.titanime.ime/.MappingActivity
```

Android Studio を使う場合はルートを開き、Gradle JDK に 17、SDK Location に用意した SDK を指定して **ime** を実行します。初回は設定画面で IME を有効化・選択し、「入力テスト」でダミー文字を試してください。
