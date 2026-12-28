<div align="center">

<img src="shared/src/commonMain/composeResources/drawable/animix_logo.png" alt="AniMix" width="112" />

# AniMix New Horizons

**Твоё аниме. Твоя коллекция. На телефоне и на компьютере.**

Независимое приложение для Android и Windows с открытым исходным кодом.  
На ПК работает нативно, без Android-эмулятора.

<a href="https://github.com/Wengine-wq/AniMix/releases/latest"><img src="https://img.shields.io/badge/%D0%A1%D0%BA%D0%B0%D1%87%D0%B0%D1%82%D1%8C-AniMix-EC8EB5?style=for-the-badge&logo=github&logoColor=white" alt="Скачать AniMix" /></a>
<a href="https://t.me/animixoff"><img src="https://img.shields.io/badge/Telegram-%D0%9D%D0%BE%D0%B2%D0%BE%D1%81%D1%82%D0%B8%20%D0%B8%20%D0%BE%D0%B1%D1%80%D0%B0%D1%82%D0%BD%D0%B0%D1%8F%20%D1%81%D0%B2%D1%8F%D0%B7%D1%8C-229ED9?style=for-the-badge&logo=telegram&logoColor=white" alt="Официальный Telegram" /></a>

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Windows](https://img.shields.io/badge/Windows-10%2F11-0078D4?logo=windows&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white)
[![License](https://img.shields.io/badge/License-MIT-8B9AAF)](LICENSE)

</div>

## Один каталог, два устройства

AniMix вырос из желания пользоваться привычным аниме-каталогом не только на телефоне. В версии для Windows есть собственный интерфейс под большой экран, мышь и клавиатуру.

<div align="center">
<img src="docs/screenshots/home-desktop.png" width="760" alt="AniMix на Windows, главная страница" />
<br />
<img src="docs/screenshots/home.png" width="230" alt="Главный экран Android" />
<img src="docs/screenshots/catalog.png" width="230" alt="Каталог Android" />
<br />
<sub>Скриншоты ранних сборок New Horizons; внешний вид развивается от версии к версии.</sub>
</div>

## Что умеет AniMix

| Возможность | Как это работает |
| --- | --- |
| **Каталог и поиск** | Shikimori и YummyAnime, фильтры по жанрам, годам и типам тайтлов. |
| **Личная коллекция** | Списки, оценки, прогресс просмотра и импорт из Shikimori и Anixart. |
| **Horizon Link** | Перенос коллекции и прогресса между телефоном и ПК напрямую в общей Wi-Fi-сети. Для прямого обмена отдельный сервер не нужен. |
| **Профиль и статистика** | Аватар, баннер, уровень, любимые жанры, достижения и итоги года. |
| **Плеер и офлайн** | Встроенный плеер, выбор качества, продолжение с сохранённой позиции и управление загрузками. |
| **Watch Flow** | Очередь серий с расчётом времени просмотра и остановкой по лимиту. |
| **Интерфейс** | Светлая и тёмная темы, настройки анимаций и экономии батареи. |

> AniMix продолжает развиваться. Стабильная версия линии New Horizons доступна в [Releases](https://github.com/Wengine-wq/AniMix/releases/latest), а 2.0 New Sense находится в разработке.

## Скачать и установить

| Платформа | Что скачать | Как запустить |
| --- | --- | --- |
| Android 8.0+ | APK из последнего релиза | Открыть APK и разрешить установку. |
| Windows 10/11 x64 | ZIP из последнего релиза | Распаковать в постоянную папку, запустить `AniMix\AniMix.exe`. VLC отдельно не нужен. |

**[Открыть последний релиз →](https://github.com/Wengine-wq/AniMix/releases/latest)**

В новых версиях приложения обновления предлагаются на главном экране. При обновлении Android поверх предыдущего New Horizons должна совпадать подпись APK. В релизе также есть `SHA256SUMS.txt` для проверки контрольных сумм файлов.

## Что дальше: 2.0 New Sense

Сейчас идёт работа над новым оформлением: жидким стеклом, цветовыми темами, профилем и удобством навигации. Бета ещё дорабатывается, поэтому стабильный релиз и экспериментальные сборки не стоит путать.

Хочешь посмотреть, как развивается проект, или предложить идею? В [официальном Telegram-канале](https://t.me/animixoff) будут новости, релизы и обсуждения изменений. Если обнаружил ошибку, можно также создать [Issue на GitHub](https://github.com/Wengine-wq/AniMix/issues).

## Для разработчиков

AniMix написан на Kotlin и Compose Multiplatform.

| Папка | Содержимое |
| --- | --- |
| `shared` | Общий интерфейс, навигация, каталог, библиотека и синхронизация. |
| `androidApp` | Android-приложение, манифест и подпись релиза. |
| `desktopApp` | Windows-приложение и упаковка с VLC. |
| `server` | Исходники серверной реализации аккаунтов на Node.js и PostgreSQL. |
| `docs` | Документация проекта. |

<details>
<summary><b>Сборка и тестирование</b></summary>

Нужны JDK 21 и Android SDK (путь в `local.properties`).

```powershell
.\gradlew :desktopApp:run
.\gradlew :shared:desktopTest
.\gradlew :androidApp:assembleDebug
.\gradlew :androidApp:assembleRelease
.\gradlew :desktopApp:createReleaseDistributable
```

Debug APK устанавливается отдельно (`app.animix.newhorizons.v3dev`). Для release APK необходим ключ подписи; параметры находятся в `%USERPROFILE%\.animix\release.properties`. Первая сборка Windows скачивает и проверяет среду VLC (около 82 МБ).

Серверная часть: [server/README.md](server/README.md).

Версии линии re: `1.<minor>.<patch> re`, тег `v1.<minor>.<patch>-re`, versionCode = 3000 + minor × 100 + patch. Инструкции: [docs/app-updates.md](docs/app-updates.md).

</details>

<details>
<summary><b>Документация</b></summary>

- [Правила интерфейса](docs/interface-guidelines.md)
- [Синхронизация онлайн-профиля](docs/account-sync.md) · [Друзья, Horizon Link, итоги года](docs/social-horizon-review.md)
- [Просмотр, уровень и экономия батареи](docs/viewing-levels-power.md) · [Watch Flow](docs/watch-flow.md)
- [Плеер и загрузки](docs/native-playback-downloads.md) · [Миграция с 2.x](docs/legacy-migration.md)
- [План следующей версии](docs/roadmap.md)

</details>

## Лицензия

Код распространяется под лицензией [MIT](LICENSE). Шрифт Inter: [SIL Open Font License](licenses/OFL-Inter.txt). [Лицензии комплектного VLC](licenses/native-video.md). Названия, постеры и описания аниме принадлежат их правообладателям.

<div align="center">

**[Скачать AniMix](https://github.com/Wengine-wq/AniMix/releases/latest) · [Telegram](https://t.me/animixoff) · [Сообщить об ошибке](https://github.com/Wengine-wq/AniMix/issues)**

</div>
