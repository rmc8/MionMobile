# Changelog

このプロジェクトの主な変更点を記録します。
形式は [Keep a Changelog](https://keepachangelog.com/ja/1.0.0/) に準拠しています。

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
