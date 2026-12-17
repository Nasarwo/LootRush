# LootRush

---

## English

A Minecraft mini-game where players compete to be the first to obtain a random item. LootRush is ready for Paper servers and NeoForge or Fabric modded servers.
Current release line targets Minecraft 26.3 across all three platforms.

### Main Features

- **Random Item** - the system automatically selects an item from the pool of available items
- **Item Vote** - before the round, players pick the target from 3 random items in a chest menu
- **Role System** - support for player and spectator roles
- **Lives System** - each player has 5 lives, loses one life upon death
- **Random Teleportations** - players randomly swap positions every 5 minutes
- **Safe Teleportation** - automatic search for safe locations for players
- **Damage Protection** - players receive invincibility for 25 seconds after teleportation
- **Multi-language Support** - available in English, Russian, and Ukrainian

### Installation

Download the LootRush JAR for your platform from Modrinth, CurseForge, or the project releases.

- **Paper**: run Paper 26.3, then place the plugin JAR in the server's `plugins` folder.
- **NeoForge**: install NeoForge 26.3.0.119, then place the NeoForge JAR in the instance or server's `mods` folder.
- **Fabric**: install Fabric Loader 0.20.1 and Fabric API 0.169.4+26.3, then place the Fabric JAR in the instance or server's `mods` folder.

Restart the server or game after installation.

### Paper Configuration

The plugin generates a `config.yml` file in the `plugins/LootRush` folder.
You can configure the list of banned items that will not be selected as targets.

```yaml
# Configuration for LootRush
# banned-items: List of items that should not appear in the game.
# You can use exact item names (e.g. BEDROCK) or regex patterns starting with "REGEX:"

# swap-interval-seconds: Interval between player substitutions in seconds (default 300 seconds = 5 minutes)
swap-interval-seconds: 300

# scatter-min-coord: Min coord for teleportation (default 10000)
scatter-min-coord: 10000

# scatter-max-coord: Max coord for teleportation (default 100000)
scatter-max-coord: 100000

# vote-enabled: Players vote for the target in a chest menu before the round (default true).
# false - the target is picked at random, as before.
vote-enabled: true

# vote-seconds: Vote duration in seconds, 5-300 (default 30). Ends early once everyone has voted.
vote-seconds: 30

# vote-options: Number of random items to offer, 2-5 (default 3)
vote-options: 3

banned-items:
  - BEDROCK
  - BARRIER
  - REGEX:.*_SPAWN_EGG
  # ... and others
```

Upgrading from 1.6: an existing `config.yml` is not overwritten. To keep the 26.3 explorer maps out of the item pool, add `REGEX:^(?!FILLED_).*_MAP$` to `banned-items` or run `/lootrush banlist add REGEX:^(?!FILLED_).*_MAP$`.

### Mod Configuration (NeoForge)

The mod uses the standard NeoForge config file: `config/lootrush-common.toml`. Edit it while the game is stopped, then restart to apply changes. Changes made with `/lootrush banlist` are saved immediately.

Example:

```toml
swap-interval-seconds = 300
scatter-min-coord = 10000
scatter-max-coord = 100000
vote-enabled = true
vote-seconds = 30
vote-options = 3

banned-items = [
  "minecraft:bedrock",
  "minecraft:barrier",
  "REGEX:.*_spawn_egg"
]
```

### Mod Configuration (Fabric)

Fabric generates `config/lootrush.json` with the same options and banned-item list. Edit it while the game is stopped, then restart to apply changes. Changes made with `/lootrush banlist` are saved immediately:

```json
{
  "swap-interval-seconds": 300,
  "scatter-min-coord": 10000,
  "scatter-max-coord": 100000,
  "vote-enabled": true,
  "vote-seconds": 30,
  "vote-options": 3,
  "banned-items": ["minecraft:bedrock", "minecraft:barrier", "REGEX:.*_spawn_egg"]
}
```

