# АвтоЛаунчер (Android Auto / Coolwalk для магнитол RK3326 и телефонов Android)

Публичный открытый Android-лаунчер в духе **Android Auto / Coolwalk** с дизайном **Material 3 Expressive** (`MaterialExpressiveTheme`, `MotionScheme.expressive()`, нативный `LinearWavyProgressIndicator`). Объединяет в одном экране встроенный 2D-навигатор (с опциональными живыми пробками **TomTom**), офлайн-камеры контроля скорости и **Яндекс.Музыку** с синхронным караоке.

Репозиторий: [github.com/smetankadroid/car](https://github.com/smetankadroid/car)

> ⚠️ **Безопасность:** в репозитории **нет** захардкоженных API-ключей или OAuth-токенов. Каждый пользователь вводит собственный бесплатный ключ TomTom и/или авторизуется в Яндекс.Музыке прямо в приложении при первом запуске (данные хранятся только локально в `DataStore Preferences`).

---

## Скачать готовый APK (GitHub Releases)

С каждого тега автоматически собираются **два отдельных релизных APK** (R8 + `shrinkResources`):

| Устройство | Архитектура | Файл в Releases |
|---|---|---|
| **Автомагнитолы Rockchip RK3326** (Android 11 / API 30, 1920×720, 32-бит) | `armeabi-v7a` | `car-launcher-v1.6.0-rk3326-armeabi-v7a.apk` |
| **Смартфоны и современные ГУ** (включая Pixel 9 / Android 14–18 Beta, 16KB ELF) | `arm64-v8a` | `car-launcher-v1.6.0-pixel-arm64-v8a.apk` |

Перейдите в раздел **[Releases](https://github.com/smetankadroid/car/releases/latest)** и скачайте файл под свою архитектуру.

---

## Что умеет лаунчер (v1.6.0)

### 1. Дружелюбный мастер первого запуска (Onboarding Wizard)
При первом открытии приложение само проведёт по 3 простым шагам без копания в настройках:
1. **Разрешения**: геолокация (GPS), уведомления (`POST_NOTIFICATIONS` для Android 13–18), системная яркость (`WRITE_SETTINGS`), лаунчер по умолчанию.
2. **TomTom API-ключ (по желанию)**: мини-инструкция и кнопка перехода на [my.tomtom.com](https://my.tomtom.com/), проверка ключа «на лету». Можно пропустить и ездить бесплатно на Valhalla/OSRM + Nominatim/Photon.
3. **Яндекс.Музыка (по желанию)**: вход через встроенный WebView или ручная вставка OAuth-токена.

Любой шаг можно пропустить; мастер всегда доступен заново в **Настройки → Запустить мастер настройки заново**.

### 2. Встроенный 2D-навигатор (MapLibre SurfaceView)
- **Никаких внешних навигаторов** — маршруты и ведение строятся прямо внутри карточки карты.
- **С TomTom API-ключом** (бесплатный тариф на [my.tomtom.com](https://my.tomtom.com/)):
  - **Живые пробки и ДТП / перекрытия** поверх карты (тайловые слои TomTom Raster Flow `relative0`/`relative0-dark` и Incidents `s0`/`s0-dark`, отдельный переключатель ДТП в настройках);
  - **Знак ограничения скорости** рядом со спидометром (из секций `SPEED_LIMIT` активного маршрута TomTom Routing API + из **Snap to Roads API** при свободной езде без маршрута, с fallback на лимит активной камеры);
  - **Маршруты с учётом пробок** (`calculateRoute`, до 2 альтернатив) и бейджи `+X мин пробки` на вариантах и в нижней панели поездки;
  - **Быстрый поиск адресов и мест** (Fuzzy Search v2, включая быструю кнопку «Шиномонтаж») и обратное геокодирование по тапу на карту;
  - **Дом / Работа / Избранное**: быстрые кнопки «Дом» и «Работа» прямо на карте, сохранение текущего места или найденного адреса, сохранение точки из карточки предпросмотра маршрута.
- **Без ключа или при сбое сети**: прозрачный автоматический fallback на бесплатные **Valhalla** (`valhalla1.openstreetmap.de`, альтернативы + русский язык), **OSRM**, **Nominatim** и **Photon** (сортировка по расстоянию, приоритет ближайших точек).
- **6 стилей карты (дневные и тёмные)**: `Тёмная вектор` (OpenFreeMap Dark), `Дневная вектор` (OpenFreeMap Bright), `TomTom тёмная`, `TomTom дневная` (`Map Display API`, `language=ru-RU`), `Тёмная растр` (ArcGIS Dark), `Дневная OSM`.
- **Офлайн-карты** (`MapLibre OfflineManager`): скачивание векторных тайлов в память устройства через **Настройки → Офлайн-карты** (пресеты: «Вокруг меня ±40 км», «Оренбург и пригород», «Оренбургская область», «Москва и МО», выбор дневного или тёмного стиля, удаление регионов и очистка кэша).
- **Полное ведение**:
  - камера в нижней трети экрана с авто-масштабированием по скорости и защитой от дрожания на стоянке;
  - верхняя карточка манёвра + превью следующего шага **«Затем»**;
  - русские голосовые подсказки (TTS) со склонениями расстояний и связками манёвров;
  - автоматическое перестроение при уходе с маршрута и история недавних адресов.

### 3. Яндекс.Музыка + Караоке
- **Демо-режим из коробки**: без токена сразу доступны тестовые треки с живым синхронным LRC-караоке и динамической палитрой.
- **Полная интеграция с Яндекс.Музыкой**: «Моя волна», плейлисты, «Мне нравится» (с синхронным статусом `♥`), поиск треков, прямые потоки для ExoPlayer, синхронный текст LRC.
- **Автоматический fallback текстов на LRCLIB** (`https://lrclib.net/api/get`) с дисковым LRU-кэшем (до 200 треков).
- **Динамическая палитра** из обложки текущего трека (`androidx.palette:palette-ktx`) + волнистый прогресс-бар (`LinearWavyProgressIndicator`, останавливается на паузе).
- **Чистый режим обложки** и переключение в режим караоке в один тап.

### 4. Встроенная база камер РФ + голосовые предупреждения (TTS)
- **База камер всей России встроена в APK** (`app/src/main/assets/speedcam_ru.dat`, сжата из экспорта OpenSpeedcam iGO Primo: 111 526 записей, из них ~76 925 реальных камер, включая Оренбургскую область). Служебные метки въезда в НП, школ и опасных участков отфильтровываются, чтобы не спамить.
- **Голосовое предупреждение о камере (TTS)** срабатывает **только при превышении** лимита камеры на заданный порог (по умолчанию **`+10 км/ч`**, например от 70 км/ч на камере 60; настраивается `0 / +10 / +15 / +20 км/ч`), с паузой анти-спама 25 секунд.
- Также поддерживается импорт собственного `speedcam.txt` / `.gz` (iGO / Navitel / OpenSpeedcam, 6 или 7 колонок, `DIRTYPE` = `0 / 1 / 2`, фильтрация по курсу ±40°) через системный пикер (SAF) и возврат к встроенной базе РФ в один тап.
- Пространственный grid-индекс в памяти, настраиваемый порог визуального/звукового превышения (`0 / +10 / +15 / +20 км/ч`) и короткие WAV-оповещения через `SoundPool`.

### 5. Производительность и оптимизации под RK3326
- **Один процесс, одна `Activity`** (`singleTask`, категории `HOME` + `DEFAULT` + `LAUNCHER`).
- **Без блюра, `RenderEffect`, glassmorphism** и тяжёлых теней поверх карты.
- **Строго 2D-карта на `SurfaceView`** (`tilt = 0`, `minPitch = maxPitch = 0`, `textureMode(false)`), пул до 25 ближайших камер.
- **Подавление лишних обновлений GPU**: пропуск микродвижений камеры (`< 0.5 м`, `< 1.5°`, `< 0.05` зума) на стоянке и немедленная синхронизация жизненного цикла `MapView`.
- **Обновление часов** по системному `ACTION_TIME_TICK` + мгновенный `refreshNow()` при пробуждении/возврате в приложение.
- **Релизная сборка с R8** (`isMinifyEnabled = true`, `isShrinkResources = true`).

---

## Структура проекта

```text
app/src/main/
├── assets/speedcam_ru.dat      # Встроенная база камер РФ (OpenSpeedcam, ~1.2 МБ gzip)
└── java/com/rk3326/carlauncher/
    ├── CarLauncherApp.kt          # AppContainer + OfflineMapManager
    ├── MainActivity.kt            # Single Activity, системные бары, яркость, разрешения (GPS + Notifications), SAF
    ├── core/
    │   ├── audio/                 # ExoPlayer + MediaSession + AUDIOFOCUS_GAIN + демо-тикер
    │   ├── lyrics/                # Парсер LRC, бинарный поиск, кэш (LRU 200), LRCLIB fallback
    │   ├── map/                   # MapController, MapLibreMapController (6 стилей + Traffic/Incidents), OfflineMapManager, GpsLocationTracker
    │   ├── navigation/            # TomTomClient (Routing/Search/Reverse/SnapToRoads), RoutingClient, NavigationTracker, VoiceNavigator
    │   ├── speedcam/              # Парсер speedcam.txt/.gz, GeoMath, grid-индекс, AlertEngine (звук + TTS порог), SoundPool
    │   ├── system/                # DataStore, VolumeController, BrightnessController, AppRepository, ClockTicker, PermissionHelper
    │   └── yandex/                # OkHttp + kotlinx.serialization клиент Яндекс.Музыки, DTO, DemoMusicCatalog
    └── ui/
        ├── MainViewModel.kt       # Связка всех модулей, корутин и StateFlow
        ├── HomeScreen.kt          # Адаптивный экран 1920×720 / смартфоны
        ├── theme/                 # MaterialExpressiveTheme + PaletteColorExtractor
        ├── components/            # LeftRail, MapCard (знак скорости, Дом/Работа), KaraokeMusicCard
        └── overlays/              # OnboardingWizard, YandexOAuthWebViewOverlay, PlaceSearchSheet, OfflineMapsSheet, BrightnessPopup, AppsSheet, LibrarySheet, SettingsDialog
```

---

## Получение бесплатного API-ключа TomTom (для пробок, ДТП, подложек и знака скорости)

1. Откройте новый портал [my.tomtom.com](https://my.tomtom.com/) и войдите / зарегистрируйте бесплатный аккаунт.
2. Перейдите в раздел **Keys → API & SDK Keys**, создайте ключ и отметьте следующие **6 API**:
   - **Routing API** — маршруты с пробками и ограничения скорости на маршруте;
   - **Search API** — поиск адресов и POI;
   - **Reverse Geocoding API** — определение адреса по тапу на карту;
   - **Traffic API** — пробки и ДТП / перекрытия дорог;
   - **Map Display API** — дневная и тёмная растровые карты TomTom с русскими подписями;
   - **Snap to Roads API** — знак ограничения скорости при езде без маршрута.
3. Вставьте ключ в мастере первого запуска или в **Настройки → Навигация и пробки TomTom** и нажмите **Проверить и сохранить**.

Ключ хранится только на вашем устройстве. Если ключ не задан или часть API отключена/лимит исчерпан, лаунчер автоматически использует бесплатные OpenFreeMap, Valhalla/OSRM и Nominatim/Photon.

---

## Подключение Яндекс.Музыки

1. Откройте **Мастер настройки** или **Приложения → Настройки → Яндекс.Музыка (OAuth)**.
2. **Способ 1 (WebView):** нажмите **Вход (WebView)** и войдите в аккаунт — `access_token` извлечётся автоматически.
3. **Способ 2 (вручную):** откройте в браузере:
   ```text
   https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d
   ```
   Скопируйте значение `access_token=...` из адресной строки после `#` (до `&`) и вставьте в поле токена.

---

## База камер (встроенная РФ или свой `speedcam.txt`)

- База камер РФ (OpenSpeedcam) уже встроена в APK и работает сразу после установки, офлайн.
- Чтобы обновить на свой файл: скачайте `speedcam.txt` (или `.gz`) в формате iGO / Navitel, положите в `Download` и выберите через **Настройки → База камер → Выбрать speedcam.txt**.
- Кнопка **Вернуть встроенную базу РФ** восстанавливает комплектную базу.
- Порог визуального/звукового превышения (`0 / +10 / +15 / +20 км/ч`, по умолчанию `+20`) и порог голосового предупреждения (`0 / +10 / +15 / +20 км/ч`, по умолчанию `+10`) настраиваются раздельно.

---

## Установка и настройка на RK3326 (Android 11)

- **Через ADB:**
  ```bash
  adb install -r car-launcher-v1.6.0-rk3326-armeabi-v7a.apk
  ```
- **С USB-флешки:** скопируйте нужный APK на флешку FAT32 и откройте его через файловый менеджер.
- **Лаунчером по умолчанию:** нажмите аппаратную кнопку **Home** и выберите **АвтоЛаунчер → Всегда** (или откройте **Настройки → Лаунчер по умолчанию**).
- **Яркость на китайских ГУ (MCU):** если системная регулировка игнорируется магнитолой, оставьте включённым переключатель **Программное затемнение (MCU)** — он комбинирует `SCREEN_BRIGHTNESS`, `window.attributes.screenBrightness` и лёгкий затемняющий слой.

---

## Сборка из исходников

Требуется JDK 17–21 и Android SDK с `platforms;android-35` (`sdk.dir=...` в `local.properties`).

```bash
# Юнит-тесты
./gradlew testDebugUnitTest

# Отладочная сборка
./gradlew assembleDebug

# Релизные APK под обе архитектуры (armeabi-v7a и arm64-v8a)
./gradlew assembleRelease
```

> В `settings.gradle.kts` зеркало Google для Maven Central (`https://maven-central.storage-download.googleapis.com/maven2/`) поставлено перед `mavenCentral()`.

Выходные файлы:
- `app/build/outputs/apk/release/app-armeabi-v7a-release.apk` (RK3326, 32-бит)
- `app/build/outputs/apk/release/app-arm64-v8a-release.apk` (Pixel / arm64, 64-бит, 16KB alignment)

---

## Стек и зависимости

- `AGP 8.9.1`, `Gradle Wrapper 8.11.1`, `Kotlin 2.1.21`
- `compileSdk = 35`, `minSdk = 28`, `targetSdk = 35`
- `Compose BOM 2026.06.00` + `material3:1.5.0-alpha18`
- `Media3 1.8.0` (`exoplayer`, `session`, `common`)
- `MapLibre Native Android SDK 11.13.5` (OpenGL ES)
- `OkHttp 4.12.0`, `kotlinx-serialization-json 1.8.1`, `kotlinx-coroutines-android 1.10.2`
- `DataStore Preferences 1.1.7`, `Palette KTX 1.0.0`, `Coil Compose 2.7.0`

---

## Лицензия и использование

Проект опубликован для свободного личного использования и доработки. Не забудьте использовать собственные ключи TomTom и собственные OAuth-данные при сборке форков.
