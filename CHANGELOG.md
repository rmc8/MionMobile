# Changelog

このプロジェクトの主な変更点を記録します。
形式は [Keep a Changelog](https://keepachangelog.com/ja/1.0.0/) に準拠しています。

## [0.2.2] - 2026-12-27

### Added

- キューからの再生時、再生履歴があるエピソードでは「続きから再生」「最初から再生」を選べるダイアログを追加
- Mion の同期イベント `origin` に対応。全 Mion リクエストへ `X-Mion-Device-Id` を付与し、自端末由来のイベントは追加フル同期をスキップして確実に無視
- ポッドキャストお気に入りの双方向同期（`favoritePodcast` / `unfavoritePodcast`）を追加
- ブックマークメモ削除のリモート伝播（`PATCH /api/v1/episodes/{id}/bookmarks/{bookmark_id}`、`note: null`）を追加
- プレイリスト並び順の双方向同期（順序ベースラインによる3-wayマージ）を追加

### Changed

- Mion outbox の1件の失敗で同期全体を中断せず、失敗分のみ次回リトライするよう変更
- gPodder の購読取り込み失敗を `pendingSubscriptionAdds` として保持し次回同期で再試行。カーソルを購読用／エピソードアクション用に分離し、旧 `gpodder-server-cursor` からの移行を追加
- Mion の未マッピング進捗を保持してマッピング後に再送。進捗 `updateId` に位置・完了状態を含めて衝突を防止
- プレイリスト項目のベースラインを保持し、リモートの追加・削除をローカルへ反映する双方向マージに変更
- キュー同期で未マッピングのローカル項目が末尾へ移動しないよう順序を保持
- イベントストリームで同期中・抑制期間中のイベントを取りこぼさず、自端末エコーと判定できる場合は余分なフル同期をスキップ
- Mion/gPodder 同期を Mutex で直列化し、SQLite バックアップ復元時に同期ベースライン・カーソルをクリア
- gPodder バックグラウンド同期は恒久エラーで無限リトライせず失敗として終了し、outbox 状態を操作直後に更新

### Fixed

- キューから再生すると保存済みの再生位置があっても 00:00 から再生される問題を修正。同一エピソードの再生し直しで古いシーク指定が残らないよう再生要求IDを導入
- 画面オフ時にストリーミング再生が停止し得る問題を修正（`WAKE_LOCK` 権限と `setWakeMode(C.WAKE_MODE_NETWORK)` を追加）
- 音声出力変更ブロードキャストの二重処理と、無関係な Bluetooth 切断による一時停止を修正。再生エラー時は再生意思がある場合に現在位置から自動再開
- 再生エラーの自動再試行を `PlaybackService` 側へ移動し、画面オフ中や Activity 破棄後も再試行を継続するよう修正
- Activity 再作成時に選択中エピソードが一時的に未設定でもサービス内の再生を停止しないよう修正。再接続時はサービス側の現在メディアから選択状態を復元
- ブックマークメモ競合時はローカル優先で収束させ、ローカルで空にしたメモがリモートのメモで復活しないよう修正

### Tests

- Mion 同期の回帰テストを追加（お気に入り双方向、メモ削除伝播、プレイリスト項目・順序の双方向マージ、未マッピング進捗再送、キュー順序保持、outbox 継続リプレイ、同期状態ストア）
- gPodder 購読再試行・カーソル移行、キュー再生要求・シーク状態のテストを追加

## [0.2.1] - 2026-12-26

### Fixed

- Mion バックグラウンド同期が成功しても以前の失敗通知が残り続ける問題を修正。同期成功時・バックグラウンド同期無効化時に失敗通知をキャンセルするよう変更
- Mion バックグラウンド同期の失敗時は原因をログ出力し、認証エラーなどリトライ不能なエラーでは無限リトライせず失敗として終了するよう修正
- SQLite を WAL モードで開いたまま後続接続が開かれると `PRAGMA journal_mode=TRUNCATE` がロックされてバックグラウンド同期が失敗する問題を修正。最初から WAL 有効で開き、ロック時は短いリトライを行うよう変更
- ネットワークエラーなど再試行可能な失敗では通知を出さず、認証エラーなどユーザー対応が必要な失敗のみ通知するよう変更
- gPodder バックグラウンド同期も成功時に以前の失敗通知をキャンセルし、失敗理由をログ出力するよう修正
- QRコード連携がリリースビルド（R8 minify）で `NullPointerException` クラッシュする問題を修正。`play-services-code-scanner` が使用する ML Kit `ComponentRegistrar` の keep ルールを追加
- ファイルのエクスポート/インポート/バックアップ復元など `ActivityResult` 起動全般が `Can only use lower 16 bits for requestCode` でクラッシュする問題を修正。`androidx.fragment:fragment` を 1.9.2 に更新
- SQLiteバックアップ復元で不正ファイルを検証せず本体DBを上書きしていた問題を修正。一時ファイルで検証してから差し替え、失敗時は既存DBを維持するよう変更
- 不正なSQLiteファイルから破損DBを開いた場合の退避・再作成と、DBの遅延オープン化を追加
- アートワーク取得の無制限読み込みによるOOMリスクを修正（8MB上限・不正画像スキップ）
- ファイルPicker/OPML/SQLiteの読み書きとローカル音声メタデータ取得をIOディスパッチャへ移動。SQLite復元256MB・OPML 16MBの読み込み上限を追加
- Android 13+で通知権限（`POST_NOTIFICATIONS`）をリクエストしていなかった問題を修正。新着通知・自動ダウンロード・バックグラウンド同期を有効化した時に権限を要求
- QRスキャナ呼び出しの同期例外を捕捉し、Google Play servicesが無い環境でもクラッシュせずエラー表示に変更

### Changed

- `AndroidLibraryStore` の全ストア操作を `Dispatchers.IO` で実行し、メインスレッドのDB I/Oを排除
- Lint対応: `StatsScreen` の非observableなLocale参照、`StatsSections` の非observableな文字列取得、`MainActivity` のActivityキャスト、Media3 `UnstableApi` のopt-inを修正

### Tests

- CIで `:androidApp:testDebugUnitTest`、`:androidApp:lintRelease`、端末テスト（`connectedDebugAndroidTest`）を実行
- minify済みリリースAPKをエミュレータで起動し、設定画面・QRスキャナ・バックアップ復元ファイルピッカーを操作するリリーススモークテスト（`scripts/release_smoke.py`）を追加
- 不正SQLite復元拒否・破損DBからの新規オープン、SSE 404時の機能無効化・再接続・停止、変更系Mion APIルートのHTTPメソッド/パス/ボディ検証テストを追加
- 通知権限要求のAndroidバージョン/許可状態判定テストを追加

## [0.2.0] - 2026-12-26

### Added

- Mion サーバーバックアップ復元: 設定画面の同期タブから SQLite バックアップファイルを選択し、確認ダイアログを経て `POST /api/v1/system/backup/restore` にアップロード。復元中状態、管理者権限エラー等の表示、復元前の SSE 停止と成功後の再接続を実装
- 進捗アップロードの `update_id` 対応: 同期アップロードと outbox 再生に決定的な `update_id` を付与し、Mion 0.1.16 の冪等再送に対応
- gPodder お気に入り同期: `GET/POST/DELETE /api/2/favorites/{username}` によりリモートのお気に入りをローカルへ反映し、ローカルの追加・削除を双方向同期
- gPodder 同期カーソル: 購読変更・エピソードアクションのサーバー `timestamp` を保存し、次回の `since` に利用（Manager / Background Worker 共通）
- QR ペアリングコード exchange: `mion://pair?...&code=...` を `POST /api/v1/pairing/exchange` で mobile scope API キーへ交換。旧 `api_key` フォールバックも維持
- Mion バックアップの管理者判定: `GET /api/v1/auth/me` の `role == "admin"` を確認し、非管理者ではバックアップ/復元を無効化・案内表示
- Mion プレイリスト削除の双方向同期: リモート ID とベースラインを管理し、ローカル削除は `DELETE /api/v1/playlists/{id}`、リモート削除はローカル削除へ反映
- 資格情報・サーバー切替時の同期ベースラインクリア: gPodder の cursor / favorites baseline / known subscriptions / last sync と、Mion の各 baseline / ローカルプレイリスト `remote_id` を安全にリセット
- gPodder デバイス一覧に `last_sync_at`（最終同期時刻）を表示
- Apple Podcasts URL を Mion サーバーの iTunes lookup 経由で解決するよう `DirectoryController` を拡張

### Changed

- 進捗アップロードの `at` をミリ秒で送信（`atMs`）。サーバー側の秒入力正規化とも整合
- バックアップ復元成功後に Mion 同期ベースラインとプレイリスト `remote_id` をクリアし、復元後の ID ずれを防止
- セマンティックバージョン系列を Mion と揃えて `0.2.x` に移行
- Mion バックアップ復元時は SSE ストリームを一時停止し、成功時に設定が有効なら再接続
- バックアップ復元はファイル全体をメモリに読み込まずストリーミングアップロードに変更（512MB 上限チェック、ContentResolver の I/O を IO ディスパッチャへ移動）
- gPodder お気に入り同期は専用の `listFavoriteEpisodes` クエリに変更し、全件取得 API を整理
- SSE の 401/403 等のクライアントエラーは再接続ループを止めてエラー表示、即時リトライはネットワーク・タイムアウト・5xx/408/429 に限定
- Mion outbox 再生失敗時は背後の `MionException` を保持し、HTTP ステータスに応じたエラー表示・再試行判定を維持

### Tests

- バックアップ復元の認証未設定・生バイトアップロード・403 エラーのテストを追加
- 進捗リクエストの `update_id` 出力・`at` ミリ秒テストを追加
- gPodder お気に入りの双方向削除・サーバーカーソル・Worker 永続化テストを追加
- QR pairing exchange 成功/期限切れ非フォールバック、`/auth/me` 管理者判定テストを追加
- Mion プレイリスト削除の双方向同期・同名 ID 対応・サーバー切替後の再作成テストを追加
- 資格情報変更時のベースラインクリア、deviceId のみ変更時の保持、再ログイン時の誤削除防止テストを追加
- Apple Podcasts URL の Mion 解決経路テストを追加
- お気に入り専用クエリ、ストリーミングでのバックアップ復元、SSE 認証エラー時の再接続停止、即時リトライ対象のエラー分類のテストを追加

## [0.1.6] - 2026-12-26

### Added

- Mion のリアルタイム同期イベント（`GET /api/v1/sync/events` SSE）購読を追加: 前景時に接続し、接続断はバックオフ再接続、`Last-Event-ID` で取りこぼしを再生、イベント種別を問わずデバウンス付きで同期を実行
- 自分自身の同期によるイベント連鎖を防ぐため、同期完了直後はリモートイベントを抑制
- Mion サーバー機能検出を追加: `/api/v1/version` と `/api/v1/media/capabilities` からバージョン、SSE 対応可否、プロキシ/トランスコード/品質一覧を取得して永続化し、設定画面に表示。SSE 非対応サーバーでは 404 を検知して自動無効化
- オフライン復帰時の即時同期リトライを追加: 未送信 outbox 操作の記録時や同期失敗時に、Wi-Fi/CONNECTED 制約付きの WorkManager OneTimeWork を登録し、ネットワーク復帰直後に同期を再実行

### Changed

- `LibraryRepository` に outbox 変更通知コールバックを追加し、オフライン操作発生時に即時リトライをスケジュール
- `MionBackgroundSync` と `MionSyncRetryReceiver` の再試行をユニーク WorkManager に統一し、バックグラウンド同期無効化時に即時リトライもキャンセル

### Tests

- Mion バージョン/SSE 対応判定、SSE ストリームの認証ヘッダー・Last-Event-ID・イベント解析・HTTP エラーのテストを追加
- ケイパビリティ検出・永続化、SSE イベントによるデバウンス同期、WorkManager 即時リトライ制約のテストを追加

## [0.1.5] - 2026-12-26

### Added

- Mion 同期の永続オフライン操作キュー（outbox）を追加: 購読解除・既読化・ブックマーク追加/削除・キュー操作/並び替え/クリアを SQLite に保存し、次回同期時に保存順で再生。失敗時は未送信のまま再試行し、試行回数と最終エラーを保持
- 設定の同期画面に未送信オフライン操作の件数と最終エラーを表示
- gPodder デバイス管理を追加: デバイス一覧の取得、デバイス名（caption）の登録・更新
- Mion の認証付きメディア配信に対応: Media3 再生とダウンロードで Mion 配信元にのみ `X-API-Key` を付与し、Range レジュームと接続設定を適用

### Changed

- `PlaybackService` と `EpisodeDownloader` でメディアリクエストヘッダー処理を共通化し、サードパーティのフィード URL に Mion の API キーを送信しないよう修正
- `MionClient` にキュー全削除 API を追加し、outbox の再生結果を同期レポートへ反映

### Tests

- outbox の記録内容・順序再生・失敗時停止と再試行、SQLite 永続化、同期レポート反映のテストを追加
- 認証付きメディアのヘッダー付与・配信元判定・ダウンロード Range/接続オプションのテストを追加
- gPodder デバイス取得・保存のマネージャーテストを追加

## [0.1.4] - 2026-12-26

### Fixed

- R8 が WorkManager の Room データベース実装（`WorkDatabase_Impl`）のコンストラクタを削除し、リリースビルドが起動直後にクラッシュしていた問題を修正
- Room データベース実装の `<init>()` を保持する ProGuard/R8 ルールを追加し、リリースビルドで起動・ボトムナビゲーション表示を確認

## [0.1.3] - 2026-12-26

### Added

- **新着フィード自動更新**: WorkManager による定期更新（Wi-Fi 時のみ、15/30/60/120 分間隔）と設定 UI を追加
- **新着エピソード画面**: 引っ張って更新・更新ボタンによる全購読フィードの手動一括更新、未再生／お気に入りフィルタ、検索を追加
- **ローカルエピソード検索**: 購読全体を対象としたエピソード検索画面とナビゲーションを追加
- **Mion バックグラウンド同期**: 手動同期に加え、WorkManager による定期同期（既定オフ、Wi-Fi 時のみ、15 分〜24 時間間隔）を追加
- **Mion 同期の信頼性向上**: 失敗通知と再試行レシーバー、バックグラウンド処理の状態表示を追加
- **チャプター**: シークバーマーカーのチャプターマーカー、チャプター一覧、前後チャプターへのスキップを追加
- **ウィジェット／QS タイル**: 再生中タイトル、新着未再生件数の表示を拡充
- **テスト基盤**: Robolectric / WorkManager Test / Compose UI Test / instrumentation test の依存と設定を追加

### Changed

- `MainViewModel` から機能別コントローラー（`PlaylistController`, `LocalDataController`, `RecentEpisodesController`, `EpisodeChaptersController`, `LocalSearchController` など）を分離
- `PlayerController` の再生トランスポートを `PlaybackTransport` 経由に抽象化し、進捗保存コールバックを注入可能に変更
- `MionSyncManager` の認証情報・QR ペアリング・バックアップ処理を整理し、同期状態を UI と整合
- `MionTileService` の表示状態計算と `BiometricLockGate` の認証可否判定をテスト可能なヘルパーに分離
- SQLite DAO／ライブラリコレクションの責務を整理し、フィード更新・検索・チャプター取得周辺のリポジトリ API を拡充
- 全 19 言語の文字列リソースに新機能の翻訳を追加

### Fixed

- バックグラウンド同期・通知・ダウンロードの権限／設定ガードと失敗時の状態復旧を強化
- プレイヤー一時停止・再開時の巻き戻しと進捗保存の境界条件を修正・テストで固定

### Tests

- ユニットテストを追加・再構成（合計 182 件）
  - `MainViewModel`、`PlayerController`、`LocalDataController`、`PlaylistController`、`MionInsightsController`、`MionSettingsStore`
  - 同期マネージャー、ダウンロード／レジューム、保持制限、mDNS、設定永続化、Worker/Scheduler、通知、ウィジェット、RSS、SQLite DAO
- 実機 instrumentation テストを追加（合計 8 件）
  - `PlaybackService` の実接続・カスタムコマンド・再生操作
  - `MainActivity` の起動、設定画面遷移、実 PiP 遷移、シード済みエピソード／キューの表示、設定トグルの永続化
  - Cast 初期化、QS タイル登録、生体認証可否 API の実機検証