Upgrading the mods from 1.6: existing `lootrush-common.toml` and `lootrush.json` files are kept as they are. To keep the 26.3 explorer maps out of the item pool, add `REGEX:^minecraft:(?!filled_).*_map$` to `banned-items` or run `/lootrush banlist add REGEX:^minecraft:(?!filled_).*_map$`.

### Requirements

- **Minecraft**: 26.3
- **Server**: Paper 26.3 (for plugin mode)
- **Mod loaders**: NeoForge 26.3.0.119, Fabric Loader 0.20.1 and Fabric API 0.169.4+26.3
- **Java**: 25 or higher

### Commands

#### `/lootrush` (or `/lr`)

Main command for managing the mini-game.

`start`, `stop`, `status`, `skip`, `role`, `lang`, `debug`, and `banlist` are available on Paper, NeoForge, and Fabric. Ban-list changes made through commands are saved immediately.

##### Subcommands:

- `/lootrush start` - starts a new game

    - Teleports all players with the "player" role to random locations
    - Selects the target item by a player vote (see below)
    - Starts a 10-second countdown

- `/lootrush stop` - stops the current game

    - Clears all game data
    - Returns players to spawn
    - Clears inventories

- `/lootrush status` - shows the current game status

    - Shows current state (IDLE, COUNTDOWN, ACTIVE)
    - Shows the current target item

- `/lootrush skip` - skips the current item (only during active game)

    - Selects a new random item

- `/lootrush role <player|spectator> [player|selector]` - changes a player's role
    - `player` - player participates in the mini-game
    - `spectator` - player watches the game
    - If role is not specified, the command applies to the executor (players only)
    - Supports Minecraft selectors (@a, @p, @r, @s, @e[type=player])

- `/lootrush lang <en|ru|ua>` - changes language
    - `en` - English
    - `ru` - Russian
    - `ua` - Ukrainian

- `/lootrush debug` - toggles debug mode
    - Enables extra logs for chunk loading and safe location search

- `/lootrush banlist` - shows the current banned-items list
- `/lootrush banlist add <item|REGEX:...>` - adds an item or pattern to the ban list and saves the config
- `/lootrush banlist remove <item|REGEX:...>` - removes an item or pattern from the ban list and saves the config
- `/lootrush vote [number]` - reopens the item vote menu, or votes for option `number` (available to all players)

##### Permissions

- Paper: `lootrush.admin` permission for all commands except `vote` (default: operators only); `/lootrush vote` is available to every player
- NeoForge and Fabric: Minecraft Game Master command level for all commands except `vote`; `/lootrush vote` is available to every player

### Usage

#### Quick Start

1. Set player roles:

   ```
   /lootrush role player @a
   ```

2. Start the game:

   ```
   /lootrush start
   ```

3. Players will be teleported to random locations and the countdown will begin

4. The first player to obtain the target item wins!

#### Usage Examples

**Set spectator role for a specific player:**

```
/lootrush role spectator howegf
```

**Set player role for everyone:**

```
/lootrush role player @a
```

**Change language:**

```
/lootrush lang [en/ru/ua]
```

**Stop the game:**

```
/lootrush stop
```

### Game Mechanics

#### Lives System

- Each player starts with 5 lives
- Upon death, a player loses one life
- When lives run out, the player is automatically converted to a spectator
- Lives are displayed in the scoreboard

#### Random Teleportations

- Teleportation happens at the swap interval
- The target item bossbar shows progress to the next swap
- After teleportation, players receive invincibility for 25 seconds

#### Item Vote

- After `/lootrush start` every participant gets a chest menu with 3 random items from the pool (`vote-options`); click an item to vote. The same options are also posted in chat as clickable links
- Players stay at spawn while voting; safe locations and chunks are prepared at the same time, so nobody sees their biome before the target is chosen
- Each item shows its current vote count, your choice glows, and the clock at the bottom counts down the time left; a vote can be changed until the end, `/lootrush vote` reopens the menu
- The vote ends after `vote-seconds` or as soon as every participant has voted. The item with the most votes wins; ties (and no votes at all) are settled randomly among the leaders
- `/lootrush skip` during the round picks a new random item without a new vote
- Set `vote-enabled: false` to go back to a fully random target

