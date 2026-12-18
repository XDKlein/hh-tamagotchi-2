# Sofies gate 5

Оффлайн Android-игра (Kotlin / Jetpack Compose / Jetpack Glance) в сеттинге скандинавского нуара.

## Сборка APK через GitHub Actions
Workflow `.github/workflows/build.yml` собирает `app-debug.apk` автоматически на `push` и через `workflow_dispatch` без бинарного `gradle-wrapper.jar`.

## Постоянный `debug.keystore` (чтобы обновления APK не стирали сохранения)
Выполните один раз локально и положите `app/debug.keystore` в репозиторий **или** закодируйте его в base64 и добавьте в GitHub Secrets как `KEYSTORE_BASE64`:

```bash
keytool -genkeypair -v -keystore app/debug.keystore -storepass sofiesgate5 -alias sofiesgate5 -keypass sofiesgate5 -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=SofiesGate5, OU=Oslo, O=Noir, L=Oslo, C=NO"
```

## Добавление графических ассетов
Загрузите `.webp` фоны и `.png` спрайты с прозрачным фоном в папку `app/src/main/res/drawable-nodpi/`.
В ресурсах нет конфликтующих XML-заглушек — `AssetResolver` подхватит файлы автоматически по имени.

### Замена Adaptive Icon (опционально)
По умолчанию используется векторная иконка сигареты (`res/drawable/ic_launcher_foreground.xml` + `res/mipmap-anydpi-v26/ic_launcher*.xml`).
Если вы хотите заменить передний слой на растровый `ic_launcher_foreground.png`, предварительно удалите `res/drawable/ic_launcher_foreground.xml`.
