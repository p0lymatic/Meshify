<div align="center">

<h1><img src="docs/readme/meshify.svg" alt="Meshify" width="100%"></h1>

**Клиент MeshCore для Android**

[![Скачать APK](https://img.shields.io/badge/Скачать_APK-A2E3CA?style=for-the-badge&logo=android&logoColor=101D32)](https://github.com/p0lymatic/Meshify/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/p0lymatic/Meshify/android-ci.yml?branch=main&style=for-the-badge&label=Android%20CI&logo=githubactions&logoColor=white)](https://github.com/p0lymatic/Meshify/actions/workflows/android-ci.yml)
[![Лицензия MIT](https://img.shields.io/badge/Лицензия-MIT-D4E3FF?style=for-the-badge)](LICENSE)

Android 9+ · Kotlin · Jetpack Compose · Material 3 Expressive

</div>

Телефон в кармане, нода в рюкзаке. Вы пишете сообщение в Meshify, телефон передаёт его ноде по Bluetooth, а дальше оно идёт по радио. Для переписки в сети MeshCore мобильный интернет не нужен.

В Meshify можно договориться о встрече в общем канале, написать другу в личку и посмотреть, через какие ретрансляторы дошло сообщение.

<p align="center">
  <img src="docs/readme/direct.png" width="32%" alt="Личная переписка с Андреем и стикеры">
  <img src="docs/readme/map.png" width="32%" alt="Карта с группами нод и маршрутами через ретрансляторы">
  <img src="docs/readme/channel.png" width="32%" alt="Разговор в канале «У маяка»">
</p>

## 📡 Первое подключение

Понадобятся телефон с Android 9 или новее и нода с прошивкой **MeshCore Companion BLE**.

1. Скачайте APK из [последнего релиза](https://github.com/p0lymatic/Meshify/releases/latest) и установите его. Пока проект в разработке, публикуются отладочные сборки.
2. Включите Bluetooth, откройте Meshify и нажмите **«Начать настройку»**. Разрешите приложению искать устройства поблизости.
3. Выберите свою ноду. Если она ещё не настроена, задайте имя и выберите радиопрофиль местной сети.
4. Откройте **«Каналы»**. Для начала подойдёт Public, если он уже есть на ноде. Присоединиться к другому каналу можно по QR-коду.

## 💬 Что видно в эфире

**Чаты и каналы.** Рядом с сообщением видны время и статус отправки. Нажмите на него, чтобы посмотреть маршрут, качество сигнала и время подтверждения, если нода передала эти данные.

**Стикеры.** По радио уходит короткий текстовый код с подписью. Meshify на телефоне собеседника находит по нему картинку во встроенном наборе. Как это устроено, описано в [руководстве по медианаборам](MEDIA_PACKS.md).

**Карта.** Близкие ноды собираются в группы. Нажмите на число, чтобы приблизить район. Если координаты совпадают, откроется список. В карточке ноды можно проверить, мешает ли рельеф прямой связи. Для загрузки новых участков карты и данных о высотах нужен интернет.

<p align="center">
  <img src="docs/readme/chats.png" width="32%" alt="Список чатов с последними сообщениями и непрочитанными ответами">
  <img src="docs/readme/stickers.png" width="32%" alt="Выбор стикера из встроенного набора">
  <img src="docs/readme/contacts.png" width="32%" alt="Подключённая нода и поиск контактов по имени или ключу">
</p>

<p align="center"><sub>Снимки сделаны на телефоне. Имена, сообщения и расположение нод вымышлены.<br>Карта © <a href="https://www.openstreetmap.org/copyright">участники OpenStreetMap</a>.</sub></p>

## 🔌 Прошивка ноды

Откройте **Настройки → Обслуживание → Прошивка ноды**. Если Bluetooth ещё не настроен, флешер доступен по значку микросхемы на экране подключения.

| Плата | Как прошить |
| --- | --- |
| **ESP32** | Подключите плату по USB-OTG, выберите устройство и образ для своей модели. Для обычного обновления оставьте полную перепрошивку выключенной. |
| **nRF52840 и nRF52833 с загрузчиком UF2** | Выберите образ из каталога или локальный файл `.uf2`. Переведите плату в режим UF2 и укажите корень USB-диска с файлом `INFO_UF2.TXT`. |

> [!WARNING]
> Сверьте модель и ревизию платы с именем образа. Перед полной перепрошивкой ESP32 сохраните ключи, контакты и настройки. Очистка памяти удалит их.

## 🛠️ Сборка из исходников

Понадобятся JDK 17 или 21 и Android SDK Platform 37. Укажите путь к SDK в `ANDROID_HOME` или в `local.properties`.

```bash
git clone https://github.com/p0lymatic/Meshify.git
cd Meshify
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Готовый APK лежит в `app/build/outputs/apk/debug/app-debug.apk`. В Windows используйте `gradlew.bat`.

[История изменений](CHANGELOG.md) · [Сообщить об ошибке](https://github.com/p0lymatic/Meshify/issues) · [Лицензия MIT](LICENSE)

## 💛 Спасибо

Спасибо автору [MeshCore Open Advanced](https://github.com/HDDen/meshcore-open) за идеи для Meshify и реализацию подтверждения доставки сообщений в каналах.