#### Item Selection

The plugin automatically filters items, excluding:

- Items that cannot be obtained in survival mode
- Technical blocks (command blocks, barriers, etc.)
- Items configured in `config.yml`

### Known Limitations

- Teleportation may take some time with a large number of players due to chunk loading
- Chunk loading speed depends on the host disk
- The game works only in the overworld (not in Nether/End)
- Legacy `1.21.x`, `26.1.x`, `26.2` support is best-effort and maintained via legacy branch/tag snapshots (Minecraft 26.2: tag `1.6`)
- Primary supported line is Minecraft 26.3

### Build Matrix

This repository contains three independent Gradle targets:

- **Paper plugin (root project)**: `./gradlew build`
- **NeoForge mod**: `cd mod/neoforge && ./gradlew build`
- **Fabric mod**: `cd mod/fabric && ./gradlew build`

CI is configured in root `.github/workflows/build.yml` and builds all three targets.

### License

MIT License

### Author

## **Nasarwo (DaGGeR)**

For questions and suggestions, please create an issue in the project repository.

---

## Русский

Мини-игра Minecraft, где игроки соревнуются, кто первым добудет случайный предмет. LootRush готов для Paper-серверов и модов NeoForge и Fabric.
Текущая основная линия релиза поддерживает Minecraft 26.3 на всех трёх платформах.

### Основные функции

- **Случайный предмет** - система автоматически выбирает предмет из пула доступных предметов
- **Голосование за предмет** - перед раундом игроки выбирают цель из 3 случайных предметов в меню-сундуке
- **Система ролей** - поддержка ролей игрока и наблюдателя
- **Система жизней** - каждый игрок имеет 5 жизней, после смерти теряет одну жизнь
- **Случайные телепортации** - игроки случайно меняются местами каждые 5 минут
- **Безопасная телепортация** - автоматический поиск безопасных локаций для игроков
- **Защита от урона** - игроки получают неуязвимость на 25 секунд после телепортации
- **Мультиязычность** - поддержка русского, английского и украинского языков

### Установка

Скачайте JAR LootRush для вашей платформы из Modrinth, CurseForge или релизов проекта.

- **Paper**: запустите Paper 26.3 и поместите JAR плагина в папку `plugins` сервера.
- **NeoForge**: установите NeoForge 26.3.0.119 и поместите JAR NeoForge в папку `mods` сборки или сервера.
- **Fabric**: установите Fabric Loader 0.20.1 и Fabric API 0.169.4+26.3, затем поместите JAR Fabric в папку `mods` сборки или сервера.

После установки перезапустите сервер или игру.

### Конфигурация Paper

Плагин создает файл `config.yml` в папке `plugins/LootRush`.
Вы можете настроить список запрещенных предметов, которые не будут выбираться в качестве цели.

```yaml
# Конфигурация LootRush
# banned-items: Список предметов, которые не должны появляться в игре.
# Можно использовать точные названия (например, BEDROCK) или регулярные выражения, начинающиеся с "REGEX:"

# swap-interval-seconds: Интервал между сменами мест в секундах (по умолчанию 300 секунд = 5 минут)
swap-interval-seconds: 300

# scatter-min-coord: Минимальная координата для телепортации (по умолчанию 10000)
scatter-min-coord: 10000

# scatter-max-coord: Максимальная координата для телепортации (по умолчанию 100000)
scatter-max-coord: 100000

# vote-enabled: Перед раундом участники голосуют за цель в меню-сундуке (по умолчанию true).
# false — цель выбирается случайно, как раньше.
vote-enabled: true

# vote-seconds: Длительность голосования в секундах, 5–300 (по умолчанию 30). Заканчивается раньше, если проголосовали все.
vote-seconds: 30

# vote-options: Сколько случайных предметов предлагать, 2–5 (по умолчанию 3)
vote-options: 3

banned-items:
  - BEDROCK
  - BARRIER
  - REGEX:.*_SPAWN_EGG
  # ... и другие
```

