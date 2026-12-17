package net.dagger.randomitemminigame.service;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandServiceTest {

    private CommandSender mockSender(boolean admin) {
        CommandSender sender = Mockito.mock(CommandSender.class, Mockito.withSettings().strictness(Strictness.LENIENT));
        Mockito.when(sender.hasPermission(CommandService.ADMIN_PERMISSION)).thenReturn(admin);
        return sender;
    }

    private static CommandService serviceCounting(AtomicInteger start, AtomicInteger stop, AtomicInteger status,
            AtomicInteger skip, AtomicInteger debug, AtomicInteger role, AtomicInteger lang,
            AtomicInteger banlist, AtomicInteger vote) {
        return new CommandService(
                new LanguageService(),
                sender -> start.incrementAndGet(),
                sender -> stop.incrementAndGet(),
                sender -> status.incrementAndGet(),
                sender -> skip.incrementAndGet(),
                sender -> debug.incrementAndGet(),
                args -> role.incrementAndGet(),
                args -> lang.incrementAndGet(),
                args -> banlist.incrementAndGet(),
                args -> vote.incrementAndGet(),
                List::of
        );
    }

    @Test
    void dispatchesKnownSubcommands() {
        AtomicInteger startCalled = new AtomicInteger();
        AtomicInteger stopCalled = new AtomicInteger();
        AtomicInteger statusCalled = new AtomicInteger();
        AtomicInteger skipCalled = new AtomicInteger();
        AtomicInteger debugCalled = new AtomicInteger();
        AtomicInteger roleCalled = new AtomicInteger();
        AtomicInteger langCalled = new AtomicInteger();
        AtomicInteger banlistCalled = new AtomicInteger();
        AtomicInteger voteCalled = new AtomicInteger();

        CommandService service = serviceCounting(startCalled, stopCalled, statusCalled, skipCalled, debugCalled,
                roleCalled, langCalled, banlistCalled, voteCalled);

        CommandSender sender = mockSender(true);
        Command command = Mockito.mock(Command.class);

        assertTrue(service.execute(sender, command, "lr", new String[]{"start"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"stop"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"status"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"skip"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"debug"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"role", "player"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"lang", "ru"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"banlist"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"vote", "1"}));

        assertEquals(1, startCalled.get());
        assertEquals(1, stopCalled.get());
        assertEquals(1, statusCalled.get());
        assertEquals(1, skipCalled.get());
        assertEquals(1, debugCalled.get());
        assertEquals(1, roleCalled.get());
        assertEquals(1, langCalled.get());
        assertEquals(1, banlistCalled.get());
        assertEquals(1, voteCalled.get());
    }

    @Test
    void nonAdminCanOnlyVote() {
        AtomicInteger startCalled = new AtomicInteger();
        AtomicInteger voteCalled = new AtomicInteger();
        AtomicInteger other = new AtomicInteger();

        CommandService service = serviceCounting(startCalled, other, other, other, other, other, other, other, voteCalled);

        CommandSender sender = mockSender(false);
        Command command = Mockito.mock(Command.class);

        assertTrue(service.execute(sender, command, "lr", new String[]{"start"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"banlist", "add", "DIRT"}));
        assertTrue(service.execute(sender, command, "lr", new String[]{"vote"}));

        assertEquals(0, startCalled.get());
        assertEquals(0, other.get());
        assertEquals(1, voteCalled.get());
    }

    @Test
    void tabCompleteReturnsCoreSubcommandsForAdmin() {
        AtomicInteger unused = new AtomicInteger();
        CommandService service = serviceCounting(unused, unused, unused, unused, unused, unused, unused, unused, unused);

        List<String> result = service.onTabComplete(mockSender(true), Mockito.mock(Command.class), "lr", new String[]{"s"});

        assertTrue(result.contains("start"));
        assertTrue(result.contains("stop"));
    }

    @Test
    void tabCompleteShowsOnlyVoteForPlayers() {
        AtomicInteger unused = new AtomicInteger();
        CommandService service = serviceCounting(unused, unused, unused, unused, unused, unused, unused, unused, unused);

        List<String> result = service.onTabComplete(mockSender(false), Mockito.mock(Command.class), "lr", new String[]{""});

        assertEquals(List.of("vote"), result);
        assertFalse(result.contains("start"));
    }
}
