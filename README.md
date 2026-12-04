# ChessOverlay (Android, On-Demand Mode)

Android-приложение-оверлей поверх chess.com, работающее в **ручном (on-demand) режиме**: по нажатию плавающей кнопки приложение делает один скриншот через `MediaProjection`, распознаёт позицию через OpenCV template matching, вычисляет лучший ход локальным Stockfish (UCI) и рисует стрелку поверх доски.

> **Юридический статус и Fair Play:**
> Приложение использует только штатные Android API (`MediaProjection`, `TYPE_APPLICATION_OVERLAY`, `ProcessBuilder`), не модифицирует APK chess.com, не перехватывает трафик и не требует root.
> Однако использование подсказок в живых рейтинговых партиях нарушает **Fair Play ToS chess.com** и грозит блокировкой аккаунта. Код предназначен для анализа завершённых партий, решения задач, игры против Stockfish офлайн и accessibility.

---

## Архитектура

- `MainActivity` — запрос разрешений (`SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`, `MediaProjection`), выбор стороны (`White` / `Black` внизу), запуск/остановка сервиса.
- `CalibrationActivity` + `CalibrationView` — калибровка прямоугольника доски (`boardRect`) с сеткой 8×8.
- `OverlayService` — Foreground Service (`mediaProjection`), управляет плавающей кнопкой и прозрачным оверлеем `ArrowView`.
- `ScreenCapture` — одноразовый снимок экрана (`MediaProjection` + `ImageReader`).
- `BoardRecognizer` — OpenCV template matching (64 клетки → FEN).
- `StockfishEngine` — обёртка над UCI-процессом `libstockfish.so` (`position fen ...`, `go depth 15` → `bestmove`).
- `ArrowView` — отрисовка стрелки `from → to` поверх доски (автоскрытие через 5 секунд).

---

## Ручные шаги перед сборкой

### 1. Бинарник Stockfish (`arm64-v8a`)
Поместите скомпилированный под Android `arm64-v8a` бинарник Stockfish по пути:
```
app/src/main/jniLibs/arm64-v8a/libstockfish.so
```
*(Имя `lib*.so` и `useLegacyPackaging = true` в `app/build.gradle.kts` нужны, чтобы Android распаковал бинарник в `nativeLibraryDir` с правами на исполнение).*

Сборка из исходников через Android NDK:
```bash
git clone https://github.com/official-stockfish/Stockfish.git
cd Stockfish/src
make -j$(nproc) build ARCH=armv8 COMP=ndk
cp stockfish /path/to/ChessOverlay/app/src/main/jniLibs/arm64-v8a/libstockfish.so
```

### 2. 12 шаблонов фигур (PNG)
Сделайте скриншот доски chess.com в вашей теме и разрешении, вырежьте 12 фигур (без фона клетки или с минимальным захватом центра фигуры) и сохраните в:
```
app/src/main/assets/templates/
  wP.png, wN.png, wB.png, wR.png, wQ.png, wK.png
  bP.png, bN.png, bB.png, bR.png, bQ.png, bK.png
```

### 3. OpenCV Android SDK
В `app/build.gradle.kts` подключена зависимость `org.opencv:opencv:4.9.0` из Maven Central. Если вы используете локальный OpenCV Android SDK модуль, замените её на `implementation(project(":opencv"))`.

---

## Запуск

1. Откройте проект в **Android Studio** (JDK 17, Android Gradle Plugin 8.5+).
2. Соберите и установите на устройство `arm64-v8a` (Android 8.0+ / API 26+).
3. В приложении:
   - Нажмите **1. Grant Overlay Permission** и разрешите показ поверх других окон.
   - Нажмите **2. Calibrate Board Rect** и подгоните зелёную сетку 8×8 под доску.
   - Выберите вашу сторону (**White** или **Black** внизу доски).
   - Нажмите **3. Start Overlay Service** и подтвердите захват экрана.
4. Откройте chess.com и на своём ходе нажмите плавающую кнопку.
