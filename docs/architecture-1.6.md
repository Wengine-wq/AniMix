# Horizon Renewal · карта приложения

## Основные связи

| Область | Код | Проверки |
| --- | --- | --- |
| Загрузки | `data/downloads/DownloadManager.kt`, `HlsDownload.kt`, платформенные `MediaAssembler` и `TsRemux` | `HlsDownloadTest`, `OfflineQueueTest` |
| Просмотр | `ui/player/AniMixPlayer.kt`, `data/playback`, `data/library/Viewing.kt` | `ViewingTest`, `PlayerSkipTest`, `NativeMediaTest` |
| Достижения | `data/achievements/Achievements.kt`, `AchievementCatalog.kt` | `AchievementReliabilityTest`, `HistoricalAchievementsTest`, `AchievementHardeningTest` |
| Синхронизация прогресса | `data/account/SyncMerge.kt`, `data/link/LinkSync.kt` | `SyncMergeTest` |
| Сессия просмотра | `data/watchflow`, `ui/screens/watchflow` | `WatchFlowTest` |
| Итоги года | `data/library/YearInReview.kt`, `Usage.kt`, `ui/screens/wrapped` | `ReviewBubblesTest`, `ViewingTest` |
| Уведомления | `data/notify`, `androidApp/.../EpisodeWorker.kt` | `Release12Test` |

Пути в таблице начинаются с `shared/src/commonMain/kotlin/app/animix`, кроме явно указанных платформенных файлов. Android и Desktop используют общие модели и интерфейс, а платформенные реализации находятся в `androidMain` и `desktopMain`.

## Обновление графа

Из корня проекта в PowerShell

```powershell
$env:GRAPHIFY_OUT = (Get-Location).Path + '/graphify-out'
graphify extract . --code-only --force --no-cluster --max-workers 4 --out .
graphify cluster-only . --no-label
graphify tree --root .
```

`graphify-out/graph.html` показывает связи, `GRAPH_TREE.html` показывает дерево файлов, `GRAPH_REPORT.md` содержит обзор. Индекс и кеш остаются локальными. Файл `.graphifyignore` ограничивает индекс приложением и тестами. Извлечение использует локальный синтаксический анализ без вызовов языковой модели. Для проверки конкретного поведения сверяйте связи с исходниками и тестами, особенно при предупреждениях парсера Kotlin.

## Проверки и превью

```powershell
.\gradlew.bat :shared:desktopTest :androidApp:assembleDebug :desktopApp:classes :desktopApp:reviewPreview --offline
```

`design/previews/horizon-renewal.png` и светлая версия показывают размещение жанров и грани стекла. `horizon-story.png` показывает сцены итогов года на демонстрационных данных. Превью используют компоненты Compose приложения. Проверка на физическом планшете и реальных потоках остаётся отдельной задачей.
