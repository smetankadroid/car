# АвтоЛаунчер (Android Auto / Coolwalk для RK3326)

Автономный автомобильный лаунчер для Android-магнитолы на базе **Rockchip RK3326** (4× Cortex-A35 @ 1.5 ГГц, Mali-G31, Android 11 / API 30, экран 1920×720, строго 32-бит `armeabi-v7a`).

Интерфейс построен на **Kotlin + Jetpack Compose + Material 3 Expressive** (`MaterialExpressiveTheme`, `MotionScheme.expressive()`, нативный `LinearWavyProgressIndicator` из `material3:1.5.0-alpha18`) с тёмной высококонтрастной темой и динамической палитрой из обложки трека.

---

## Ключевые особенности и оптимизации под RK3326

- **Один процесс, одна `Activity`** (`singleTask`, категории `HOME` + `DEFAULT` + `LAUNCHER`).
- **Строго `armeabi-v7a`**: в `app/build.gradle.kts` задан `abiFilters += "armeabi-v7a"`. В релизном APK присутствуют только 32-битные нативные библиотеки (`libmaplibre.so`, `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so`).
- **Без тяжёлых графических эффектов**: нет блюра, `RenderEffect`, glassmorphism и тяжёлых теней поверх карты.
- **2D-карта на `SurfaceView`**: `MapLibreMapOptions.textureMode(false)`, наклон заблокирован (`tilt = 0`, `minPitch = maxPitch = 0`), маркеры камер ограничены пулом до 25 ближайших точек в радиусе 2 км. Углы карты аккуратно маскируются лёгким Compose `Canvas`-слоем под цвет фона `#0B0E14`, что исключает артефакты клиппинга `SurfaceView` на Android 11.
- **Минимум рекомпозиций и фоновых потоков**:
  - часы обновляются строго по системному `ACTION_TIME_TICK` (раз в минуту);
  - активная строка караоке вычисляется через `derivedStateOf` и бинарный поиск `O(log N)`;
  - вся сеть, парсинг LRC, пространственный поиск камер и извлечение палитры (`androidx.palette`) выполняются на `Dispatchers.IO` / `Dispatchers.Default`;
  - волна прогресс-бара останавливается при паузе (`amplitude = 0`, `waveSpeed = 0.dp`).
- **Адаптивная вёрстка под 1920×720** без хардкода dp: пропорции на `BoxWithConstraints` + `weight(...)` — левая панель `~11%`, карта `60%` остатка, Яндекс.Музыка + караоке `40%` остатка; все кнопки >= 48–56 dp.
- **Релизная сборка с R8** (`isMinifyEnabled = true`, `isShrinkResources = true`).

---

## Структура проекта

```text
app/src/main/java/com/rk3326/carlauncher/
├── CarLauncherApp.kt              # AppContainer (DI без лишних фреймворков)
├── MainActivity.kt                # Single Activity, системные бары, яркость окна, SAF, медиа-кнопки
├── core/
│   ├── audio/                     # ExoPlayer + MediaSession + AUDIOFOCUS_GAIN + демо-тикер
│   ├── lyrics/                    # Парсер LRC, бинарный поиск, кэш (LRU 200), LRCLIB fallback
│   ├── map/                       # MapController, MapLibreMapController (2D SurfaceView), GpsLocationTracker
│   ├── speedcam/                  # Парсер speedcam.txt, GeoMath, grid-индекс, AlertEngine, SoundPool
│   ├── system/                    # DataStore, VolumeController, BrightnessController, AppRepository, ClockTicker
│   └── yandex/                    # OkHttp + kotlinx.serialization клиент Яндекс.Музыки, DTO, DemoMusicCatalog
└── ui/
    ├── MainViewModel.kt           # Связка всех модулей и StateFlow
    ├── HomeScreen.kt              # Корневой экран 1920×720
    ├── theme/                     # MaterialExpressiveTheme + PaletteColorExtractor
    ├── components/                # LeftRail, MapCard, KaraokeMusicCard
    └── overlays/                  # BrightnessPopup, AppsSheet, LibrarySheet, SettingsDialog
```

---

## Сборка и тестирование

Требуется JDK 17–21 и Android SDK с `platforms;android-35` (в `local.properties` укажите путь `sdk.dir=...`).

