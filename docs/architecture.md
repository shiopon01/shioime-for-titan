# Shio-Keyboard の設計（v0.9.1）

## モジュールと依存関係

|Gradle モジュール|役割|
|---|---|
|`:ime`|IME 本体と設定画面。API 28 以上、arm64-v8a。`:mozc` に依存する|
|`:mozc`|Kotlin と JNI の橋渡し、Protocol Buffers、変換辞書、libmozc.so を含む Android ライブラリ|

IME のビルドには固定リビジョンの Mozc から生成した辞書とライブラリが必要。[Mozc のビルド](mozc.md) を参照。

## 物理キーから入力まで

1. `TitanIme`（InputMethodService）が入力欄ごとに日本語と学習の可否を判定し、保存したモードと配列を読み込む。TYPE_NULL は処理せず、Ctrl・Meta・CapsLock を伴う操作は入力先に任せる。
2. `Chords.logicalKey` は DOWN と UP の左右 Alt を保存形式の ALT_RIGHT に統一する。`Chords` は通常キーの metaState から不足した Alt・Shift・Sym をその組み合わせに限り補う。左右 Shift は実際の押下を優先し、側が不明なら左とする。Fn はマジックキー設定の実機で観測した keyCode 403 を追跡する。
3. `Chords` は押下状態と組み合わせを判定する。修飾キーを先に押し、複数の一般キーはどちらからでも押せる。より長い組み合わせが成立し得る場合は判定を保留する。修飾キーだけの操作は他の入力に使われなかった場合に解放時に判定する。日英切り替えはリピートしない。
4. Sym・Fn の未割り当てキーは DOWN、リピート、UP を消費し、修飾キーを先に離しても入力先に再送しない。通常の未割り当ては入力先に渡す。入力先や入力デバイスが変わったら押下状態を破棄する。
5. 英数は変換待ちがなければ直接確定する。コピーなどは `InputConnection.performContextMenuAction` を使い、IME はクリップボードを読まない。日本語は下記の変換処理を通す。

## 配列と入力モード

`inputMappings` は `Layout` の定義に入力欄とモードに応じた設定を重ね、ユーザーの変更を優先する。登録した文字列は日本語変換を通さない。モードや設定の更新時は `Chords.remap` で押下状態を保ちつつ判定を更新する。

アプリ専用 SharedPreferences の用途は次のとおり。

|保存先|内容|
|---|---|
|`layout`|`MappingStore` が変更分を JSON で保存する。`bindings` は共通と英数 Sym、`japaneseSym` は日本語 Sym。旧形式に日本語用の項目がなければ従来の Sym を両方に適用する。記号一覧の `altSpacePicker` は独立しており、`Bindings.reset()` の対象外|
|`input_mode`|最後に選んだ日英モード。パスワードや数値欄で一時的に英数にしても保存値は変えない|
|`choices`|`ChoiceStore` が読みごとの最終選択を最大1,000件保存する。古い確定から削除し、学習データだけを消去できる|

## 日本語変換と候補

`MozcEngine` は初回やリビジョン変更時に辞書を noBackupFilesDir に展開する。[公式 JNI](https://github.com/google/mozc/blob/849994351a2f420191d147ae61ddd97b573c6c0b/src/android/jni/mozcjni.cc) に合わせた `com.google.android.apps.inputmethod.libs.mozc.session.MozcJni` の `initialize` からネイティブメソッドを登録し、`evalCommand` で protobuf のバイト列を交換する。ローマ字入力を使い、ShiftKeyModeSwitch は OFF、シークレットモードは有効、履歴は NO_HISTORY にする。

`JapaneseInput` が文字、特殊キー、直接入力を振り分ける。`TitanIme` は変換要求を専用スレッドで直列化し、メインスレッドで確定文字・未確定文字を反映する。入力先を変更したら古いセッションを閉じ、遅れた応答を破棄する。変換処理が失敗したときは英数に戻し、画面で知らせる。

入力開始時に `requestShowSelf` で1行の `CandidateBar` を表示する。確定・取消後もモード表示を残す。ステータスバーには `showStatusIcon` で実効モードを示す。Mozc の focused_index と候補 index を照合して選択色を決め、タップ時は候補 ID を SUBMIT_CANDIDATE に渡す。応答待ちや古い表示へのタップは無視する。

### 端末内の候補学習

`allowsJapanese` はパスワードを除くテキスト欄を対象とする。`allowsLearning` はさらにメールアドレス、URL、学習禁止・候補抑制指定を除く。許可した欄のみ、1〜64文字のひらがな・長音の読みで最終選択を参照する。タップか変換後の Enter で単一候補と確定結果が一致し、未確定部分がなく、入力先が commitText を受け付けたときに保存する。

予測一覧に学習語がなければローカル候補を補い、タップ時は元の変換を終了して学習語を渡す。Space で開く変換一覧では Mozc に存在する候補だけを使い、学習語があれば HIGHLIGHT_CANDIDATE で選択を同期する。

## 設定画面

`MappingActivity` はランチャーと IME 設定の入口を兼ね、詳細画面は同じ Activity の別インスタンスで開く。`SettingsPage` が画面枠を共有し、夜間モード用リソースで配色を切り替える。IME の使用状態は onResume で更新する。入力テスト欄はビュー状態の保存と自動入力を無効にする。

`TitanBoard` が4段のキー順、`Layer` が表示する修飾キーとモードを定義する。配列編集と複数キー選択は同じ描画処理を使う。Z の左は Alt、最下段左端は左 Shift と刻印どおりに固定し、表示名に対応する機能を編集する。

`SpaceShortcuts` は操作案内だけを切り替える。端末設定の `shift_l_programmable_key_function` が 8、`alt_l_programmable_key_function` が 7 の場合は入れ替え後の刻印を案内し、取得できない場合は標準配列を案内する。端末ショートカットは `com.agui.keyboard/.MainActivity` を開き、起動できない場合は手動経路を案内して Android 設定を開く。
