# Sofies gate 5 (v1.0.0)

Оффлайн Android-игра (Kotlin / Jetpack Compose / Jetpack Glance) — гибрид симулятора с деструктивной автономией и детективной визуальной новеллы с SMS-перепиской во вселенной Харри Холе.

## Состав контента v1.0
- **6 встроенных детективных дел** в `app/src/main/assets/content/cases/`:
  1. `case_01_frost_line.json` — «Линия инея»
  2. `case_02_nordmarka_snow.json` — «Следы на Нордмарке»
  3. `case_03_schroder_glass.json` — «Битое стекло в „Шрёдере“»
  4. `case_04_white_ward.json` — «Белая палата»
  5. `case_05_ice_rink_shadow.json` — «Тень у „Йордал Амфи“»
  6. `case_06_akerselva_echo.json` — «Эхо Акерсельвы»
- **Полный пул бытовых микросцен, кризисов запоя и этапов рехаба** (`assets/content/daily_events.json`).
- **Расширенный пул повседневных SMS** от Иваны, Филиппа и Эллен (`assets/content/messages_pool.json`).
- **Бесконечное расширение без пересборки APK:** импорт собственных `.json` (дел, паков событий, паков SMS) через системный файловый менеджер с валидацией и копированием в `filesDir/custom_content/`, плюс экспорт/импорт файла сохранения `gamestate.json`.

## Сборка APK через GitHub Actions
Workflow `.github/workflows/build.yml` собирает `app-debug.apk` автоматически на `push` и через `workflow_dispatch` без бинарного `gradle-wrapper.jar`.

## Постоянный `debug.keystore` (чтобы обновления APK не стирали сохранения)
Выполните один раз локально и положите `app/debug.keystore` в репозиторий **или** закодируйте его в base64 и добавьте в GitHub Secrets как `KEYSTORE_BASE64`:

```bash
keytool -genkeypair -v -keystore app/debug.keystore -storepass sofiesgate5 -alias sofiesgate5 -keypass sofiesgate5 -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=SofiesGate5, OU=Oslo, O=Noir, L=Oslo, C=NO"
```

## Добавление графических ассетов
Загрузите 17 фонов (`.webp`, `1080×1920`) и 15 спрайтов (`.png` с альфа-каналом, `900×1200`) в папку `app/src/main/res/drawable-nodpi/`.
В ресурсах нет конфликтующих XML-заглушек — `AssetResolver` подхватит файлы автоматически по имени.

### Замена Adaptive Icon (опционально)
По умолчанию используется векторная иконка сигареты (`res/drawable/ic_launcher_foreground.xml` + `res/mipmap-anydpi-v26/ic_launcher*.xml`).
Если вы хотите заменить передний слой на растровый `ic_launcher_foreground.png`, предварительно удалите `res/drawable/ic_launcher_foreground.xml`.

## Скрытая Debug-панель
Вкладка «Журнал» → прокрутите вниз и сделайте **5 быстрых тапов** по строке версии `Sofies gate 5 • v1.0.0`.