```bash
# Юнит-тесты (LrcParserTest, SpeedcamParserTest, BearingFilterTest)
./gradlew testDebugUnitTest

# Отладочная сборка
./gradlew assembleDebug

# Релизная сборка с R8 и shrinkResources (подписана debug-ключом по умолчанию)
./gradlew assembleRelease
```

> Примечание по Gradle-зависимостям: в `settings.gradle.kts` зеркало Google для Maven Central (`https://maven-central.storage-download.googleapis.com/maven2/`) поставлено перед `mavenCentral()`.

Готовые файлы после сборки:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (~83 МБ, без R8)
- Release APK: `app/build/outputs/apk/release/app-release.apk` (~17 МБ, `armeabi-v7a` + R8 + `shrinkResources`)

Для боевого подписания release-сборки замените `signingConfig` в `app/build.gradle.kts` на собственный keystore (файл ключа и пароли не коммитьте в git).

---

## Установка на магнитолу RK3326 (Android 11)

### Способ 1: через ADB (по USB или Wi-Fi)
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Способ 2: с USB-флешки
1. Скопируйте `app-release.apk` на флешку FAT32.
2. Откройте встроенный файловый менеджер на ГУ и запустите установку (разрешите установку из неизвестных источников для файлового менеджера).

### Назначение лаунчером по умолчанию
1. Нажмите аппаратную кнопку **Home** на магнитоле — Android предложит выбрать рабочий стол. Выберите **АвтоЛаунчер → Всегда**.
2. Либо откройте **Меню приложений → Настройки → Разрешения и система → Лаунчер по умолчанию → Выбрать** (откроется системный экран `ACTION_HOME_SETTINGS`).

---

## Выдача разрешений и яркость на китайских ГУ

Все разрешения можно выдать прямо из экрана **Настройки → Разрешения и система**:

