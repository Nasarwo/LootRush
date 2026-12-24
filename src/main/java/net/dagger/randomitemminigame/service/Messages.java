package net.dagger.randomitemminigame.service;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

public class Messages {
	public static Component get(LanguageService.Language lang, MessageKey key, Object... args) {
		String message = getStringPrivate(lang, key, args);
		NamedTextColor color = getColor(key);
		return Component.text(message, color);
	}

	public static Component get(LanguageService.Language lang, MessageKey key, NamedTextColor color, Object... args) {
		String message = getStringPrivate(lang, key, args);
		return Component.text(message, color);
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

	private static NamedTextColor getColor(MessageKey key) {
		return key.defaultColor;
	}

	public enum MessageKey {
		USAGE("/lootrush <start|stop|status|role|skip|debug|lang|banlist|vote|relocate>", "/lootrush <start|stop|status|role|skip|debug|lang|banlist|vote|relocate>", "/lootrush <start|stop|status|role|skip|debug|lang|banlist|vote|relocate>", NamedTextColor.YELLOW),
		UNKNOWN_SUBCOMMAND("Неизвестная подкоманда. Используйте: start, stop, status, role, skip, debug, lang, banlist или vote.", "Unknown subcommand. Use: start, stop, status, role, skip, debug, lang, banlist or vote.", "Невідома підкоманда. Використовуйте: start, stop, status, role, skip, debug, lang, banlist або vote.", NamedTextColor.RED),
		GAME_ALREADY_RUNNING("Мини-игра уже запущена или идёт отсчёт.", "The minigame is already running or countdown is in progress.", "Міні-гру вже запущено або триває відлік.", NamedTextColor.RED),
		NO_PLAYERS("Нет игроков, участвующих в мини-игре. Используйте /lootrush role player.", "No players participating in the minigame. Use /lootrush role player.", "Немає гравців, які беруть участь у міні-грі. Використовуйте /lootrush role player.", NamedTextColor.RED),
		RANDOM_ITEM_HEADER("=== Случайный предмет ===", "=== Random Item ===", "=== Випадковий предмет ===", NamedTextColor.GOLD),
		NEED_TO_OBTAIN("Нужно первым добыть: ", "You need to obtain first: ", "Потрібно першим добути: ", NamedTextColor.YELLOW),
		PLAYERS_TELEPORTED("Игроки телепортированы. Отсчёт %d сек...", "Players teleported. Countdown %d sec...", "Гравців телепортовано. Відлік %d сек...", NamedTextColor.GRAY),
		GAME_ALREADY_STOPPED("Мини-игра и так остановлена.", "The minigame is already stopped.", "Міні-гру і так зупинено.", NamedTextColor.RED),
		GAME_STOPPED("Мини-игра остановлена администратором.", "The minigame was stopped by an administrator.", "Міні-гру зупинено адміністратором.", NamedTextColor.RED),
		GAME_NOT_ACTIVE("Игра не активна. Пропуск предмета возможен только во время активной игры.", "Game is not active. Skipping item is only possible during an active game.", "Гра не активна. Пропуск предмета можливий тільки під час активної гри.", NamedTextColor.RED),
		NO_CURRENT_ITEM("Нет текущего предмета для пропуска.", "No current item to skip.", "Немає поточного предмета для пропуску.", NamedTextColor.RED),
		ITEM_SKIPPED("Предмет пропущен администратором. ", "Item skipped by administrator. ", "Предмет пропущено адміністратором. ", NamedTextColor.YELLOW),
		NEW_ITEM("Новый предмет: ", "New item: ", "Новий предмет: ", NamedTextColor.GOLD),
		ITEM_CHANGED("Предмет изменён с ", "Item changed from ", "Предмет змінено з ", NamedTextColor.GREEN),
		ITEM_CHANGED_TO(" на ", " to ", " на ", NamedTextColor.GREEN),
		GAME_NOT_STARTED("Мини-игра не запущена.", "The minigame is not started.", "Міні-гру не запущено.", NamedTextColor.GREEN),
		COUNTDOWN_IN_PROGRESS("Идёт отсчёт. Цель: ", "Countdown in progress. Target: ", "Триває відлік. Ціль: ", NamedTextColor.YELLOW),
		GAME_ACTIVE("Игра активна! Цель: ", "Game active! Target: ", "Гра активна! Ціль: ", NamedTextColor.AQUA),
		NO_PERMISSION_ROLE("Недостаточно прав для изменения ролей.", "Insufficient permissions to change roles.", "Недостатньо прав для зміни ролей.", NamedTextColor.RED),
		ROLE_USAGE("Использование: /lootrush role <player|spectator> [ник|селектор]", "Usage: /lootrush role <player|spectator> [player|selector]", "Використання: /lootrush role <player|spectator> [нік|селектор]", NamedTextColor.YELLOW),
		UNKNOWN_ROLE("Неизвестная роль. Доступно: player, spectator.", "Unknown role. Available: player, spectator.", "Невідома роль. Доступно: player, spectator.", NamedTextColor.RED),
		SELECTOR_NO_PLAYERS("Селектор %s не нашёл игроков.", "Selector %s found no players.", "Селектор %s не знайшов гравців.", NamedTextColor.RED),
		INVALID_SELECTOR("Неверный селектор: %s", "Invalid selector: %s", "Невірний селектор: %s", NamedTextColor.RED),
		PLAYER_NOT_FOUND("Игрок %s не найден.", "Player %s not found.", "Гравця %s не знайдено.", NamedTextColor.RED),
		NEED_PLAYER_OR_SELECTOR("Нужно указать ник игрока или селектор.", "You need to specify a player name or selector.", "Потрібно вказати нік гравця або селектор.", NamedTextColor.YELLOW),
		ROLE_SET_BY_ADMIN("Администратор установил вам роль %s.", "An administrator set your role to %s.", "Адміністратор встановив вам роль %s.", NamedTextColor.AQUA),
		ROLE_SET_SINGLE("Установлена роль %s для %s.", "Role %s set for %s.", "Встановлено роль %s для %s.", NamedTextColor.GREEN),
		ROLE_SET_MULTIPLE("Установлена роль %s для %d игроков.", "Role %s set for %d players.", "Встановлено роль %s для %d гравців.", NamedTextColor.GREEN),
		LANG_USAGE("Использование: /lootrush lang <ru|en|ua>", "Usage: /lootrush lang <ru|en|ua>", "Використання: /lootrush lang <ru|en|ua>", NamedTextColor.YELLOW),
		UNKNOWN_LANGUAGE("Неизвестный язык. Доступно: ru, en, ua.", "Unknown language. Available: ru, en, ua.", "Невідома мова. Доступно: ru, en, ua.", NamedTextColor.RED),
		LANGUAGE_SET("Язык изменён на %s.", "Language changed to %s.", "Мову змінено на %s.", NamedTextColor.GREEN),
		CURRENT_LANGUAGE("Текущий язык: %s", "Current language: %s", "Поточна мова: %s", NamedTextColor.AQUA),
		BANLIST_USAGE("Использование: /lootrush banlist [add|remove] <item|REGEX:...>", "Usage: /lootrush banlist [add|remove] <item|REGEX:...>", "Використання: /lootrush banlist [add|remove] <item|REGEX:...>", NamedTextColor.YELLOW),
		BANLIST_EMPTY("Список запрещённых предметов пуст.", "Banlist is empty.", "Список заборонених предметів порожній.", NamedTextColor.GRAY),
		BANLIST_HEADER("=== Запрещённые предметы (%d) ===", "=== Banned items (%d) ===", "=== Заборонені предмети (%d) ===", NamedTextColor.GOLD),
		BANLIST_ENTRY("- %s", "- %s", "- %s", NamedTextColor.YELLOW),
		BANLIST_ADDED("Добавлено в banlist: %s", "Added to banlist: %s", "Додано до banlist: %s", NamedTextColor.GREEN),
		BANLIST_REMOVED("Удалено из banlist: %s", "Removed from banlist: %s", "Видалено з banlist: %s", NamedTextColor.GREEN),
		BANLIST_ADD_FAILED("Не удалось добавить (уже есть или неверный формат): %s", "Could not add (already exists or invalid format): %s", "Не вдалося додати (вже є або невірний формат): %s", NamedTextColor.RED),
		BANLIST_REMOVE_FAILED("Элемент не найден в banlist: %s", "Entry not found in banlist: %s", "Елемент не знайдено в banlist: %s", NamedTextColor.RED),
		NOW_PARTICIPATING("Теперь вы участвуете в мини-игре.", "You are now participating in the minigame.", "Тепер ви берете участь у міні-грі.", NamedTextColor.GREEN),
		NOW_SPECTATOR("Вы перешли в режим наблюдателя.", "You switched to spectator mode.", "Ви перейшли в режим спостерігача.", NamedTextColor.AQUA),
		SPECTATING_ROUND("Вы наблюдаете за раундом как зритель.", "You are spectating the round as a viewer.", "Ви спостерігаєте за раундом як глядач.", NamedTextColor.GRAY),
		LOADING_CHUNKS("Загружаем чанки для телепортации...", "Loading chunks for teleportation...", "Завантажуємо чанки для телепортації...", NamedTextColor.YELLOW),
		LOADING_CHUNKS_PERCENT("Загрузка чанков - %d%%", "Loading chunks - %d%%", "Завантаження чанків - %d%%", NamedTextColor.YELLOW),
		TELEPORTED_TO("Вы телепортированы в %s", "You have been teleported to %s", "Ви телепортовані в %s", NamedTextColor.GRAY),
		SEARCHING_LOCATION("Ищем место для %s...", "Searching location for %s...", "Шукаємо місце для %s...", NamedTextColor.YELLOW),
		LOCATION_FOUND_BRIEF("Нашли место для %s.", "Found location for %s.", "Знайшли місце для %s.", NamedTextColor.GREEN),
		LOCATION_FOUND("Нашли место для %s: %s", "Found location for %s: %s", "Знайшли місце для %s: %s", NamedTextColor.GREEN),
		ATTEMPT_TOO_CLOSE("Попытка #%d для %s: (%d, ???, %d) слишком близко к другим игрокам", "Attempt #%d for %s: (%d, ???, %d) too close to other players", "Спроба #%d для %s: (%d, ???, %d) занадто близько до інших гравців", NamedTextColor.GRAY),
		ATTEMPT_Y_TOO_LOW("Попытка #%d для %s: (%d, %d) отклонена — Y ниже минимума", "Attempt #%d for %s: (%d, %d) rejected — Y below minimum", "Спроба #%d для %s: (%d, %d) відхилена — Y нижче мінімуму", NamedTextColor.GRAY),
		ATTEMPT_LOCATION_FOUND("Попытка #%d для %s: найдена точка (%d, %d, %d)", "Attempt #%d for %s: found location (%d, %d, %d)", "Спроба #%d для %s: знайдена точка (%d, %d, %d)", NamedTextColor.GREEN),
		ATTEMPT_UNSAFE_BLOCKS("Попытка #%d для %s: (%d, %d, %d) отклонена — блоки небезопасны (floor=%s, feet=%s, head=%s)", "Attempt #%d for %s: (%d, %d, %d) rejected — blocks unsafe (floor=%s, feet=%s, head=%s)", "Спроба #%d для %s: (%d, %d, %d) відхилена — блоки небезпечні (floor=%s, feet=%s, head=%s)", NamedTextColor.GRAY),
		LOADING_NEAR_CHUNKS("Загружаем ближние чанки: ", "Loading nearby chunks: ", "Завантажуємо ближні чанки: ", NamedTextColor.YELLOW),
		CHUNKS_TEXT(" чанков...", " chunks...", " чанків...", NamedTextColor.YELLOW),
		CHUNK_LOADED("Загружен чанк ", "Loaded chunk ", "Завантажено чанк ", NamedTextColor.GRAY),
		CHUNK_LOADED_WITH_COORDS("Загружен чанк [%d, %d] (%d/%d)", "Loaded chunk [%d, %d] (%d/%d)", "Завантажено чанк [%d, %d] (%d/%d)", NamedTextColor.GRAY),
		NEAR_CHUNKS_LOADED("Ближние чанки загружены! ", "Nearby chunks loaded! ", "Ближні чанки завантажені! ", NamedTextColor.GREEN),
		LOADING_FAR_CHUNKS("Загружаем дальние чанки: ", "Loading distant chunks: ", "Завантажуємо дальні чанки: ", NamedTextColor.YELLOW),
		ALL_CHUNKS_LOADED("Все чанки загружены! ", "All chunks loaded! ", "Всі чанки завантажені! ", NamedTextColor.GREEN),
		CHUNKS_COUNT(" (%d чанков)", " (%d chunks)", " (%d чанків)", NamedTextColor.GRAY),
		CHUNK_LOAD_ERROR("Ошибка при прогрузке чанка: %s", "Error loading chunk: %s", "Помилка при завантаженні чанка: %s", NamedTextColor.RED),
		SCATTER_BOSS_BAR("Поиск безопасных локаций... %d/%d", "Searching safe locations... %d/%d", "Пошук безпечних локацій... %d/%d", NamedTextColor.BLUE),
		TELEPORTATION_COMPLETE("Телепортация завершена", "Teleportation complete", "Телепортація завершена", NamedTextColor.GREEN),
		TELEPORTATION_STOPPED("Телепортация остановлена", "Teleportation stopped", "Телепортація зупинена", NamedTextColor.RED),
		SWAP_IN_SECONDS("Случайная смена мест через %d секунд!", "Random location swap in %d seconds!", "Випадкова зміна місць через %d секунд!", NamedTextColor.LIGHT_PURPLE),
		SWAP_IN_SECONDS_SHORT("Смена мест через %d секунд.", "Location swap in %d seconds.", "Зміна місць через %d секунд.", NamedTextColor.LIGHT_PURPLE),
		SWAP_IN_MINUTE("Случайная смена мест через 1 минуту!", "Random location swap in 1 minute!", "Випадкова зміна місць через 1 хвилину!", NamedTextColor.YELLOW),
		SWAP_IN_30_SECONDS("Случайная смена мест через 30 секунд!", "Random location swap in 30 seconds!", "Випадкова зміна місць через 30 секунд!", NamedTextColor.YELLOW),
		SWAP_STARTING("Случайная смена мест начнётся через %d секунд!", "Random location swap will start in %d seconds!", "Випадкова зміна місць почнеться через %d секунд!", NamedTextColor.LIGHT_PURPLE),
		PLAYERS_SWAPPING("Игроки меняются местами!", "Players are swapping locations!", "Гравці міняються місцями!", NamedTextColor.LIGHT_PURPLE),
		LIVES("Жизни", "Lives", "Життя", NamedTextColor.RED),
		TIME("Время: ", "Time: ", "Час: ", NamedTextColor.GOLD),
		START_GOOD_LUCK("Старт! Удачи в поисках ", "Start! Good luck finding ", "Старт! Удачі в пошуках ", NamedTextColor.GREEN),
		START_IN_SECONDS("Старт через %d...", "Start in %d...", "Старт через %d...", NamedTextColor.YELLOW),
		NO_LIVES_LEFT("Вы исчерпали все жизни и теперь наблюдаете за раундом.", "You have run out of lives and are now spectating the round.", "Ви вичерпали всі життя і тепер спостерігаєте за раундом.", NamedTextColor.RED),
		PLAYER_OUT("%s исчерпал все жизни и выбыл из игры.", "%s has run out of lives and is out of the game.", "%s вичерпав всі життя і вибув з гри.", NamedTextColor.GRAY),
		LIVES_REMAINING("У вас осталось жизней: %d из %d", "You have %d lives remaining out of %d", "У вас залишилося життів: %d з %d", NamedTextColor.YELLOW),
		PLAYER_WON("Игрок ", "Player ", "Гравець ", NamedTextColor.GOLD),
		OBTAINED_FIRST(" первым добыл ", " obtained first ", " першим добув ", NamedTextColor.GOLD),
		AND_WON(" и победил!", " and won!", " і переміг!", NamedTextColor.GOLD),
		LAST_PLAYER_STANDING("Игрок остался один в живых: ", "Last player standing: ", "Гравець залишився один в живих: ", NamedTextColor.GOLD),
		WINS_ROUND(" и выигрывает раунд!", " wins the round!", " і виграє раунд!", NamedTextColor.GOLD),
		RETURNING_TO_SPAWN("Возвращаем на спавн и очищаем инвентарь после раунда.", "Returning to spawn and clearing inventory after the round.", "Повертаємо на спавн і очищаємо інвентар після раунду.", NamedTextColor.GRAY),
		DEBUG_ENABLED("Режим отладки включён.", "Debug mode enabled.", "Режим відладки увімкнено.", NamedTextColor.GREEN),
		DEBUG_DISABLED("Режим отладки выключен.", "Debug mode disabled.", "Режим відладки вимкнено.", NamedTextColor.YELLOW),
		BOSS_BAR_TARGET_ITEM("Найти: ", "Find: ", "Знайти: ", NamedTextColor.WHITE),
		LEADERBOARD_TITLE("=== Победители ===", "=== Winners ===", "=== Переможці ===", NamedTextColor.GOLD),
		LEADERBOARD_LINE("  %d. %s — %d побед", "  %d. %s — %d wins", "  %d. %s — %d перемог", NamedTextColor.YELLOW),
		LEADERBOARD_EMPTY("Побед пока нет.", "No wins yet.", "Перемог поки немає.", NamedTextColor.GRAY),
		NO_PERMISSION("Недостаточно прав для этой команды.", "You don't have permission to use this command.", "Недостатньо прав для цієї команди.", NamedTextColor.RED),
		VOTE_STARTED("Голосование за предмет (%d с):", "Vote for the item (%d s):", "Голосування за предмет (%d с):", NamedTextColor.GOLD),
		VOTE_BUTTON_TOOLTIP("Голосовать за этот предмет", "Vote for this item", "Голосувати за цей предмет", NamedTextColor.YELLOW),
		VOTE_CAST("Ваш голос: ", "Your vote: ", "Ваш голос: ", NamedTextColor.GREEN),
		VOTE_MENU_TITLE("Выберите предмет", "Pick the item", "Оберіть предмет", NamedTextColor.DARK_GRAY),
		VOTE_MENU_VOTES("Голосов: %d", "Votes: %d", "Голосів: %d", NamedTextColor.GOLD),
		VOTE_MENU_CLICK("Нажмите, чтобы проголосовать", "Click to vote", "Натисніть, щоб проголосувати", NamedTextColor.YELLOW),
		VOTE_MENU_YOUR_CHOICE("✔ Ваш выбор", "✔ Your choice", "✔ Ваш вибір", NamedTextColor.GREEN),
		VOTE_MENU_TIMER("Осталось: %d с", "Time left: %d s", "Залишилось: %d с", NamedTextColor.YELLOW),
		VOTE_MENU_HINT("Голос можно менять до конца. Меню снова: /lootrush vote", "You can change your vote until the end. Reopen: /lootrush vote", "Голос можна змінювати до кінця. Меню знову: /lootrush vote", NamedTextColor.GRAY),
		VOTE_RESULT("Голосование завершено! Ищем: ", "Voting finished! Target: ", "Голосування завершено! Шукаємо: ", NamedTextColor.GOLD),
		VOTE_RESULT_VOTES(" (голосов: %d)", " (votes: %d)", " (голосів: %d)", NamedTextColor.GRAY),
		VOTE_NOT_ACTIVE("Сейчас нет голосования.", "There is no vote right now.", "Зараз немає голосування.", NamedTextColor.RED),
		VOTE_NOT_PARTICIPANT("Голосовать могут только участники раунда.", "Only round participants can vote.", "Голосувати можуть лише учасники раунду.", NamedTextColor.RED),
		VOTE_INVALID_OPTION("Нет такого варианта. Доступно: 1–%d.", "No such option. Available: 1–%d.", "Немає такого варіанта. Доступно: 1–%d.", NamedTextColor.RED),
		VOTE_USAGE("Использование: /lootrush vote [номер|reroll]", "Usage: /lootrush vote [number|reroll]", "Використання: /lootrush vote [номер|reroll]", NamedTextColor.YELLOW),
		VOTE_IN_PROGRESS("Идёт голосование за предмет.", "Item vote in progress.", "Триває голосування за предмет.", NamedTextColor.YELLOW),
		RELOCATE_USAGE("Использование: /lootrush relocate <yes|no>", "Usage: /lootrush relocate <yes|no>", "Використання: /lootrush relocate <yes|no>", NamedTextColor.YELLOW),
		VOTE_REROLL("Другие предметы", "Other items", "Інші предмети", NamedTextColor.LIGHT_PURPLE),
		VOTE_REROLL_TOOLTIP("Голосовать за замену всех предметов", "Vote to replace all the items", "Голосувати за заміну всіх предметів", NamedTextColor.YELLOW),
		VOTE_REROLL_LEFT("Осталось замен: %d", "Rerolls left: %d", "Залишилось замін: %d", NamedTextColor.GRAY),
		VOTE_REROLLED("Предметы никому не подошли, выбираем из новых!", "Nobody liked these items, here are new ones!", "Предмети нікому не підійшли, обираємо з нових!", NamedTextColor.LIGHT_PURPLE),
		VOTE_OUTDATED("Эти варианты уже сменились, голосуйте за новые.", "These options have been replaced, vote for the new ones.", "Ці варіанти вже змінилися, голосуйте за нові.", NamedTextColor.RED),
		PLAYER_LEFT_ROUND("Игрок %s вышел. Ждём его возвращения %s.", "%s left. They have %s to come back.", "Гравець %s вийшов. Чекаємо на повернення %s.", NamedTextColor.YELLOW),
		PLAYER_RETURNED("Игрок %s вернулся и продолжает раунд.", "%s is back in the round.", "Гравець %s повернувся і продовжує раунд.", NamedTextColor.GREEN),
		PLAYER_TIMED_OUT("Игрок %s не вернулся вовремя и выбыл из раунда.", "%s did not come back in time and is out of the round.", "Гравець %s не повернувся вчасно і вибув з раунду.", NamedTextColor.GRAY),
		REJOIN_TOO_LATE("Время на возврат вышло, вы наблюдаете за раундом.", "The time to come back has run out, you are spectating this round.", "Час на повернення вийшов, ви спостерігаєте за раундом.", NamedTextColor.RED),
		LATE_JOIN("Раунд уже идёт, вы наблюдаете до его конца.", "The round is already running, you are spectating until it ends.", "Раунд уже триває, ви спостерігаєте до його кінця.", NamedTextColor.YELLOW),
		ROUND_NO_PLAYERS("Участников не осталось, раунд завершён без победителя.", "No participants left, the round ends without a winner.", "Учасників не залишилося, раунд завершено без переможця.", NamedTextColor.YELLOW),
		RELOCATE_VOTE_STARTED("Не повезло с локацией? Найти новые места для всех, вещи сохранятся (%d с):", "Bad location? Find new places for everyone, items are kept (%d s):", "Не пощастило з локацією? Знайти нові місця для всіх, речі збережуться (%d с):", NamedTextColor.GOLD),
		RELOCATE_YES("Да", "Yes", "Так", NamedTextColor.GREEN),
		RELOCATE_NO("Нет", "No", "Ні", NamedTextColor.RED),
		RELOCATE_CAST("Голос учтён. За смену: %d, нужно: %d.", "Vote counted. In favour: %d, needed: %d.", "Голос враховано. За зміну: %d, потрібно: %d.", NamedTextColor.GREEN),
		RELOCATE_PASSED("Решено: ищем новые локации для всех. Играйте дальше, телепорт будет, когда они найдутся.", "Decided: searching new locations for everyone. Keep playing, you will be teleported once they are found.", "Вирішено: шукаємо нові локації для всіх. Грайте далі, телепорт буде, коли вони знайдуться.", NamedTextColor.GOLD),
		RELOCATE_REJECTED("Локации не меняются. За смену: %d, нужно было: %d.", "Locations stay the same. In favour: %d, needed: %d.", "Локації не змінюються. За зміну: %d, потрібно було: %d.", NamedTextColor.GRAY),
		RELOCATE_DONE("Локации сменились, вещи остались при вас.", "Locations changed, you kept your items.", "Локації змінилися, речі залишилися при вас.", NamedTextColor.GREEN),
		RELOCATE_FAILED("Не удалось найти новые локации, раунд продолжается на старых.", "Could not find new locations, the round goes on at the old ones.", "Не вдалося знайти нові локації, раунд триває на старих.", NamedTextColor.RED);

		private final String russian;
		private final String english;
		private final String ukrainian;
		private final NamedTextColor defaultColor;

		MessageKey(String russian, String english, String ukrainian, NamedTextColor defaultColor) {
			this.russian = russian;
			this.english = english;
			this.ukrainian = ukrainian;
			this.defaultColor = defaultColor;
		}
	}
}
