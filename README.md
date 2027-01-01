<div align="center">

<img src="docs/assets/logo.svg" width="76" alt="">

# Turk Cinema

**Турецкие сериалы на Android TV, приставке и планшете**

Русский · [English](README.en.md)

[![Android TV APK](https://github.com/IvanShift/TurkCinema/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/IvanShift/TurkCinema/actions/workflows/android.yml)
[![Документация](https://github.com/IvanShift/TurkCinema/actions/workflows/pages.yml/badge.svg?branch=main)](https://ivanshift.github.io/TurkCinema/ru/)
[![Версия](https://img.shields.io/github/v/release/IvanShift/TurkCinema?color=087962)](https://github.com/IvanShift/TurkCinema/releases/latest)
![Android 9+](https://img.shields.io/badge/Android-9%2B-087962)

**[Скачать APK](https://github.com/IvanShift/TurkCinema/releases/latest)** · **[Руководство](https://ivanshift.github.io/TurkCinema/ru/)** · [Управление](https://ivanshift.github.io/TurkCinema/ru/controls/) · [Помощь](https://ivanshift.github.io/TurkCinema/ru/troubleshooting/)

</div>

Turk Cinema объединяет **TurokTV, RuTurkSerial, TurSerial и TurkishTV** в одном каталоге. Ищите сериал сразу на четырёх сайтах, выбирайте озвучку и качество, когда они доступны, и возвращайтесь к последней серии с пульта. Интерфейс доступен на русском и английском языках.

![Главная страница Turk Cinema на Android TV](docs/assets/ru-home.png)

## Установка

1. Откройте [последний релиз](https://github.com/IvanShift/TurkCinema/releases/latest) и в разделе **Assets** скачайте файл `TurkCinema-<версия>.apk`.
2. На устройстве с Android 9 или новее откройте APK и подтвердите установку. Если Android попросит разрешение, предоставьте его приложению, из которого открыли файл.
3. Запустите Turk Cinema. Стрелки перемещают фокус, **OK** открывает карточку, **Назад** возвращает к каталогу. На сенсорном экране нажимайте на элементы пальцем.

Обновления можно устанавливать из приложения. Для сохранения истории и избранного оставьте прежнюю версию установленной. [Подробнее об обновлении](https://ivanshift.github.io/TurkCinema/ru/updates/).

## Что умеет приложение

| Возможность | Как использовать |
| --- | --- |
| [Поиск и каталог](https://ivanshift.github.io/TurkCinema/ru/search/) | Поиск по названию, фильтры по году, жанру и сайту. У совпадающих сериалов один постер с количеством сайтов. |
| [Избранное](https://ivanshift.github.io/TurkCinema/ru/favorites/) | Сердечко сохраняет сериал сразу со всех найденных сайтов, новые совпадения добавляются сами. Есть категории, сортировка и отметки о новых сериях. |
| [Продолжить просмотр](https://ivanshift.github.io/TurkCinema/ru/history/) | Крупные карточки с оставшимся временем возвращают к позиции или открывают следующую серию. Удерживайте OK для дополнительных действий. |
| [Плееры](https://ivanshift.github.io/TurkCinema/ru/players/) | Media3, встроенный WebView и совместимые внешние приложения. Доступность качества, перемотки и автоперехода зависит от потока и плеера. |
| [Пропуск заставки](https://ivanshift.github.io/TurkCinema/ru/intro/) | Отметьте конец заставки в Media3. В следующих сериях можно пропускать её по кнопке или автоматически. |
| [Упрощённый режим](https://ivanshift.github.io/TurkCinema/ru/home/) | Увеличенный текст, контрастное выделение и главные настройки в первом разделе. |
| [Производительность](https://ivanshift.github.io/TurkCinema/ru/home/) | Автоматический выбор режима по памяти устройства или ручное переключение между стандартным и облегчённым каталогом. Качество видео сохраняется. |
| [Новые серии](https://ivanshift.github.io/TurkCinema/ru/alerts/) | Приложение считает, сколько серий вышло у сериалов из избранного. Если включить уведомления, новые серии появятся и на главном экране Android TV, в ряду «Смотреть далее». |

| Карточка сериала | Выбор сайтов в избранном |
| --- | --- |
| ![Серии](docs/assets/ru-episodes.jpg) | ![Сайты](docs/assets/ru-favorites.jpg) |

## Данные и поддержка

История, настройки и избранное хранятся на устройстве. Для переноса есть [резервная копия](https://ivanshift.github.io/TurkCinema/ru/backup/). Приложение обращается к сторонним сайтам, не хранит у себя видео и не связано с владельцами источников. Используйте контент, доступ к которому вам разрешён.

Если серия не открывается, проверьте **Настройки → Сайты и сеть → Диагностика**. В [сообщении об ошибке](https://github.com/IvanShift/TurkCinema/issues/new) укажите версию приложения, модель устройства, Android, источник, сериал, сезон, серию и шаги воспроизведения. Не прикладывайте резервные копии или личные данные.

## Разработка

Для сборки нужны JDK 17 и Android SDK 37. В корне проекта выполните `./gradlew assembleDebug` или `.\gradlew.bat assembleDebug` в PowerShell.

[Сборка и архитектура](https://ivanshift.github.io/TurkCinema/ru/development/) · [Добавление сайта](https://ivanshift.github.io/TurkCinema/ru/sources/) · [История релизов](https://github.com/IvanShift/TurkCinema/releases) · [Руководство в репозитории](docs/GUIDE.ru.md)
