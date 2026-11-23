package app.animix.data

/** Public release identity. [AppVersion] remains the numeric package/protocol version. */
object AppRelease {
    const val version = "1.4.1 re"
    /** The build number compared with GitHub releases tagged `v<build>-re` (see UpdateSource). */
    const val build = "1.4.1"
    const val name = "New Horizons"
    /** The update's own name, shown in «О приложении». */
    const val title = "In Motion"
    const val label = "AniMix $version · $name"

    /** What changed since the previous version, in the words of the release notes on GitHub. */
    val changes = listOf(
        "Полки главной при запуске появляются мягким каскадом, одна за другой, а не все разом.",
        "Карточка «Продолжить просмотр» по удержанию открывает меню, как постер, и в нём подсвечен ваш кадр.",
        "Полоска прогресса в «Продолжить просмотр» плавно дорастает, когда вы возвращаетесь из плеера.",
        "Двойной тап по краю видео при скрытых кнопках отвечает мягкой волной с той стороны.",
        "Кнопки плеера появляются и прячутся с лёгким масштабом, а не просто вспыхивают.",
        "Иконка выбранной вкладки в навбаре слегка пружинит, когда к ней приходит капля.",
        "В каталоге и поиске заголовок при прокрутке переезжает в компактную матовую шапку.",
        "Размытые фоны декодируются из маленьких картинок: переходы между экранами плавнее и экономнее.",
    )
}

/** Where «О приложении» leads: the project on GitHub and the app's Telegram channel (support and ideas). */
object AppLinks {
    const val GITHUB = "https://github.com/Wengine-wq/AniMix"
    const val TELEGRAM = "https://t.me/animixoff"
}
