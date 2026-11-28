package app.animix.data

/** Public release identity. [AppVersion] remains the numeric package/protocol version. */
object AppRelease {
    const val version = "1.5.0 re"
    /** The build number compared with GitHub releases tagged `v<build>-re` (see UpdateSource). */
    const val build = "1.5.0"
    const val name = "New Horizons"
    /** The update's own name, shown in «О приложении». */
    const val title = "Side by Side"
    const val label = "AniMix $version · $name"

    /** What changed since the previous release (1.4.0 re), in the words of the release notes on GitHub. */
    val changes = listOf(
        "Серверы AniMix приостановлены. Главный профиль снова локальный: списки, история, уровень и достижения хранятся на устройстве и работают как прежде.",
        "Horizon Link теперь работает без сервера. Телефон и ПК в одной сети Wi-Fi находят друг друга сами, а связать их нужно один раз — шестизначным кодом или QR-кодом.",
        "Связанные устройства сводят списки, позиции в сериях, просмотренные отрезки, достижения и часы. Время, посмотренное на двух устройствах, не удваивается.",
        "Серию можно отправить на другой экран из плеера или забрать оттуда кнопкой «Продолжить здесь» — первое устройство само встанет на паузу.",
        "Прогресс начатой серии бежит по контуру её плашки, а не тонкой полоской внизу.",
        "Грани стекла ловят свет, когда наклоняешь телефон, а на ПК — вслед за курсором. В «Производительности» отблеск можно сделать статичным.",
        "Друзья и онлайн-профиль никуда не пропали из меню: они честно говорят, что серверы на паузе.",
        "Окна появляются мягкой пружиной, полки главной — каскадом, а кнопки плеера — с лёгким масштабом.",
        "Меню по удержанию у карточек «Продолжить просмотр», волна двойного тапа по краю видео и компактная шапка при прокрутке каталога и поиска.",
    )
}

/** Where «О приложении» leads: the project on GitHub and the app's Telegram channel (support and ideas). */
object AppLinks {
    const val GITHUB = "https://github.com/Wengine-wq/AniMix"
    const val TELEGRAM = "https://t.me/animixoff"
}