- **Геолокация (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`)**: нужна для позиции на карте, скорости (`км/ч`) и срабатывания камер. Без GPS доступна симуляция **Демо GPS-маршрут** в настройках.
- **Системная яркость (`WRITE_SETTINGS`)**: позволяет менять `Settings.System.SCREEN_BRIGHTNESS`.
- **Программное затемнение (MCU)**: многие китайские ГУ на RK3326 управляют подсветкой через MCU и игнорируют системную яркость Android. Переключатель **Программное затемнение (MCU)** в попапе яркости и настройках включает трёхуровневый fallback: системная яркость + `window.attributes.screenBrightness` + лёгкий затемняющий оверлей поверх интерфейса (не блокирует нажатия).

> По умолчанию на главном экране нет кнопки «Назад» (на ГУ есть аппаратная кнопка `↩`). Если включить **Полноэкранный режим (скрыть системный бар)**, компактная кнопка «Назад» автоматически появится внутри оверлеев **Приложения**, **Библиотека** и **Настройки**.

---

## Авторизация в Яндекс.Музыке и демо-режим

Пока токен не введён, лаунчер автоматически запускается в **демо-режиме** с 3 русскоязычными демо-треками и полным синхронным LRC-караоке — удобно проверять интерфейс, лайк, волнистый прогресс-бар и динамическую палитру прямо на столе или в машине без интернета.

Чтобы подключить реальную **Яндекс.Музыку** («Мою волну», лайки, плейлисты, поиск, потоки MP3 и LRC-тексты):

1. Откройте **Приложения → Настройки → Яндекс.Музыка (OAuth)** (или тапните по шапке карточки музыки → иконка шестерёнки).
2. **Вариант А — Встроенный WebView**: нажмите **Вход (WebView)**, войдите в свой Яндекс-аккаунт — токен `access_token` извлечётся из URL-редиректа автоматически.
3. **Вариант Б — Вручную** (если на ГУ неудобно вводить пароль):
   - На телефоне или ПК откройте в браузере ссылку OAuth:
     ```
     https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d
     ```
   - Войдите в аккаунт и скопируйте значение параметра `access_token=...` из адресной строки после символа `#` (до `&`).
   - Вставьте токен в поле **OAuth-токен Яндекс.Музыки** и нажмите **Сохранить**.

Токен хранится локально в `DataStore Preferences` на устройстве; в коде нет захардкоженных секретов.

Если у трека нет текста в API Яндекса, `LyricsRepository` автоматически делает запрос к бесплатному **LRCLIB** (`https://lrclib.net/api/get`) и кэширует LRC локально (до 200 файлов, LRU).

---

## Загрузка офлайн-базы камер (`speedcam.txt`)

Лаунчер поддерживает стандартный текстовый формат **iGO / Navitel / OpenSpeedcam**:

- 7 колонок: `IDX,LON,LAT,TYPE,SPEED,DIRTYPE,DIRECTION`
- 6 колонок: `LON,LAT,TYPE,SPEED,DIRTYPE,DIRECTION`

Поддерживаются `DIRTYPE`:
- `0` — все направления (360°),
- `1` — одно направление (`DIRECTION ±40°`),
- `2` — оба направления (`DIRECTION ±40°` и `DIRECTION + 180° ±40°`).

### Как загрузить свою базу:
1. Скачайте свежий файл `speedcam.txt` (например, с **OpenSpeedcam.net** или аналогичного открытого каталога в формате iGO).
2. Скопируйте файл в папку `Download` на магнитоле (через флешку, браузер или `adb push speedcam.txt /sdcard/Download/`).
3. Откройте **Настройки → База камер (speedcam.txt) → Выбрать speedcam.txt** и выберите файл через системный пикер (SAF).
4. Настройте порог превышения (`0 / +10 / +15 / +20 км/ч`, по умолчанию `+20`) и проверьте звук кнопкой **Тест** (`SoundPool` + короткие встроенные WAV-сигналы `res/raw/speedcam_beep.wav` и `res/raw/speedcam_overspeed.wav`).

По умолчанию в приложение встроена компактная демо-база камер (Москва / Санкт-Петербург), выровненная с режимом **Демо GPS-маршрут**.

---

## Расширение: замена MapLibre на Yandex MapKit

Карта изолирована за интерфейсом [`MapController`](app/src/main/java/com/rk3326/carlauncher/core/map/MapController.kt). По умолчанию используется `MapLibreMapController` (OpenGL ES, тайлы CartoDB Dark Matter / OpenStreetMap, API-ключ не требуется).

Чтобы при желании переключиться на **Yandex MapKit**:

1. Получите ключ MapKit в кабинете разработчика Яндекса и добавьте его **только локально** в `local.properties` (файл уже в `.gitignore`):
   ```properties
   YANDEX_MAPKIT_KEY=ваш_ключ
   ```
2. Пробросьте ключ в `app/build.gradle.kts` через `buildConfigField("String", "YANDEX_MAPKIT_KEY", "\"${localProps["YANDEX_MAPKIT_KEY"] ?: ""}\"")` и добавьте зависимость `com.yandex.android:maps.mobile:...` (проверив наличие `armeabi-v7a`!).
3. Создайте класс `YandexMapKitController : MapController` (отключите 3D-здания и `tilt`, зафиксируйте `tilt = 0f`, используйте `MapView` в режиме `SurfaceView` / non-movable если требуется).
4. Инициализируйте `MapKitFactory.setApiKey(BuildConfig.YANDEX_MAPKIT_KEY)` в `CarLauncherApp` и подставьте `YandexMapKitController` в `ui/components/MapCard.kt` вместо `MapLibreMapController`.

---

## Зависимости (проверенные совместимые версии)

- `AGP 8.9.1`, `Gradle Wrapper 8.11.1`, `Kotlin 2.1.21`
- `compileSdk = 35`, `minSdk = 28`, `targetSdk = 35`
- `Compose BOM 2026.06.00` + `material3:1.5.0-alpha18` (настоящий `MaterialExpressiveTheme` + `LinearWavyProgressIndicator`, `minCompileSdk = 35`)
- `Media3 1.8.0` (`exoplayer`, `session`, `common`)
- `MapLibre Native Android SDK 11.13.5` (OpenGL ES, `armeabi-v7a`, без требования Vulkan 1.1)
- `OkHttp 4.12.0`, `kotlinx-serialization-json 1.8.1`, `kotlinx-coroutines-android 1.10.2`
- `DataStore Preferences 1.1.7`, `Palette KTX 1.0.0`, `Coil Compose 2.7.0`
