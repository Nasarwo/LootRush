package net.dagger.lootrush.service;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Item vote before a round: participants pick the target from a few random items
 * in a vanilla chest menu. The item with the most votes wins; ties and no votes are
 * resolved randomly among the leaders. If the reroll option gets more votes than any
 * item, the vote starts over with new items. Everything runs on the server thread.
 */
public class VoteService {
    public enum VoteResult {
        ACCEPTED,
        NOT_ACTIVE,
        NOT_PARTICIPANT,
        INVALID_OPTION,
        OUTDATED
    }

    /** Option number of "replace all the items". */
    public static final int REROLL_OPTION = 0;
    /** For votes typed by hand: they are for whatever is offered now. */
    public static final int CURRENT_SESSION = -1;

    private static final int MENU_SIZE = 27;
    private static final int TIMER_SLOT = 22;
    private static final int REROLL_SLOT = 26;
    private static final int REROLL_INDEX = REROLL_OPTION - 1;
    private static final int TICK_SECONDS = 5;
    private static final int TICKS_PER_SECOND = 20;

    private final LanguageService languageService;
    private final Random random = new Random();
    private final Map<UUID, Integer> votes = new HashMap<>();
    private final Set<UUID> voters = new HashSet<>();
    private final Map<UUID, VoteMenu> openMenus = new HashMap<>();
    private final Set<UUID> pendingOpen = new LinkedHashSet<>();

    private MinecraftServer server;
    private List<Item> options = List.of();
    private final Set<Item> shownItems = new HashSet<>();
    private Function<Set<Item>, List<Item>> itemSource;
    /** Items for the next reroll; fewer than two means that rerolling is not possible. */
    private List<Item> nextOptions = List.of();
    private int rerollsLeft;
    private CompletableFuture<Item> result;
    private int durationSeconds;
    private int secondsLeft;
    private int ticks;
    private int session;
    private boolean finishRequested;

    public VoteService(LanguageService languageService) {
        this.languageService = languageService;
    }

    public boolean isActive() {
        return result != null && !result.isDone();
    }

    /**
     * Starts a vote among {@code participants}. The returned future completes on the
     * server thread with the chosen item, or exceptionally if the vote is cancelled.
     * {@code itemSource} picks items for a reroll and gets the ones already shown.
     */
    public CompletableFuture<Item> start(MinecraftServer server, Collection<ServerPlayer> participants, List<Item> options,
                                         VoteRules.Settings settings, Function<Set<Item>, List<Item>> itemSource) {
        cancel();
        this.server = server;
        this.itemSource = itemSource;
        this.rerollsLeft = settings.rerolls();
        this.durationSeconds = settings.seconds();
        shownItems.clear();
        setOptions(options);
        voters.clear();
        pendingOpen.clear();
        for (ServerPlayer player : participants) {
            voters.add(player.getUUID());
        }
        result = new CompletableFuture<>();

        for (ServerPlayer player : participants) {
            sendChatOptions(player);
            openMenu(player);
        }
        return result;
    }

    private void setOptions(List<Item> newOptions) {
        session++;
        options = List.copyOf(newOptions);
        secondsLeft = durationSeconds;
        ticks = 0;
        finishRequested = false;
        votes.clear();
        shownItems.addAll(options);
        nextOptions = rerollsLeft > 0 ? itemSource.apply(Set.copyOf(shownItems)) : List.of();
    }

    private boolean canReroll() {
        return rerollsLeft > 0 && nextOptions.size() >= VoteRules.Settings.MIN_OPTIONS;
    }

    /** Called every server tick. */
    public void tick() {
        if (!isActive()) {
            return;
        }
        if (finishRequested) {
            finish();
            return;
        }
        if (!pendingOpen.isEmpty()) {
            for (UUID id : new ArrayList<>(pendingOpen)) {
                ServerPlayer player = getPlayer(id);
                if (player != null) {
                    openMenu(player);
                }
            }
            pendingOpen.clear();
        }
        if (++ticks < TICKS_PER_SECOND) {
            return;
        }
        ticks = 0;
        secondsLeft--;
        if (secondsLeft <= 0 || allVotersVoted()) {
            finish();
            return;
        }
        refreshMenus();
        if (secondsLeft <= TICK_SECONDS) {
            for (UUID id : openMenus.keySet()) {
                ServerPlayer player = getPlayer(id);
                if (player != null) {
                    playSound(player, SoundEvents.NOTE_BLOCK_HAT, 0.6f, 1.6f);
                }
            }
        }
    }

