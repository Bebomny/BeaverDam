package dev.bebomny.beaverdam.discord.commands.management;

import com.jagrosh.jdautilities.command.SlashCommand;
import com.jagrosh.jdautilities.command.SlashCommandEvent;
import dev.bebomny.beaverdam.discord.commands.AutoCompletable;
import dev.bebomny.beaverdam.discord.commands.ManagementCommand;
import dev.bebomny.beaverdam.discord.services.DiscordContainerMonitorService;
import dev.bebomny.beaverdam.dockerintegration.DockerCommandApi;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.interactions.InteractionContextType;
import net.dv8tion.jda.api.interactions.commands.Command;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Slf4j
@Component
public class MonitorContainerSlshCmd extends SlashCommand implements ManagementCommand, AutoCompletable {

    private final DiscordContainerMonitorService containerMonitorService;
    private final DockerCommandApi dockerCommandApi;

    public MonitorContainerSlshCmd(
            DiscordContainerMonitorService containerMonitorService,
            DockerCommandApi dockerCommandApi) {
        this.name = "monitorcontainer";
        this.help = "Hooks the server output and prints it to the chat";
        this.ownerCommand = true;
        this.contexts = new InteractionContextType[]{InteractionContextType.GUILD};

        this.containerMonitorService = containerMonitorService;
        this.dockerCommandApi = dockerCommandApi;

        this.options = List.of(
                new OptionData(OptionType.STRING, "container", "The name of the container to monitor", true)
                        .setAutoComplete(true),
                new OptionData(OptionType.CHANNEL, "channel", "The channel to send the logs to", true),
                new OptionData(OptionType.STRING, "formatter", "The formatter to use for discord", false),
                new OptionData(OptionType.STRING, "strategy", "The input strategy for bi-directional communication", false),
                new OptionData(OptionType.STRING, "run_as", "User ID to run the commands with", false),
                new OptionData(OptionType.BOOLEAN, "auto_attach", "Whether to start monitoring on startup", false)
        );
    }

    @Override
    protected void execute(SlashCommandEvent event) {
        event.deferReply().queue();

        try {
            String containerName = Objects.requireNonNull(event.getOption("container")).getAsString();
            String channelId = Objects.requireNonNull(event.getOption("channel")).getAsString();
            String formatter = event.getOption("formatter", "DEFAULT_FORMATTER", OptionMapping::getAsString);
            String strategy = event.getOption("strategy", "DEFAULT_STRATEGY", OptionMapping::getAsString);
            String runAs = event.getOption("run_as", "1000", OptionMapping::getAsString);
            boolean autoAttach = event.getOption("auto_attach", false, OptionMapping::getAsBoolean);

            containerMonitorService.registerMonitoredContainer(
                    containerName, channelId, formatter, strategy, runAs, autoAttach);

            event.getHook().sendMessage(
                    String.format("Successfully linked container '%s'.\nLogs will be sent to <#%s> using formatter '%s'.",
                            containerName, channelId, formatter))
                    .queue();
        } catch (Exception e) {
            log.atError().log("Failed to execute /monitorcontainer command", e);
            event.getHook().sendMessage("Failed to setup monitor: " + e.getMessage()).queue();
        }
    }

    @Override
    public List<Command.Choice> handleAutoCompleteInteraction(CommandAutoCompleteInteractionEvent event) {
        if (!"container".equalsIgnoreCase(event.getFocusedOption().getName())) {
            return List.of();
        }

        String query = event.getFocusedOption().getValue().trim().toLowerCase(Locale.ROOT);
        try {
            return dockerCommandApi.listContainerNames(true)
                    .stream()
                    .filter(Objects::nonNull)
                    .filter(name -> name.toLowerCase(Locale.ROOT).contains(query))
                    .limit(OptionData.MAX_CHOICES)
                    .map(name -> new Command.Choice(
                            name.substring(0, Math.min(name.length(), Command.Choice.MAX_NAME_LENGTH)),
                            name))
                    .toList();
        } catch (Exception e) {
            log.atWarn().log("Failed to list Docker containers for /monitorcontainer autocomplete: {}", e.getMessage());
            return List.of();
        }
    }

    @Override
    public String getCommandName() {
        return this.name;
    }
}
