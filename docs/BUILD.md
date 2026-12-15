# Сборка и проверка

Проект использует Java, Android SDK и OpenGL ES 2.0. Сборка выполняется без Gradle. Все ресурсы приложения находятся в репозитории.

## Сборка APK на Windows

Потребуются JDK 17 с командами `java`, `javac`, `jar` и `keytool` в PATH, Android SDK Platform 35, Android SDK Build Tools 34.0.0 и PowerShell.

```powershell
git clone https://github.com/alenindevs13/cinemaMaker.git
Set-Location cinemaMaker
.\build.ps1
```

Скрипт ищет SDK в `ANDROID_HOME`, затем в стандартном каталоге пользователя. Чтобы указать другой путь, выполните

```powershell
.\build.ps1 -Sdk 'D:\Android\Sdk' -ToolsVersion '34.0.0'
```

Скрипт упакует ресурсы через AAPT2, скомпилирует Java и DEX, выполнит zipalign и проверит подпись и манифест. APK появится в корне проекта.

При первой сборке генерируется локальный тестовый ключ `build/cinema-test.p12`. Он исключён из Git. Локально собранный APK с другим сертификатом нельзя установить поверх опубликованной сборки. Сохраните собственный ключ для будущих обновлений. Ключ и пароль тестовой сборки не предназначены для производственного выпуска.

## Проверки

Выполните из корня проекта после сборки. Для теста времени шлейфа достаточно JDK.

```powershell
javac -encoding UTF-8 -d build src/ru/cinemamaker/studio/TrailHistory.java tests/TrailHistoryTest.java
java -cp build ru.cinemamaker.studio.TrailHistoryTest
```

Тест проверяет выбор кадров с частотами 24, 25, 30, 50, 60, 90 и 120 кадров/с, заполнение буфера и очистку после перемотки.

Для графических проверок нужны Python 3, FFmpeg в PATH и библиотеки SwiftShader из Android Emulator для Windows. Тест раскладки использует шрифт Roboto из Android Studio. При нестандартном пути к Android Studio поправьте расположение шрифта в `tests/ScreenTest.java`. Укажите путь к SDK через `ANDROID_HOME`, если он установлен в другом месте.

```powershell
python tests/gltest.py
javac -encoding UTF-8 -d build src/ru/cinemamaker/studio/Face.java tests/ScreenTest.java
java "-Djava.awt.headless=true" -cp build ru.cinemamaker.studio.ScreenTest
```

Тесты проверяют компиляцию шейдеров OpenGL ES, все пять эффектов, нулевую силу, непрозрачность каждого силуэта, неподвижный фон и сохранность тёмного переднего плана. Проверка экрана охватывает 5 336 комбинаций размеров и пропорций. Превью в README получено настольной отрисовкой того же кода раскладки. Деморолик создан программой [Alpine.java](../tools/Alpine.java).

## Проверка на телефоне

- Открыть демонстрацию и переключить все пять эффектов. Сравнить с оригиналом и проверить силу 0%.
- Импортировать вертикальный и горизонтальный MP4, поставить на паузу и перемотать. Убедиться, что кадры до перемотки исчезли из шлейфа.
- Экспортировать ролик с AAC, проверить ориентацию, длительность и синхронность звука в галерее.
- Повторить с выключенным звуком. Отменить отдельный экспорт и проверить, что в галерее нет незавершённого файла.
