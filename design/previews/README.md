# Превью интерфейса

## New Sence

Превью использует витрину и навигацию 2.0 на демонстрационных данных. Варианты шириной 390 dp показывают компоновку для телефона с Windows-рендерером. Широкое превью показывает ту же композицию в окне. Сервисы приложения не запускаются.

Из корня проекта в PowerShell

```powershell
.\gradlew.bat :desktopApp:newSencePreview :desktopApp:glassPreview --offline
```

Сравнение `new-sence-renderers.png` показывает матовое размытие и преломление PrismalAGSL на общем фоне. Файлы `liquid-glass-comparison*.png` относятся к сборке 1.6.

`new-sence-refraction-study.png` показывает, как сетка смещается и расходится по цветам у оптической кромки. `new-sence-pill-lift.png` показывает линзу при захвате, `new-sence-pill-drag.png` — в движении. Прогон проверяет выбор карточки, отдельную вкладку профиля, клик поверх содержимого и переключение вкладки при отпускании капсулы.

`new-sence-pill-motion.png` и `new-sence-pill-still.png` показывают одну позицию пилюли во время движения и после остановки указателя. Прогон сравнивает кадры быстрого и медленного жестов. В `new-sence-pill-gesture.gif` записана последовательность Windows от захвата до отпускания.

`new-sence-noon.png` и `new-sence-midnight.png` показывают пастельную и ночную палитры. `new-sence-winter-light.png` и `new-sence-winter-dark.png` показывают светлую и тёмную палитры зимней награды. Снег и свечение отрисовываются на фоне экрана в приложении.

## Horizon Renewal

Превью Horizon Renewal используют компоненты итогов года и контуры стекла приложения на демонстрационных данных.

```powershell
.\gradlew.bat :desktopApp:reviewPreview --offline
```

`horizon-renewal.png` и `horizon-renewal-light.png` показывают размещение жанров и грани в двух темах. `horizon-story.png` показывает три сцены итогов года.
