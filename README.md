# Sofies gate 5 (v1.3.0)

Оффлайн Android-игра (Kotlin / Jetpack Compose / Jetpack Glance) — гибрид симулятора с деструктивной автономией и детективной визуальной новеллы с SMS-перепиской во вселенной Харри Холе.

## Новое в v1.3.0
- **Отдельное окно «Настройки»** (открывается кнопкой `Настройки ⚙` на вкладке «Журнал»): переключатели интерфейса, режим **«Скрыть встроенные ивенты / SMS / мысли (только кастомные)»**, JSON-редактор ивентов, импорт JSON-паков, менеджер мыслей Харри, экспорт/импорт сохранений и скрытая Debug-панель (5 тапов по версии).
- **Разветвлённые ивенты с концовками `VICTORY` / `PARTIAL` / `DEFEAT`:** все особые события (сны, конфликты с Иваной и Филиппом, стычки с Томом Воллером, вылазки) и недельные бытовые проблемы переработаны в многошаговые ветки с проверками и разными исходами (вплоть до полного проигрыша и срыва).
- **Еженедельные бытовые проблемы (`WEEKLY_DOMESTIC`):** 4 встроенных разветвлённых бытовых кризиса (1 раз в календарную неделю) + поддержка подгрузки своих бытовых проблем в `.json` (массив `weeklyDomesticEvents` или `specialEvents` с `"kind": "WEEKLY_DOMESTIC"`).
- **Убрана нестабильная загрузка фонов/спрайтов в рантайме:** вся графика надёжно подхватывается `AssetResolver` из `app/src/main/res/drawable-nodpi/`.

## Сборка APK через GitHub Actions
Workflow `.github/workflows/build.yml` собирает `app-debug.apk` автоматически на `push` и через `workflow_dispatch` без бинарного `gradle-wrapper.jar`.

## Постоянный `debug.keystore`
```bash
keytool -genkeypair -v -keystore app/debug.keystore -storepass sofiesgate5 -alias sofiesgate5 -keypass sofiesgate5 -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=SofiesGate5, OU=Oslo, O=Noir, L=Oslo, C=NO"
```

## Графические ассеты
Кладите 17 фонов (`.webp`) и 15 спрайтов (`.png`) в `app/src/main/res/drawable-nodpi/` (строчные латинские имена, цифры и `_`, без дефисов).
