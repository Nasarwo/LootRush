package net.dagger.lootrush.service;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public class Messages {
    public static Component get(LanguageService.Language lang, MessageKey key, Object... args) {
        String message = getStringPrivate(lang, key, args);
        ChatFormatting color = getColor(key);
        return Component.literal(message).withStyle(color);
    }

    public static Component get(LanguageService.Language lang, MessageKey key, ChatFormatting color, Object... args) {
        String message = getStringPrivate(lang, key, args);
        return Component.literal(message).withStyle(color);
    }

    public static String getString(LanguageService.Language lang, MessageKey key, Object... args) {
        String template;
        switch (lang) {
            case EN:
                template = key.english;
                break;
            case UK:
                template = key.ukrainian;
                break;
            case RU:
            default:
                template = key.russian;
                break;
        }
        return String.format(template, args);
    }

    private static String getStringPrivate(LanguageService.Language lang, MessageKey key, Object... args) {
        return getString(lang, key, args);
    }

    private static ChatFormatting getColor(MessageKey key) {
        return key.defaultColor;
    }

    public enum MessageKey {
        USAGE("/lootrush <start|stop|status|role|skip|debug|lang|banlist|vote|relocate>", "/lootrush <start|stop|status|role|skip|debug|lang|banlist|vote|relocate>", "/lootrush <start|stop|status|role|skip|debug|lang|banlist|vote|relocate>", ChatFormatting.YELLOW),
        UNKNOWN_SUBCOMMAND("Неизвестная подкоманда. Используйте: start, stop, status, role, skip, debug, lang, banlist или vote.", "Unknown subcommand. Use: start, stop, status, role, skip, debug, lang, banlist or vote.", "Невідома підкоманда. Використовуйте: start, stop, status, role, skip, debug, lang, banlist або vote.", ChatFormatting.RED),
        GAME_ALREADY_RUNNING("Мини-игра уже запущена или идёт отсчёт.", "The minigame is already running or countdown is in progress.", "Міні-гру вже запущено або триває відлік.", ChatFormatting.RED),
        NO_PLAYERS("Нет игроков, участвующих в мини-игре. Используйте /lootrush role player.", "No players participating in the minigame. Use /lootrush role player.", "Немає гравців, які беруть участь у міні-грі. Використовуйте /lootrush role player.", ChatFormatting.RED),
        RANDOM_ITEM_HEADER("=== Случайный предмет ===", "=== Random Item ===", "=== Випадковий предмет ===", ChatFormatting.GOLD),
        NEED_TO_OBTAIN("Нужно первым добыть: ", "You need to obtain first: ", "Потрібно першим добути: ", ChatFormatting.YELLOW),
        PLAYERS_TELEPORTED("Игроки телепортированы. Отсчёт %d сек...", "Players teleported. Countdown %d sec...", "Гравців телепортовано. Відлік %d сек...", ChatFormatting.GRAY),
        GAME_ALREADY_STOPPED("Мини-игра и так остановлена.", "The minigame is already stopped.", "Міні-гру і так зупинено.", ChatFormatting.RED),
        GAME_STOPPED("Мини-игра остановлена администратором.", "The minigame was stopped by an administrator.", "Міні-гру зупинено адміністратором.", ChatFormatting.RED),
        GAME_NOT_ACTIVE("Игра не активна. Пропуск предмета возможен только во время активной игры.", "Game is not active. Skipping item is only possible during an active game.", "Гра не активна. Пропуск предмета можливий тільки під час активної гри.", ChatFormatting.RED),
        NO_CURRENT_ITEM("Нет текущего предмета для пропуска.", "No current item to skip.", "Немає поточного предмета для пропуску.", ChatFormatting.RED),
        ITEM_SKIPPED("Предмет пропущен администратором. ", "Item skipped by administrator. ", "Предмет пропущено адміністратором. ", ChatFormatting.YELLOW),
        NEW_ITEM("Новый предмет: ", "New item: ", "Новий предмет: ", ChatFormatting.GOLD),
        ITEM_CHANGED("Предмет изменён с ", "Item changed from ", "Предмет змінено з ", ChatFormatting.GREEN),
        ITEM_CHANGED_TO(" на ", " to ", " на ", ChatFormatting.GREEN),
        GAME_NOT_STARTED("Мини-игра не запущена.", "The minigame is not started.", "Міні-гру не запущено.", ChatFormatting.GREEN),
        COUNTDOWN_IN_PROGRESS("Идёт отсчёт. Цель: ", "Countdown in progress. Target: ", "Триває відлік. Ціль: ", ChatFormatting.YELLOW),
        GAME_ACTIVE("Игра активна! Цель: ", "Game active! Target: ", "Гра активна! Ціль: ", ChatFormatting.AQUA),
        NO_PERMISSION_ROLE("Недостаточно прав для изменения ролей.", "Insufficient permissions to change roles.", "Недостатньо прав для зміни ролей.", ChatFormatting.RED),
        ROLE_USAGE("Использование: /lootrush role <player|spectator> [ник|селектор]", "Usage: /lootrush role <player|spectator> [player|selector]", "Використання: /lootrush role <player|spectator> [нік|селектор]", ChatFormatting.YELLOW),
        UNKNOWN_ROLE("Неизвестная роль. Доступно: player, spectator.", "Unknown role. Available: player, spectator.", "Невідома роль. Доступно: player, spectator.", ChatFormatting.RED),
        SELECTOR_NO_PLAYERS("Селектор %s не нашёл игроков.", "Selector %s found no players.", "Селектор %s не знайшов гравців.", ChatFormatting.RED),
        INVALID_SELECTOR("Неверный селектор: %s", "Invalid selector: %s", "Невірний селектор: %s", ChatFormatting.RED),
        PLAYER_NOT_FOUND("Игрок %s не найден.", "Player %s not found.", "Гравця %s не знайдено.", ChatFormatting.RED),
        NEED_PLAYER_OR_SELECTOR("Нужно указать ник игрока или селектор.", "You need to specify a player name or selector.", "Потрібно вказати нік гравця або селектор.", ChatFormatting.YELLOW),
        ROLE_SET_BY_ADMIN("Администратор установил вам роль %s.", "An administrator set your role to %s.", "Адміністратор встановив вам роль %s.", ChatFormatting.AQUA),
        ROLE_SET_SINGLE("Установлена роль %s для %s.", "Role %s set for %s.", "Встановлено роль %s для %s.", ChatFormatting.GREEN),
        ROLE_SET_MULTIPLE("Установлена роль %s для %d игроков.", "Role %s set for %d players.", "Встановлено роль %s для %d гравців.", ChatFormatting.GREEN),
        LANG_USAGE("Использование: /lootrush lang <ru|en|ua>", "Usage: /lootrush lang <ru|en|ua>", "Використання: /lootrush lang <ru|en|ua>", ChatFormatting.YELLOW),
        UNKNOWN_LANGUAGE("Неизвестный язык. Доступно: ru, en, ua.", "Unknown language. Available: ru, en, ua.", "Невідома мова. Доступно: ru, en, ua.", ChatFormatting.RED),
        LANGUAGE_SET("Язык изменён на %s.", "Language changed to %s.", "Мову змінено на %s.", ChatFormatting.GREEN),
        CURRENT_LANGUAGE("Текущий язык: %s", "Current language: %s", "Поточна мова: %s", ChatFormatting.AQUA),
        BANLIST_USAGE("Использование: /lootrush banlist [add|remove] <item|REGEX:...>", "Usage: /lootrush banlist [add|remove] <item|REGEX:...>", "Використання: /lootrush banlist [add|remove] <item|REGEX:...>", ChatFormatting.YELLOW),
        BANLIST_EMPTY("Список запрещённых предметов пуст.", "The ban list is empty.", "Список заборонених предметів порожній.", ChatFormatting.GRAY),
        BANLIST_HEADER("=== Запрещённые предметы ===", "=== Banned items ===", "=== Заборонені предмети ===", ChatFormatting.GOLD),
        BANLIST_ENTRY("- %s", "- %s", "- %s", ChatFormatting.YELLOW),
        BANLIST_ADDED("Предмет добавлен в banlist: %s", "Item added to ban list: %s", "Предмет додано до списку заборонених: %s", ChatFormatting.GREEN),
        BANLIST_REMOVED("Предмет удалён из banlist: %s", "Item removed from ban list: %s", "Предмет видалено зі списку заборонених: %s", ChatFormatting.GREEN),
        BANLIST_ADD_FAILED("Не удалось добавить предмет в banlist: %s", "Could not add item to ban list: %s", "Не вдалося додати предмет до списку заборонених: %s", ChatFormatting.RED),
        BANLIST_REMOVE_FAILED("Предмета нет в banlist: %s", "Item is not in the ban list: %s", "Предмета немає у списку заборонених: %s", ChatFormatting.RED),
        NOW_PARTICIPATING("Теперь вы участвуете в мини-игре.", "You are now participating in the minigame.", "Тепер ви берете участь у міні-грі.", ChatFormatting.GREEN),
        NOW_SPECTATOR("Вы перешли в режим наблюдателя.", "You switched to spectator mode.", "Ви перейшли в режим спостерігача.", ChatFormatting.AQUA),
        SPECTATING_ROUND("Вы наблюдаете за раундом как зритель.", "You are spectating the round as a viewer.", "Ви спостерігаєте за раундом як глядач.", ChatFormatting.GRAY),
        LOADING_CHUNKS("Загружаем чанки для телепортации...", "Loading chunks for teleportation...", "Завантажуємо чанки для телепортації...", ChatFormatting.YELLOW),
        LOADING_CHUNKS_PERCENT("Загрузка чанков - %d%%", "Loading chunks - %d%%", "Завантаження чанків - %d%%", ChatFormatting.YELLOW),
        TELEPORTED_TO("Вы телепортированы в %s", "You have been teleported to %s", "Ви телепортовані в %s", ChatFormatting.GRAY),
        SEARCHING_LOCATION("Ищем место для %s...", "Searching location for %s...", "Шукаємо місце для %s...", ChatFormatting.YELLOW),
        LOCATION_FOUND_BRIEF("Нашли место для %s.", "Found location for %s.", "Знайшли місце для %s.", ChatFormatting.GREEN),
        LOCATION_FOUND("Нашли место для %s: %s", "Found location for %s: %s", "Знайшли місце для %s: %s", ChatFormatting.GREEN),
        ATTEMPT_TOO_CLOSE("Попытка #%d для %s: (%d, ???, %d) слишком близко к другим игрокам", "Attempt #%d for %s: (%d, ???, %d) too close to other players", "Спроба #%d для %s: (%d, ???, %d) занадто близько до інших гравців", ChatFormatting.GRAY),
        ATTEMPT_Y_TOO_LOW("Попытка #%d для %s: (%d, %d) отклонена — Y ниже минимума", "Attempt #%d for %s: (%d, %d) rejected — Y below minimum", "Спроба #%d для %s: (%d, %d) відхилена — Y нижче мінімуму", ChatFormatting.GRAY),
        ATTEMPT_LOCATION_FOUND("Попытка #%d для %s: найдена точка (%d, %d, %d)", "Attempt #%d for %s: found location (%d, %d, %d)", "Спроба #%d для %s: знайдена точка (%d, %d, %d)", ChatFormatting.GREEN),
        ATTEMPT_UNSAFE_BLOCKS("Попытка #%d для %s: (%d, %d, %d) отклонена — блоки небезопасны (floor=%s, feet=%s, head=%s)", "Attempt #%d for %s: (%d, %d, %d) rejected — blocks unsafe (floor=%s, feet=%s, head=%s)", "Спроба #%d для %s: (%d, %d, %d) відхилена — блоки небезпечні (floor=%s, feet=%s, head=%s)", ChatFormatting.GRAY),
        LOADING_NEAR_CHUNKS("Загружаем ближние чанки: ", "Loading nearby chunks: ", "Завантажуємо ближні чанки: ", ChatFormatting.YELLOW),
        CHUNKS_TEXT(" чанков...", " chunks...", " чанків...", ChatFormatting.YELLOW),
        CHUNK_LOADED("Загружен чанк ", "Loaded chunk ", "Завантажено чанк ", ChatFormatting.GRAY),
        CHUNK_LOADED_WITH_COORDS("Загружен чанк [%d, %d] (%d/%d)", "Loaded chunk [%d, %d] (%d/%d)", "Завантажено чанк [%d, %d] (%d/%d)", ChatFormatting.GRAY),
        NEAR_CHUNKS_LOADED("Ближние чанки загружены! ", "Nearby chunks loaded! ", "Ближні чанки завантажені! ", ChatFormatting.GREEN),
        LOADING_FAR_CHUNKS("Загружаем дальние чанки: ", "Loading distant chunks: ", "Завантажуємо дальні чанки: ", ChatFormatting.YELLOW),
        ALL_CHUNKS_LOADED("Все чанки загружены! ", "All chunks loaded! ", "Всі чанки завантажені! ", ChatFormatting.GREEN),
        CHUNKS_COUNT(" (%d чанков)", " (%d chunks)", " (%d чанків)", ChatFormatting.GRAY),
        CHUNK_LOAD_ERROR("Ошибка при прогрузке чанка: %s", "Error loading chunk: %s", "Помилка при завантаженні чанка: %s", ChatFormatting.RED),
        SCATTER_BOSS_BAR("Поиск безопасных локаций... %d/%d", "Searching safe locations... %d/%d", "Пошук безпечних локацій... %d/%d", ChatFormatting.BLUE),
        TELEPORTATION_COMPLETE("Телепортация завершена", "Teleportation complete", "Телепортація завершена", ChatFormatting.GREEN),
        TELEPORTATION_STOPPED("Телепортация остановлена", "Teleportation stopped", "Телепортація зупинена", ChatFormatting.RED),
        SWAP_IN_SECONDS("Случайная смена мест через %d секунд!", "Random location swap in %d seconds!", "Випадкова зміна місць через %d секунд!", ChatFormatting.LIGHT_PURPLE),
        SWAP_IN_SECONDS_SHORT("Смена мест через %d секунд.", "Location swap in %d seconds.", "Зміна місць через %d секунд.", ChatFormatting.LIGHT_PURPLE),
        SWAP_IN_MINUTE("Случайная смена мест через 1 минуту!", "Random location swap in 1 minute!", "Випадкова зміна місць через 1 хвилину!", ChatFormatting.YELLOW),
        SWAP_IN_30_SECONDS("Случайная смена мест через 30 секунд!", "Random location swap in 30 seconds!", "Випадкова зміна місць через 30 секунд!", ChatFormatting.YELLOW),
        SWAP_STARTING("Случайная смена мест начнётся через %d секунд!", "Random location swap will start in %d seconds!", "Випадкова зміна місць почнеться через %d секунд!", ChatFormatting.LIGHT_PURPLE),
        PLAYERS_SWAPPING("Игроки меняются местами!", "Players are swapping locations!", "Гравці міняються місцями!", ChatFormatting.LIGHT_PURPLE),
        LIVES("Жизни", "Lives", "Життя", ChatFormatting.RED),
        TIME("Время: ", "Time: ", "Час: ", ChatFormatting.GOLD),
        START_GOOD_LUCK("Старт! Удачи в поисках ", "Start! Good luck finding ", "Старт! Удачі в пошуках ", ChatFormatting.GREEN),
        START_IN_SECONDS("Старт через %d...", "Start in %d...", "Старт через %d...", ChatFormatting.YELLOW),
        NO_LIVES_LEFT("Вы исчерпали все жизни и теперь наблюдаете за раундом.", "You have run out of lives and are now spectating the round.", "Ви вичерпали всі життя і тепер спостерігаєте за раундом.", ChatFormatting.RED),
        PLAYER_OUT("%s исчерпал все жизни и выбыл из игры.", "%s has run out of lives and is out of the game.", "%s вичерпав всі життя і вибув з гри.", ChatFormatting.GRAY),
        LIVES_REMAINING("У вас осталось жизней: %d из %d", "You have %d lives remaining out of %d", "У вас залишилося життів: %d з %d", ChatFormatting.YELLOW),
        PLAYER_WON("Игрок ", "Player ", "Гравець ", ChatFormatting.GOLD),
        OBTAINED_FIRST(" первым добыл ", " obtained first ", " першим добув ", ChatFormatting.GOLD),
        AND_WON(" и победил!", " and won!", " і переміг!", ChatFormatting.GOLD),
        LAST_PLAYER_STANDING("Игрок остался один в живых: ", "Last player standing: ", "Гравець залишився один в живих: ", ChatFormatting.GOLD),
        WINS_ROUND(" и выигрывает раунд!", " wins the round!", " і виграє раунд!", ChatFormatting.GOLD),
        RETURNING_TO_SPAWN("Возвращаем на спавн и очищаем инвентарь после раунда.", "Returning to spawn and clearing inventory after the round.", "Повертаємо на спавн і очищаємо інвентар після раунду.", ChatFormatting.GRAY),
        DEBUG_ENABLED("Режим отладки включён.", "Debug mode enabled.", "Режим відладки увімкнено.", ChatFormatting.GREEN),
		DEBUG_DISABLED("Режим отладки выключен.", "Debug mode disabled.", "Режим відладки вимкнено.", ChatFormatting.YELLOW),
		BOSS_BAR_TARGET_ITEM("Найти: ", "Find: ", "Знайти: ", ChatFormatting.WHITE),
		LEADERBOARD_TITLE("=== Побед: Топ ===", "=== Wins: Top ===", "=== Перемог: Топ ===", ChatFormatting.GOLD),
		LEADERBOARD_LINE("  %d. %s — %d побед", "  %d. %s — %d wins", "  %d. %s — %d перемог", ChatFormatting.YELLOW),
		LEADERBOARD_EMPTY("Побед пока нет.", "No wins yet.", "Перемог поки немає.", ChatFormatting.GRAY),
        VOTE_STARTED("Голосование за предмет (%d с):", "Vote for the item (%d s):", "Голосування за предмет (%d с):", ChatFormatting.GOLD),
        VOTE_BUTTON_TOOLTIP("Голосовать за этот предмет", "Vote for this item", "Голосувати за цей предмет", ChatFormatting.YELLOW),
        VOTE_CAST("Ваш голос: ", "Your vote: ", "Ваш голос: ", ChatFormatting.GREEN),
        VOTE_MENU_TITLE("Выберите предмет", "Pick the item", "Оберіть предмет", ChatFormatting.DARK_GRAY),
        VOTE_MENU_VOTES("Голосов: %d", "Votes: %d", "Голосів: %d", ChatFormatting.GOLD),
        VOTE_MENU_CLICK("Нажмите, чтобы проголосовать", "Click to vote", "Натисніть, щоб проголосувати", ChatFormatting.YELLOW),
        VOTE_MENU_YOUR_CHOICE("✔ Ваш выбор", "✔ Your choice", "✔ Ваш вибір", ChatFormatting.GREEN),
        VOTE_MENU_TIMER("Осталось: %d с", "Time left: %d s", "Залишилось: %d с", ChatFormatting.YELLOW),
        VOTE_MENU_HINT("Голос можно менять до конца. Меню снова: /lootrush vote", "You can change your vote until the end. Reopen: /lootrush vote", "Голос можна змінювати до кінця. Меню знову: /lootrush vote", ChatFormatting.GRAY),
        VOTE_RESULT("Голосование завершено! Ищем: ", "Voting finished! Target: ", "Голосування завершено! Шукаємо: ", ChatFormatting.GOLD),
        VOTE_RESULT_VOTES(" (голосов: %d)", " (votes: %d)", " (голосів: %d)", ChatFormatting.GRAY),
        VOTE_NOT_ACTIVE("Сейчас нет голосования.", "There is no vote right now.", "Зараз немає голосування.", ChatFormatting.RED),
        VOTE_NOT_PARTICIPANT("Голосовать могут только участники раунда.", "Only round participants can vote.", "Голосувати можуть лише учасники раунду.", ChatFormatting.RED),
        VOTE_INVALID_OPTION("Нет такого варианта. Доступно: 1–%d.", "No such option. Available: 1–%d.", "Немає такого варіанта. Доступно: 1–%d.", ChatFormatting.RED),
        VOTE_IN_PROGRESS("Идёт голосование за предмет.", "Item vote in progress.", "Триває голосування за предмет.", ChatFormatting.YELLOW),
        VOTE_REROLL("Другие предметы", "Other items", "Інші предмети", ChatFormatting.LIGHT_PURPLE),
        VOTE_REROLL_TOOLTIP("Голосовать за замену всех предметов", "Vote to replace all the items", "Голосувати за заміну всіх предметів", ChatFormatting.YELLOW),
        VOTE_REROLL_LEFT("Осталось замен: %d", "Rerolls left: %d", "Залишилось замін: %d", ChatFormatting.GRAY),
        VOTE_REROLLED("Предметы никому не подошли, выбираем из новых!", "Nobody liked these items, here are new ones!", "Предмети нікому не підійшли, обираємо з нових!", ChatFormatting.LIGHT_PURPLE),
        VOTE_OUTDATED("Эти варианты уже сменились, голосуйте за новые.", "These options have been replaced, vote for the new ones.", "Ці варіанти вже змінилися, голосуйте за нові.", ChatFormatting.RED),
        PLAYER_LEFT_ROUND("Игрок %s вышел. Ждём его возвращения %s.", "%s left. They have %s to come back.", "Гравець %s вийшов. Чекаємо на повернення %s.", ChatFormatting.YELLOW),
        PLAYER_RETURNED("Игрок %s вернулся и продолжает раунд.", "%s is back in the round.", "Гравець %s повернувся і продовжує раунд.", ChatFormatting.GREEN),
        PLAYER_TIMED_OUT("Игрок %s не вернулся вовремя и выбыл из раунда.", "%s did not come back in time and is out of the round.", "Гравець %s не повернувся вчасно і вибув з раунду.", ChatFormatting.GRAY),
        REJOIN_TOO_LATE("Время на возврат вышло, вы наблюдаете за раундом.", "The time to come back has run out, you are spectating this round.", "Час на повернення вийшов, ви спостерігаєте за раундом.", ChatFormatting.RED),
        LATE_JOIN("Раунд уже идёт, вы наблюдаете до его конца.", "The round is already running, you are spectating until it ends.", "Раунд уже триває, ви спостерігаєте до його кінця.", ChatFormatting.YELLOW),
        ROUND_NO_PLAYERS("Участников не осталось, раунд завершён без победителя.", "No participants left, the round ends without a winner.", "Учасників не залишилося, раунд завершено без переможця.", ChatFormatting.YELLOW),
        RELOCATE_VOTE_STARTED("Не повезло с локацией? Найти новые места для всех, вещи сохранятся (%d с):", "Bad location? Find new places for everyone, items are kept (%d s):", "Не пощастило з локацією? Знайти нові місця для всіх, речі збережуться (%d с):", ChatFormatting.GOLD),
        RELOCATE_YES("Да", "Yes", "Так", ChatFormatting.GREEN),
        RELOCATE_NO("Нет", "No", "Ні", ChatFormatting.RED),
        RELOCATE_CAST("Голос учтён. За смену: %d, нужно: %d.", "Vote counted. In favour: %d, needed: %d.", "Голос враховано. За зміну: %d, потрібно: %d.", ChatFormatting.GREEN),
        RELOCATE_PASSED("Решено: ищем новые локации для всех. Играйте дальше, телепорт будет, когда они найдутся.", "Decided: searching new locations for everyone. Keep playing, you will be teleported once they are found.", "Вирішено: шукаємо нові локації для всіх. Грайте далі, телепорт буде, коли вони знайдуться.", ChatFormatting.GOLD),
        RELOCATE_REJECTED("Локации не меняются. За смену: %d, нужно было: %d.", "Locations stay the same. In favour: %d, needed: %d.", "Локації не змінюються. За зміну: %d, потрібно було: %d.", ChatFormatting.GRAY),
        RELOCATE_DONE("Локации сменились, вещи остались при вас.", "Locations changed, you kept your items.", "Локації змінилися, речі залишилися при вас.", ChatFormatting.GREEN),
        RELOCATE_FAILED("Не удалось найти новые локации, раунд продолжается на старых.", "Could not find new locations, the round goes on at the old ones.", "Не вдалося знайти нові локації, раунд триває на старих.", ChatFormatting.RED);

		private final String russian;
        private final String english;
        private final String ukrainian;
        private final ChatFormatting defaultColor;

        MessageKey(String russian, String english, String ukrainian, ChatFormatting defaultColor) {
            this.russian = russian;
            this.english = english;
            this.ukrainian = ukrainian;
            this.defaultColor = defaultColor;
        }
    }
}
