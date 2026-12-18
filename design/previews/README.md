# Превью интерфейса

Сравнение навигации использует реальные модификаторы Compose из приложения. Фон нарисован специально для превью. Сервисы приложения не запускаются.

Из корня проекта в PowerShell

```powershell
& .\gradlew.bat :desktopApp:glassPreview --console=plain
```

Команда обновляет `liquid-glass-comparison.png` и `liquid-glass-comparison-light.png`. Слева показана линза Haze, справа — навигация с Cloudy поверх размытия Haze.

Превью Horizon Renewal используют компоненты итогов года и контуры стекла приложения на демонстрационных данных.

```powershell
.\gradlew.bat :desktopApp:reviewPreview --offline
```

`horizon-renewal.png` и `horizon-renewal-light.png` показывают размещение жанров и грани в двух темах. `horizon-story.png` показывает три сцены итогов года.