    /**
     * Records a vote for option {@code optionNumber} (1-based or {@link #REROLL_OPTION}) and confirms it in chat.
     * {@code voteSession} comes from the chat link, so links to replaced items do not count for the new ones.
     */
    public VoteResult vote(ServerPlayer player, int optionNumber, int voteSession) {
        if (isActive() && voteSession != CURRENT_SESSION && voteSession != session) {
            return VoteResult.OUTDATED;
        }
        VoteResult voteResult = recordVote(player, optionNumber);
        if (voteResult == VoteResult.ACCEPTED) {
            LanguageService.Language lang = languageService.getLanguage(player);
            player.sendSystemMessage(Component.empty()
                    .append(Messages.get(lang, Messages.MessageKey.VOTE_CAST))
                    .append(optionNumber == REROLL_OPTION
                            ? Messages.get(lang, Messages.MessageKey.VOTE_REROLL)
                            : itemName(options.get(optionNumber - 1)).withStyle(ChatFormatting.AQUA)));
        }
        return voteResult;
    }

    /** Opens the vote menu for a participant. Returns false if there is no vote or the player cannot vote. */
    public boolean openMenu(ServerPlayer player) {
        if (!isActive() || !voters.contains(player.getUUID())) {
            return false;
        }
        LanguageService.Language lang = languageService.getLanguage(player);
        int menuSession = session;
        player.openMenu(new SimpleMenuProvider((containerId, inventory, menuPlayer) -> {
            VoteMenu menu = new VoteMenu(containerId, inventory, menuSession);
            fillMenu(menu, player);
            openMenus.put(player.getUUID(), menu);
            return menu;
        }, Messages.get(lang, Messages.MessageKey.VOTE_MENU_TITLE)));
        return true;
    }

    public void cancel() {
        closeMenus();
        pendingOpen.clear();
        if (result != null && !result.isDone()) {
            result.completeExceptionally(new CancellationException("Vote cancelled"));
        }
    }

    /** A player who is out of the round no longer votes. */
    public void removeVoter(UUID playerId) {
        if (!voters.remove(playerId)) {
            return;
        }
        votes.remove(playerId);
        pendingOpen.remove(playerId);
        VoteMenu menu = openMenus.remove(playerId);
        ServerPlayer player = getPlayer(playerId);
        if (menu != null && player != null && player.containerMenu == menu) {
            player.closeContainer();
        }
    }

    /** A participant who rejoins during the vote gets the menu back on the next tick. */
    public void onPlayerJoin(ServerPlayer player) {
        if (isActive() && voters.contains(player.getUUID())) {
            pendingOpen.add(player.getUUID());
        }
    }

    public void onPlayerQuit(ServerPlayer player) {
        openMenus.remove(player.getUUID());
        pendingOpen.remove(player.getUUID());
    }

    /** Reopens the menu in the player's new language if it is open. */
    public void updateLanguage(ServerPlayer player) {
        VoteMenu menu = openMenus.get(player.getUUID());
        if (menu != null && isActive() && player.containerMenu == menu) {
            openMenu(player);
        }
    }

