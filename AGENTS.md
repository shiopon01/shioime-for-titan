# Shio-Keyboard 開発ガイド

- 日本語で報告し、変更前に README.md と docs/ の対象仕様を確認する。
- 端末で未確認のキーコードや配列を仕様として固定しない。
- Kotlin と Gradle Kotlin DSL を使う。環境の一括更新やシェル設定の書き換えを避ける。SDK、署名鍵、実測した入力履歴はコミットしない。
- INTERNET 権限、入力ログ、解析 SDK は追加しない。実機試験はダミー文字のみ。パスワードと学習禁止の指定を優先する。
- 入力の状態遷移は Android API から分離して単体テストする。外部コード採用前にライセンスと固定リビジョンを記録する。
- 変更後は ./gradlew testDebugUnitTest assembleDebug lintDebug を実行し、実機確認の有無を報告する。実機手順は README.md を参照。
