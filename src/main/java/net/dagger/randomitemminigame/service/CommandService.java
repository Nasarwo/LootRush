package net.dagger.randomitemminigame.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public class CommandService implements TabCompleter {
	public static final String ADMIN_PERMISSION = "lootrush.admin";
	private static final List<String> ADMIN_SUBCOMMANDS = List.of("start", "stop", "status", "role", "skip", "debug", "lang", "banlist");
	private static final List<String> PLAYER_SUBCOMMANDS = List.of("vote", "relocate");

	private final LanguageService languageService;
	private final Consumer<CommandSender> handleStart;
	private final Consumer<CommandSender> handleStop;
	private final Consumer<CommandSender> handleStatus;
	private final Consumer<CommandSender> handleSkip;
	private final Consumer<CommandSender> handleDebug;
	private final Consumer<CommandSenderAndArgs> handleRole;
	private final Consumer<CommandSenderAndArgs> handleLang;
	private final Consumer<CommandSenderAndArgs> handleBanlist;
	private final Consumer<CommandSenderAndArgs> handleVote;
	private final Consumer<CommandSenderAndArgs> handleRelocate;
	private final Supplier<List<String>> banlistEntriesSupplier;

	public CommandService(
			LanguageService languageService,
			Consumer<CommandSender> handleStart,
			Consumer<CommandSender> handleStop,
			Consumer<CommandSender> handleStatus,
			Consumer<CommandSender> handleSkip,
			Consumer<CommandSender> handleDebug,
			Consumer<CommandSenderAndArgs> handleRole,
			Consumer<CommandSenderAndArgs> handleLang,
			Consumer<CommandSenderAndArgs> handleBanlist,
			Consumer<CommandSenderAndArgs> handleVote,
			Consumer<CommandSenderAndArgs> handleRelocate,
			Supplier<List<String>> banlistEntriesSupplier) {
		this.languageService = languageService;
		this.handleStart = handleStart;
		this.handleStop = handleStop;
		this.handleStatus = handleStatus;
		this.handleSkip = handleSkip;
		this.handleDebug = handleDebug;
		this.handleRole = handleRole;
		this.handleLang = handleLang;
		this.handleBanlist = handleBanlist;
		this.handleVote = handleVote;
		this.handleRelocate = handleRelocate;
		this.banlistEntriesSupplier = banlistEntriesSupplier;
	}

	public boolean execute(CommandSender sender, Command command, String label, String[] args) {
		LanguageService.Language lang = getLanguage(sender);
		if (args.length == 0) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.USAGE));
			return true;
		}

		String subcommand = args[0].toLowerCase(Locale.ROOT);
		if (ADMIN_SUBCOMMANDS.contains(subcommand) && !sender.hasPermission(ADMIN_PERMISSION)) {
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.NO_PERMISSION));
			return true;
		}

		switch (subcommand) {
		case "vote":
			handleVote.accept(new CommandSenderAndArgs(sender, args));
			return true;
		case "relocate":
			handleRelocate.accept(new CommandSenderAndArgs(sender, args));
			return true;
		case "start":
			handleStart.accept(sender);
			return true;
		case "stop":
			handleStop.accept(sender);
			return true;
		case "status":
			handleStatus.accept(sender);
			return true;
		case "role":
			handleRole.accept(new CommandSenderAndArgs(sender, args));
			return true;
		case "skip":
			handleSkip.accept(sender);
			return true;
		case "debug":
			handleDebug.accept(sender);
			return true;
		case "lang":
			handleLang.accept(new CommandSenderAndArgs(sender, args));
			return true;
		case "banlist":
			handleBanlist.accept(new CommandSenderAndArgs(sender, args));
			return true;
		default:
			sender.sendMessage(Messages.get(lang, Messages.MessageKey.UNKNOWN_SUBCOMMAND));
			return true;
		}
	}

	private LanguageService.Language getLanguage(CommandSender sender) {
		if (sender instanceof Player player) {
			return languageService.getLanguage(player);
		}
		return languageService.getDefaultLanguage();
	}

	@Override
	public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
		boolean admin = sender.hasPermission(ADMIN_PERMISSION);
		if (args.length == 1) {
			List<String> options = new ArrayList<>(PLAYER_SUBCOMMANDS);
			if (admin) {
				options.addAll(ADMIN_SUBCOMMANDS);
			}
			return options.stream()
					.filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT)))
					.collect(Collectors.toList());
		}

		if (args.length == 2 && "relocate".equalsIgnoreCase(args[0])) {
			return Arrays.asList("yes", "no").stream()
					.filter(option -> option.startsWith(args[1].toLowerCase(Locale.ROOT)))
					.collect(Collectors.toList());
		}

		if (!admin) {
			return new ArrayList<>();
		}

		if (args.length == 2 && "lang".equalsIgnoreCase(args[0])) {
			return Arrays.asList("ru", "en", "ua").stream()
					.filter(option -> option.startsWith(args[1].toLowerCase(Locale.ROOT)))
					.collect(Collectors.toList());
		}

		if (args.length == 2 && "role".equalsIgnoreCase(args[0])) {
			return Arrays.asList("player", "spectator").stream()
					.filter(option -> option.startsWith(args[1].toLowerCase(Locale.ROOT)))
					.collect(Collectors.toList());
		}

		if (args.length == 3 && "role".equalsIgnoreCase(args[0])) {
			List<String> completions = new ArrayList<>();
			String[] selectors = {"@a", "@p", "@r", "@s", "@e[type=player]"};
			for (String selector : selectors) {
				if (selector.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))) {
					completions.add(selector);
				}
			}
			for (Player player : Bukkit.getOnlinePlayers()) {
				String name = player.getName();
				if (name.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))) {
					completions.add(name);
				}
			}
			return completions;
		}

		if (args.length == 2 && "banlist".equalsIgnoreCase(args[0])) {
			return Arrays.asList("add", "remove").stream()
					.filter(option -> option.startsWith(args[1].toLowerCase(Locale.ROOT)))
					.collect(Collectors.toList());
		}

		if (args.length == 3 && "banlist".equalsIgnoreCase(args[0])) {
			String query = args[2].toLowerCase(Locale.ROOT);
			if ("add".equalsIgnoreCase(args[1])) {
				return Arrays.stream(org.bukkit.Material.values())
						.map(Enum::name)
						.filter(name -> name.toLowerCase(Locale.ROOT).startsWith(query))
						.limit(50)
						.collect(Collectors.toList());
			}
			if ("remove".equalsIgnoreCase(args[1])) {
				return banlistEntriesSupplier.get().stream()
						.filter(entry -> entry.toLowerCase(Locale.ROOT).startsWith(query))
						.limit(50)
						.collect(Collectors.toList());
			}
		}
		return new ArrayList<>();
	}

	public static class CommandSenderAndArgs {
		public final CommandSender sender;
		public final String[] args;

		public CommandSenderAndArgs(CommandSender sender, String[] args) {
			this.sender = sender;
			this.args = args;
		}
	}
}
