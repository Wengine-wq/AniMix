package app.animix.data

/** Public release identity. [AppVersion] remains the numeric package/protocol version. */
object AppRelease {
    const val version = "2.0.0-rc.1"
    /** The build number compared with GitHub releases tagged `v<build>-re` (see UpdateSource). */
    const val build = "2.0.0"
    const val name = "New Sense"
    /** The update's own name, shown in «О приложении». */
    const val title = "New Sense"
    const val label = "AniMix $version · $name"

    /** Changes in the current release. */
    val changes = listOf(
        "«Подобрано для вас» сохраняет результаты и быстрее появляется на главной.",
        "Меню профиля компактнее, а «Мои просмотры» читаются и с крупным шрифтом.",
        "На экране уровня отдельно виден прогресс до следующей награды.",
        "«Плеер+» преломляет кадр под кнопками. В обоих режимах шкала перемотки стала тоньше.",
        "Главная листает по одному постеру. Поиск находится в каталоге.",
        "Навигация преломляет содержимое под стеклом. На Android используется Vitro, на Windows — PrismalAGSL.",
        "Стеклянная панель и активная линза используют отдельные источники изображения. Пилюля преломляет значки и подписи.",
        "Системные панели восстанавливают контраст после полноэкранного плеера.",
        "После итогов года открывается сезонное зимнее оформление. Жанры и тематики в каталоге переведены на русский.",
        "В настройках загрузок можно задать число параллельных серий отдельно для Wi-Fi и мобильной сети.",
        "У Glacier новая светлая палитра и прозрачный знак в шапке.",
        "MyAnimeList даёт данные каталога, YummyAnime — русскую витрину, поиск и резервный каталог.",
        "Android-бета обновляет установленную Qt beta.1 и переносит правки библиотеки и профиля.",
    )
}

/** Where «О приложении» leads: the project on GitHub and the app's Telegram channel (support and ideas). */
object AppLinks {
    const val GITHUB = "https://github.com/Wengine-wq/AniMix"
    const val TELEGRAM = "https://t.me/animixoff"
}