Обновление с 1.6: существующий `config.yml` не перезаписывается. Чтобы карты исследователя из 26.3 не попадали в пул предметов, добавьте `REGEX:^(?!FILLED_).*_MAP$` в `banned-items` или выполните `/lootrush banlist add REGEX:^(?!FILLED_).*_MAP$`.

### Конфигурация мода (NeoForge)

Мод использует стандартный конфиг NeoForge: `config/lootrush-common.toml`. Меняйте его при остановленной игре, затем перезапустите её для применения изменений. Изменения через `/lootrush banlist` сохраняются сразу.

Пример:

```toml
swap-interval-seconds = 300
scatter-min-coord = 10000
scatter-max-coord = 100000
vote-enabled = true
vote-seconds = 30
vote-options = 3

banned-items = [
  "minecraft:bedrock",
  "minecraft:barrier",
  "REGEX:.*_spawn_egg"
]
```

### Конфигурация мода (Fabric)

Fabric создаёт `config/lootrush.json` с теми же параметрами и списком запрещённых предметов. Меняйте файл при остановленной игре, затем перезапустите её. Изменения через `/lootrush banlist` сохраняются сразу:

```json
{
  "swap-interval-seconds": 300,
  "scatter-min-coord": 10000,
  "scatter-max-coord": 100000,
  "vote-enabled": true,
  "vote-seconds": 30,
  "vote-options": 3,
  "banned-items": ["minecraft:bedrock", "minecraft:barrier", "REGEX:.*_spawn_egg"]
}
```

Обновление модов с 1.6: существующие `lootrush-common.toml` и `lootrush.json` сохраняются как есть. Чтобы карты исследователя из 26.3 не попадали в пул предметов, добавьте `REGEX:^minecraft:(?!filled_).*_map$` в `banned-items` или выполните `/lootrush banlist add REGEX:^minecraft:(?!filled_).*_map$`.

### Требования

- **Minecraft**: 26.3
- **Сервер**: Paper 26.3
- **Мод-лоадеры**: NeoForge 26.3.0.119, Fabric Loader 0.20.1 и Fabric API 0.169.4+26.3
- **Java**: 25+

### Команды

#### `/lootrush` (или `/lr`)

Основная команда для управления мини-игрой.

`start`, `stop`, `status`, `skip`, `role`, `lang`, `debug` и `banlist` доступны в Paper, NeoForge и Fabric. Изменения banlist через команды сохраняются сразу.

##### Подкоманды:

- `/lootrush start` - запускает новую игру

    - Телепортирует всех игроков с ролью "player" на случайные локации
    - Выбирает цель голосованием игроков (см. ниже)
    - Начинает отсчёт 10 секунд

- `/lootrush stop` - останавливает текущую игру

    - Очищает все данные игры
    - Возвращает игроков на спавн
    - Очищает инвентари

- `/lootrush status` - показывает текущий статус игры

    - Показывает текущее состояние (IDLE, COUNTDOWN, ACTIVE)
    - Показывает текущий искомый предмет

- `/lootrush skip` - пропускает текущий предмет (только во время активной игры)

    - Выбирает новый случайный предмет

- `/lootrush role <player|spectator> [игрок|селектор]` - изменяет роль игрока
    - `player` - игрок участвует в мини-игре
    - `spectator` - игрок наблюдает за игрой
    - Если роль не указана, команда применяется к исполнителю (только для игроков)
    - Поддерживает селекторы Minecraft (@a, @p, @r, @s, @e[type=player])

- `/lootrush lang <ru|en|ua>` - изменяет язык
    - `ru` - Русский
    - `en` - Английский
    - `ua` - Украинский

- `/lootrush debug` - переключает режим отладки
    - Включает дополнительные логи для загрузки чанков и поиска безопасных локаций