    public void sendFailure(ServerPlayer player, VoteResult voteResult) {
        LanguageService.Language lang = languageService.getLanguage(player);
        switch (voteResult) {
            case NOT_ACTIVE -> player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_ACTIVE));
            case NOT_PARTICIPANT -> player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.VOTE_NOT_PARTICIPANT));
            case INVALID_OPTION -> player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.VOTE_INVALID_OPTION, options.size()));
            case OUTDATED -> player.sendSystemMessage(Messages.get(lang, Messages.MessageKey.VOTE_OUTDATED));
            case ACCEPTED -> { }
        }
    }

    private void onMenuClick(ServerPlayer player, VoteMenu menu, int slot) {
        int optionNumber = optionAtSlot(slot);
        if (optionNumber < 0) {
            return;
        }
        if (menu.session != session || !isActive()) {
            player.closeContainer();
            return;
        }
        Integer previous = votes.get(player.getUUID());
        if (previous != null && previous == optionNumber - 1) {
            return;
        }
        VoteResult voteResult = recordVote(player, optionNumber);
        if (voteResult == VoteResult.ACCEPTED) {
            playSound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
        } else {
            sendFailure(player, voteResult);
        }
    }

    private int optionAtSlot(int slot) {
        if (slot == REROLL_SLOT && canReroll()) {
            return REROLL_OPTION;
        }
        for (int i = 0; i < options.size(); i++) {
            if (VoteRules.optionSlot(i, options.size()) == slot) {
                return i + 1;
            }
        }
        return -1;
    }

    private VoteResult recordVote(ServerPlayer player, int optionNumber) {
        if (!isActive()) {
            return VoteResult.NOT_ACTIVE;
        }
        if (!voters.contains(player.getUUID())) {
            return VoteResult.NOT_PARTICIPANT;
        }
        if (optionNumber == REROLL_OPTION ? !canReroll() : optionNumber < 1 || optionNumber > options.size()) {
            return VoteResult.INVALID_OPTION;
        }
        votes.put(player.getUUID(), optionNumber - 1);
        // Finish on the next tick, not from inside a menu click or a command.
        if (allVotersVoted()) {
            finishRequested = true;
        }
        refreshMenus();
        return VoteResult.ACCEPTED;
    }

    private int[] counts() {
        int[] counts = new int[options.size()];
        for (int index : votes.values()) {
            if (index != REROLL_INDEX) {
                counts[index]++;
            }
        }
        return counts;
    }

    private int rerollVotes() {
        int count = 0;
        for (int index : votes.values()) {
            if (index == REROLL_INDEX) {
                count++;
            }
        }
        return count;
    }

    private boolean allVotersVoted() {
        boolean anyOnline = false;
        for (UUID voter : voters) {
            if (getPlayer(voter) == null) {
                continue;
            }
            anyOnline = true;
            if (!votes.containsKey(voter)) {
                return false;
            }
        }
        return anyOnline;
    }

    private void reroll() {
        rerollsLeft--;
        setOptions(nextOptions);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(Messages.get(languageService.getLanguage(player), Messages.MessageKey.VOTE_REROLLED));
        }
        for (UUID voter : voters) {
            ServerPlayer player = getPlayer(voter);
            if (player != null) {
                sendChatOptions(player);
                openMenu(player);
            }
        }
    }

    private void finish() {
        int[] counts = counts();
        if (canReroll() && VoteRules.rerollWins(counts, rerollVotes())) {
            reroll();
            return;
        }
        int winnerIndex = VoteRules.pickWinner(counts, random);
        Item winner = options.get(winnerIndex);
        closeMenus();
        pendingOpen.clear();

        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                LanguageService.Language lang = languageService.getLanguage(player);
                player.sendSystemMessage(resultMessage(lang, winner, counts[winnerIndex]));
            }
            server.sendSystemMessage(resultMessage(languageService.getDefaultLanguage(), winner, counts[winnerIndex]));
        }
        result.complete(winner);
    }

    private Component resultMessage(LanguageService.Language lang, Item winner, int winnerVotes) {
        return Component.empty()
                .append(Messages.get(lang, Messages.MessageKey.VOTE_RESULT))
                .append(itemName(winner).withStyle(ChatFormatting.AQUA))
                .append(Messages.get(lang, Messages.MessageKey.VOTE_RESULT_VOTES, winnerVotes));
    }

    private void fillMenu(VoteMenu menu, ServerPlayer player) {
        ItemStack filler = new ItemStack(Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY));
        filler.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
        for (int slot = 0; slot < MENU_SIZE; slot++) {
            menu.getContainer().setItem(slot, filler.copy());
        }
        updateMenu(menu, player);
    }

    private void updateMenu(VoteMenu menu, ServerPlayer player) {
        LanguageService.Language lang = languageService.getLanguage(player);
        Integer chosen = votes.get(player.getUUID());
        int[] counts = counts();
        for (int i = 0; i < options.size(); i++) {
            boolean isChosen = chosen != null && chosen == i;
            ItemStack item = new ItemStack(options.get(i));
            item.set(DataComponents.CUSTOM_NAME, itemName(options.get(i)).withStyle(style -> style
                    .withColor(isChosen ? ChatFormatting.GREEN : ChatFormatting.AQUA)
                    .withBold(isChosen)
                    .withItalic(false)));
            item.set(DataComponents.LORE, new ItemLore(List.of(
                    plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_VOTES, counts[i])),
                    Component.empty(),
                    plain(Messages.get(lang, isChosen ? Messages.MessageKey.VOTE_MENU_YOUR_CHOICE : Messages.MessageKey.VOTE_MENU_CLICK)))));
            if (isChosen) {
                item.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            menu.getContainer().setItem(VoteRules.optionSlot(i, options.size()), item);
        }

        if (canReroll()) {
            boolean isChosen = chosen != null && chosen == REROLL_INDEX;
            ItemStack reroll = new ItemStack(Items.ENDER_PEARL);
            reroll.set(DataComponents.CUSTOM_NAME, Messages.get(lang, Messages.MessageKey.VOTE_REROLL).copy()
                    .withStyle(style -> style.withBold(isChosen).withItalic(false)));
            reroll.set(DataComponents.LORE, new ItemLore(List.of(
                    plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_VOTES, rerollVotes())),
                    plain(Messages.get(lang, Messages.MessageKey.VOTE_REROLL_LEFT, rerollsLeft)),
                    Component.empty(),
                    plain(Messages.get(lang, isChosen ? Messages.MessageKey.VOTE_MENU_YOUR_CHOICE : Messages.MessageKey.VOTE_MENU_CLICK)))));
            if (isChosen) {
                reroll.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            menu.getContainer().setItem(REROLL_SLOT, reroll);
        }

        ItemStack timer = new ItemStack(Items.CLOCK, Math.max(1, Math.min(64, secondsLeft)));
        timer.set(DataComponents.CUSTOM_NAME, plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_TIMER, Math.max(0, secondsLeft))));
        timer.set(DataComponents.LORE, new ItemLore(List.of(plain(Messages.get(lang, Messages.MessageKey.VOTE_MENU_HINT)))));
        menu.getContainer().setItem(TIMER_SLOT, timer);
    }

    private void refreshMenus() {
        for (Map.Entry<UUID, VoteMenu> entry : openMenus.entrySet()) {
            ServerPlayer player = getPlayer(entry.getKey());
            if (player != null) {
                updateMenu(entry.getValue(), player);
            }
        }
    }

    private void closeMenus() {
        for (Map.Entry<UUID, VoteMenu> entry : new ArrayList<>(openMenus.entrySet())) {
            ServerPlayer player = getPlayer(entry.getKey());
            if (player != null && player.containerMenu == entry.getValue()) {
                player.closeContainer();
            }
        }
        openMenus.clear();
    }

    private void sendChatOptions(ServerPlayer player) {
        LanguageService.Language lang = languageService.getLanguage(player);
        MutableComponent line = Component.empty()
                .append(Messages.get(lang, Messages.MessageKey.VOTE_STARTED, durationSeconds));
        for (int i = 0; i < options.size(); i++) {
            line.append(chatButton(itemName(options.get(i)).withStyle(ChatFormatting.AQUA),
                    Messages.get(lang, Messages.MessageKey.VOTE_BUTTON_TOOLTIP), String.valueOf(i + 1)));
        }
        if (canReroll()) {
            line.append(chatButton(Messages.get(lang, Messages.MessageKey.VOTE_REROLL),
                    Messages.get(lang, Messages.MessageKey.VOTE_REROLL_TOOLTIP), "reroll"));
        }
        player.sendSystemMessage(line);
    }

    private Component chatButton(Component label, Component tooltip, String option) {
        String command = "/lootrush vote " + option + " " + session;
        return Component.literal(" ")
                .append(Component.literal("[").withStyle(ChatFormatting.GRAY)
                        .append(label)
                        .append(Component.literal("]").withStyle(ChatFormatting.GRAY))
                        .withStyle(style -> style
                                .withHoverEvent(new HoverEvent.ShowText(tooltip))
                                .withClickEvent(new ClickEvent.RunCommand(command))));
    }

    private ServerPlayer getPlayer(UUID id) {
        return server == null ? null : server.getPlayerList().getPlayer(id);
    }

    private static void playSound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        playSound(player, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), volume, pitch);
    }

    private static void playSound(ServerPlayer player, Holder<SoundEvent> sound, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(sound, SoundSource.MASTER,
                player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
    }

    private static Component plain(Component component) {
        return component.copy().withStyle(style -> style.withItalic(false));
    }

    private static MutableComponent itemName(Item item) {
        return Component.translatable(item.getDescriptionId());
    }

    /** Vanilla 9x3 chest whose slots cannot be taken; clicks on options are votes. */
    private final class VoteMenu extends ChestMenu {
        private final int session;

        private VoteMenu(int containerId, Inventory inventory, int session) {
            super(MenuType.GENERIC_9x3, containerId, inventory, new SimpleContainer(MENU_SIZE), 3);
            this.session = session;
        }

        @Override
        public void clicked(int slotIndex, int buttonNum, ContainerInput containerInput, Player player) {
            if (containerInput == ContainerInput.PICKUP && slotIndex >= 0 && slotIndex < MENU_SIZE
                    && player instanceof ServerPlayer serverPlayer) {
                onMenuClick(serverPlayer, this, slotIndex);
            }
            // Undo whatever the client predicted (picked up item, moved stack).
            sendAllDataToRemote();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slotIndex) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            openMenus.remove(player.getUUID(), this);
        }
    }
}
