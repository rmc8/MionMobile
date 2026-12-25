# MionMobile

Kotlin Multiplatform (KMP) ベースの Android ポッドキャストクライアントです。
RSS フィード購読・オフライン再生などの基本機能に加え、Mion サーバー連携・gPodder 同期・Google Cast・生体認証ロック・バックグラウンド自動ダウンロード／バックアップなどを備えています。

## 主な機能

- **ライブラリ & 再生**: RSS 購読、OPML インポート／エクスポート、キュー管理、プレイリスト、お気に入り、ブックマーク、再生履歴、再生速度／スキップ等の再生設定、Media3 (`PlaybackService`) によるバックグラウンド再生、Google Cast (`CastOptionsProvider`)
- **Mion サーバー連携**: mDNS ローカルサーバー発見、ペアリング／QR コードスキャン、ライブラリ・再生進捗・ブックマーク・キュー・プレイリスト・視聴履歴の同期、文字起こし表示、セマンティック検索 & ライブラリ質問、統計概要
- **gPodder 同期**: 購読差分・再生アクションの双方向同期、WorkManager によるバックグラウンド定期同期 & リトライ
- **自動化 & システム統合**: WorkManager による自動ダウンロード（件数・容量上限／再生済み自動削除）、自動バックアップ、新着エピソード通知、ホーム画面ウィジェット、クイック設定タイル、アプリショートカット、生体認証ロック (`BiometricLockGate`)
- **多言語対応**: 英語デフォルト + 18言語・地域リソース（計 19 `strings.xml`）

## モジュール構成

- `:shared` (`shared/src/commonMain`, `shared/src/androidMain`, `shared/src/commonTest`)
  - ドメインモデル、`LibraryRepository`、`MionSync`、`GpodderSync`、`OpmlCodec`、`MionPairingCodec`、`MionError`
  - Android 実装: SQLite DAO 群 (`AndroidLibraryDatabase`, `AndroidEpisodeDao`, `AndroidPodcastDao`, `AndroidQueueDao`, `AndroidMediaDao`, `AndroidStatsDao`)、HTTP クライアント (`AndroidMionClient`, `AndroidGpodderClient`, `AndroidRssFetcher`, `AndroidPodcastDirectory`)
- `:androidApp` (`androidApp/src/main`, `androidApp/src/test`)
  - Jetpack Compose + Material 3 UI (`ui/`)
  - Navigation 3 ルーティング (`AppNavigation`, `MionNavHost`)
  - 機能別コントローラー (`PlayerController`, `QueueController`, `DownloadController`, `DirectoryController`, `MionInsightsController`)
  - 同期・バックグラウンド処理 (`MionSyncManager`, `GpodderSyncManager`, `GpodderBackgroundSync`, `AutoDownloadWorker`, `AutoBackupWorker`, `NewEpisodeNotify`)
- `store-assets/`: Play Store 用フィーチャーグラフィック（英・日）およびスクリーンショット

## 開発環境・ビルド要件

- JDK 17
- Android SDK (`compileSdk = 37`, `targetSdk = 37`, `minSdk = 26`)
- Kotlin `2.3.20` / Android Gradle Plugin `9.0.1`

## テスト・ビルド

```bash
# 共通層ユニットテスト
./gradlew :shared:testAndroidHostTest

# Android アプリユニットテスト
./gradlew :androidApp:testDebugUnitTest

# Debug / Release APK ビルド
./gradlew :androidApp:assembleDebug :androidApp:assembleRelease

# Release AAB ビルド
./gradlew :androidApp:bundleRelease
```

署名付きリリースビルドを行う場合は、以下の環境変数を設定します。

- `RELEASE_KEYSTORE_PATH`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`
- `VERSION_NAME`（任意、既定値 `0.1.2`）
- `VERSION_CODE`（任意、既定値 `1`）

## CI / リリース

- [`.github/workflows/android.yml`](.github/workflows/android.yml): `main` への push および Pull Request 時にテストと Debug / Release APK ビルドを実行し、Debug APK を Artifact としてアップロードします。
- [`.github/workflows/release.yml`](.github/workflows/release.yml): `v*` タグの push（または手動実行）時にテスト・Release APK / AAB ビルドを行い、GitHub Releases へ添付します。ビルド成果物は Git リポジトリではなく GitHub Releases / Actions Artifacts で配布します。

## ライセンス

This project is licensed under the Mozilla Public License 2.0 (MPL-2.0). See [LICENSE](LICENSE) for the full text.

Copyright (c) k.rmc-8.com
