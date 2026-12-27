package dev.bebomny.beaverdam.discord.commands;

import dev.bebomny.beaverdam.discord.commands.global.WhitelistSlshCmd;
import dev.bebomny.beaverdam.discord.commands.management.MonitorContainerSlshCmd;
import dev.bebomny.beaverdam.discord.commands.management.UploadTorrentSlshCmd;
import dev.bebomny.beaverdam.discord.listeners.DiscordAutoCompleteListener;
import dev.bebomny.beaverdam.discord.services.DiscordContainerMonitorService;
import dev.bebomny.beaverdam.dockerintegration.DockerCommandApi;
import dev.bebomny.beaverdam.dockerintegration.api.DockerPublishedServer;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.interactions.AutoCompleteQuery;
import net.dv8tion.jda.api.interactions.commands.Command;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.requests.restaction.interactions.AutoCompleteCallbackAction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DiscordSlashCommandAutocompleteTest {

    @Mock
    private DockerCommandApi dockerCommandApi;
    @Mock
    private DiscordContainerMonitorService containerMonitorService;

    @Test
    void whitelistSlshCmdDoesNotQueryDockerInConstructorAndAutocompletesDynamically() {
        WhitelistSlshCmd command = new WhitelistSlshCmd(dockerCommandApi);

        verifyNoInteractions(dockerCommandApi);
        assertThat(command).isInstanceOf(AutoCompletable.class);
        assertThat(command.getOptions())
                .filteredOn(option -> "server".equals(option.getName()))
                .singleElement()
                .extracting(OptionData::isAutoComplete)
                .isEqualTo(true);

        when(dockerCommandApi.getPublishedServers(false)).thenReturn(List.of(
                new DockerPublishedServer("mc-trails-server", "mc1.example.com", true, "Up", "1.20", null),
                new DockerPublishedServer("mc-create-server", "mc2.example.com", true, "Up", "1.20", null),
                new DockerPublishedServer("valheim-server", "vh.example.com", true, "Up", "0.217", null)
        ));

        CommandAutoCompleteInteractionEvent event = mockAutoCompleteEvent("whitelist", "server", "mc-");

        List<Command.Choice> choices = command.handleAutoCompleteInteraction(event);

        assertThat(choices)
                .extracting(Command.Choice::getName)
                .containsExactly("mc-trails-server", "mc-create-server");
    }

    @Test
    void whitelistSlshCmdReturnsEmptyChoicesWhenDockerUnavailable() {
        WhitelistSlshCmd command = new WhitelistSlshCmd(dockerCommandApi);
        when(dockerCommandApi.getPublishedServers(false)).thenThrow(new RuntimeException("Docker socket unavailable"));

        CommandAutoCompleteInteractionEvent event = mockAutoCompleteEvent("whitelist", "server", "");

        assertThat(command.handleAutoCompleteInteraction(event)).isEmpty();
    }

    @Test
    void monitorContainerSlshCmdAutocompletesAllContainersWithFilteringAndMaxChoiceCap() {
        MonitorContainerSlshCmd command = new MonitorContainerSlshCmd(containerMonitorService, dockerCommandApi);

        assertThat(command).isInstanceOf(AutoCompletable.class);
        List<String> containers = IntStream.rangeClosed(1, 30)
                .mapToObj(i -> "mc-server-" + i)
                .toList();
        when(dockerCommandApi.listContainerNames(true)).thenReturn(containers);

        CommandAutoCompleteInteractionEvent event = mockAutoCompleteEvent("monitorcontainer", "container", "mc-server");

        List<Command.Choice> choices = command.handleAutoCompleteInteraction(event);

        assertThat(choices).hasSize(OptionData.MAX_CHOICES);
    }

    @Test
    void autoCompleteListenerDispatchesToMonitorContainerAndWhitelistCommands() {
        WhitelistSlshCmd whitelistCmd = new WhitelistSlshCmd(dockerCommandApi);
        MonitorContainerSlshCmd monitorCmd = new MonitorContainerSlshCmd(containerMonitorService, dockerCommandApi);
        DiscordAutoCompleteListener listener = new DiscordAutoCompleteListener(List.of(whitelistCmd, monitorCmd));

        when(dockerCommandApi.listContainerNames(true)).thenReturn(List.of("beaverdam", "mc-survival"));

        CommandAutoCompleteInteractionEvent event = mockAutoCompleteEvent("monitorcontainer", "container", "surv");
        AutoCompleteCallbackAction callbackAction = mock(AutoCompleteCallbackAction.class);
        when(event.replyChoices(anyCollection())).thenReturn(callbackAction);

        listener.onCommandAutoCompleteInteraction(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Command.Choice>> captor = ArgumentCaptor.forClass(List.class);
        verify(event).replyChoices(captor.capture());
        verify(callbackAction).queue();
        assertThat(captor.getValue())
                .extracting(Command.Choice::getName)
                .containsExactly("mc-survival");
    }

    @Test
    void uploadTorrentSlshCmdFieldIsPrivateFinal() throws NoSuchFieldException {
        Field field = UploadTorrentSlshCmd.class.getDeclaredField("downloaderCommandApi");

        assertThat(Modifier.isPrivate(field.getModifiers())).isTrue();
        assertThat(Modifier.isFinal(field.getModifiers())).isTrue();
    }

    private CommandAutoCompleteInteractionEvent mockAutoCompleteEvent(String commandName, String optionName, String value) {
        CommandAutoCompleteInteractionEvent event = mock(CommandAutoCompleteInteractionEvent.class);
        AutoCompleteQuery query = mock(AutoCompleteQuery.class);
        lenient().when(event.getName()).thenReturn(commandName);
        when(event.getFocusedOption()).thenReturn(query);
        when(query.getName()).thenReturn(optionName);
        when(query.getValue()).thenReturn(value);
        return event;
    }
}
