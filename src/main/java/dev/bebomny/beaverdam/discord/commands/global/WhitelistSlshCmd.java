package dev.bebomny.beaverdam.discord.commands.global;

import com.jagrosh.jdautilities.command.SlashCommand;
import com.jagrosh.jdautilities.command.SlashCommandEvent;
import dev.bebomny.beaverdam.discord.commands.AutoCompletable;
import dev.bebomny.beaverdam.discord.commands.GlobalCommand;
import dev.bebomny.beaverdam.dockerintegration.DockerCommandApi;
import dev.bebomny.beaverdam.dockerintegration.api.DockerPublishedServer;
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
import java.util.regex.Pattern;

@Slf4j
@Component
public class WhitelistSlshCmd extends SlashCommand implements GlobalCommand, AutoCompletable {

    private static final Pattern MINECRAFT_USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_]{3,16}$");

    private final DockerCommandApi dockerCommandApi;

    public WhitelistSlshCmd(DockerCommandApi dockerCommandApi) {
        this.name = "whitelist";
        this.help = "Manage whitelists on minecraft servers";
        this.contexts = new InteractionContextType[]{InteractionContextType.GUILD, InteractionContextType.BOT_DM, InteractionContextType.PRIVATE_CHANNEL};
        this.cooldown = 5;

        this.dockerCommandApi = dockerCommandApi;

        this.options = List.of(
                new OptionData(OptionType.STRING, "username", "Username of the player you want to add", true),
                new OptionData(OptionType.STRING, "server", "Which minecraft server to manage | Default: Trails and Tails", false)
                        .setAutoComplete(true));
    }

    @Override
    protected void execute(SlashCommandEvent event) {
        event.deferReply().queue();

        String playerName = Objects.requireNonNull(event.getOption("username")).getAsString().trim();
        String containerName = event.getOption("server", "mc-trails-server", OptionMapping::getAsString).trim();

        if (!MINECRAFT_USERNAME_PATTERN.matcher(playerName).matches()) {
            event.getHook().sendMessage(
                    "Invalid Minecraft username. Usernames must be 3-16 characters and contain only letters, numbers, and underscores."
            ).queue();
            return;
        }

        try {
            dockerCommandApi.whitelistMinecraftPlayer(containerName, playerName);

            event.getHook().sendMessage("User '" + playerName + "' added to the whitelist on '" + containerName + "'").queue();
        } catch (IllegalArgumentException e) {
            event.getHook().sendMessage(e.getMessage()).queue();
            log.atWarn().log("Rejected whitelist request for container '{}': {}", containerName, e.getMessage());
        } catch (Exception e) {
            event.getHook().sendMessage("Something went wrong, please try again.").queue();
            log.atError().log("Failed to send whitelist command to '{}'", containerName, e);
        }
    }

    @Override
    public List<Command.Choice> handleAutoCompleteInteraction(CommandAutoCompleteInteractionEvent event) {
        if (!"server".equalsIgnoreCase(event.getFocusedOption().getName())) {
            return List.of();
        }

        String query = event.getFocusedOption().getValue().trim().toLowerCase(Locale.ROOT);
        try {
            return dockerCommandApi.getPublishedServers(false)
                    .stream()
                    .map(DockerPublishedServer::containerName)
                    .filter(Objects::nonNull)
                    .filter(name -> query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query))
                    .limit(OptionData.MAX_CHOICES)
                    .map(name -> new Command.Choice(
                            name.substring(0, Math.min(name.length(), Command.Choice.MAX_NAME_LENGTH)),
                            name))
                    .toList();
        } catch (Exception e) {
            log.atWarn().log("Failed to fetch Docker published servers for /whitelist autocomplete: {}", e.getMessage());
            return List.of();
        }
    }

    @Override
    public String getCommandName() {
        return this.name;
    }
}