- `/lootrush banlist` - показывает текущий список запрещённых предметов
- `/lootrush banlist add <item|REGEX:...>` - добавляет предмет или шаблон в banlist и сохраняет конфиг
- `/lootrush banlist remove <item|REGEX:...>` - удаляет предмет или шаблон из banlist и сохраняет конфиг
- `/lootrush vote [номер]` - снова открывает меню голосования или голосует за вариант `номер` (доступна всем игрокам)

##### Разрешения

- Paper: разрешение `lootrush.admin` для всех команд, кроме `vote` (по умолчанию только для операторов); `/lootrush vote` доступна всем игрокам
- NeoForge и Fabric: уровень прав Minecraft Game Master для всех команд, кроме `vote`; `/lootrush vote` доступна всем игрокам

### Использование

#### Быстрый старт

1. Установите роли игрокам:

   ```
   /lootrush role player @a
   ```

2. Запустите игру:

   ```
   /lootrush start
   ```

3. Игроки будут телепортированы на случайные локации, и начнётся отсчёт

4. Первый игрок, который добудет искомый предмет, побеждает!

#### Примеры использования

**Установить роль наблюдателя для конкретного игрока:**

```
/lootrush role spectator howegf
```

**Установить роль игрока для всех:**

```
/lootrush role player @a
```

**Сменить язык:**

```
/lootrush lang [en/ru/ua]
```

**Остановить игру:**

```
/lootrush stop
```

### Механика игры

#### Система жизней

- Каждый игрок начинает с 5 жизнями
- При смерти игрок теряет одну жизнь
- Когда жизни заканчиваются, игрок автоматически переводится в наблюдатели
- Жизни отображаются в scoreboard

#### Случайные телепортации

- Телепортация происходит через интервал свапа
- Боссбар цели отсчитывает время до следующего свапа
- После телепортации игроки получают неуязвимость на 25 секунд

#### Голосование за предмет

- После `/lootrush start` каждому участнику открывается меню-сундук с 3 случайными предметами из пула (`vote-options`); чтобы проголосовать, нажмите на предмет. Те же варианты дублируются в чат кликабельными ссылками
- Во время голосования игроки остаются на спавне, а безопасные точки и чанки готовятся параллельно — никто не видит свой биом до выбора цели
- На каждом предмете видно число голосов, ваш выбор подсвечивается, а часы внизу показывают оставшееся время; голос можно менять до конца, `/lootrush vote` снова открывает меню
- Голосование заканчивается через `vote-seconds` или сразу, как только проголосовали все участники. Побеждает предмет с наибольшим числом голосов; при ничьей (и если никто не проголосовал) победитель выбирается случайно среди лидеров
- `/lootrush skip` во время раунда выбирает новый случайный предмет без повторного голосования
- `vote-enabled: false` возвращает полностью случайный выбор цели

#### Выбор предметов

Плагин автоматически фильтрует предметы, исключая:

- Предметы, которые невозможно получить в выживании
- Технические блоки (командные блоки, барьеры и т.д.)
- Предметы, настроенные в `config.yml`

### Известные ограничения

- Телепортация может занять некоторое время при большом количестве игроков из-за загрузки чанков
- Скорость загрузки чанков зависит от диска хоста
- Игра работает только в обычном мире (не в Nether/End)
- Линии Minecraft `1.21.x`, `26.1.x`, `26.2` поддерживаются в режиме best-effort через legacy ветки/теги (Minecraft 26.2: тег `1.6`)
- Основная поддерживаемая линия — Minecraft `26.3`

### Матрица сборок

Этот репозиторий содержит три независимые Gradle-цели:

- **Плагин Paper (корень проекта)**: `./gradlew build`
- **Мод NeoForge**: `cd mod/neoforge && ./gradlew build`
- **Мод Fabric**: `cd mod/fabric && ./gradlew build`

CI в `.github/workflows/build.yml` собирает все три цели.

### Лицензия

MIT License

### Автор

## **Nasarwo (DaGGeR)**

Для вопросов и предложений создайте issue в репозитории проекта.

---
