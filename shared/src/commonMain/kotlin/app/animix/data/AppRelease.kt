package app.animix.data

/** Public release identity. [AppVersion] remains the numeric package/protocol version. */
object AppRelease {
    const val version = "1.6.0 re"
    /** The build number compared with GitHub releases tagged `v<build>-re` (see UpdateSource). */
    const val build = "1.6.0"
    const val name = "New Horizons"
    /** The update's own name, shown in «О приложении». */
    const val title = "Horizon Renewal"
    const val label = "AniMix $version · $name"

    /** Changes in the current release. */
    val changes = listOf(
        "Загрузки серий идут параллельно при подходящем соединении. Если сборка MP4 не удалась, завершённые части остаются доступны для просмотра.",
        "Плеер учитывает размеры окна при повороте. Пауза сохраняется при возвращении в приложение.",
        "Horizon Link объединяет просмотренные отрезки и сохраняет позиции каждой серии отдельно.",
        "Итоги года получили новые сцены о знакомствах и времени просмотра. Жанры размещаются с учётом размера экрана.",
        "Сессия просмотра учитывает скорость плеера. Награды за уровни открываются раньше, а грани стекла стали заметнее.",
        "Уведомления в открытом приложении появляются в колокольчике. AniPulse временно на паузе.",
    )
}

/** Where «О приложении» leads: the project on GitHub and the app's Telegram channel (support and ideas). */
object AppLinks {
    const val GITHUB = "https://github.com/Wengine-wq/AniMix"
    const val TELEGRAM = "https://t.me/animixoff"
}
