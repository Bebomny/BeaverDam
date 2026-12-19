package dev.bebomny.beaverdam.discord;

import com.jagrosh.jdautilities.command.CommandClient;
import com.jagrosh.jdautilities.command.CommandClientBuilder;
import com.jagrosh.jdautilities.command.SlashCommand;
import dev.bebomny.beaverdam.discord.commands.GlobalCommand;
import dev.bebomny.beaverdam.discord.commands.ManagementCommand;
import dev.bebomny.beaverdam.discord.config.DiscordProperties;
import dev.bebomny.beaverdam.discord.services.JdaFactory;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.OnlineStatus;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.MemberCachePolicy;
import net.dv8tion.jda.api.utils.cache.CacheFlag;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@EnableConfigurationProperties(DiscordProperties.class)
@Slf4j
public class JdaConfig {

    @Bean
    public JdaFactory jdaFactory(
            DiscordProperties discordProperties,
            List<SlashCommand> slashCommands,
            List<ListenerAdapter> listeners) {
        return onReady -> {
            List<SlashCommand> globalCommands = slashCommands.stream()
                    .filter(cmd -> cmd instanceof GlobalCommand)
                    .toList();

            List<SlashCommand> mgmtCommands = slashCommands.stream()
                    .filter(cmd -> cmd instanceof ManagementCommand)
                    .toList();

            DiscordProperties.Bot bot = discordProperties.bot();

            CommandClientBuilder globalCmdBuilder = new CommandClientBuilder();
            globalCmdBuilder.setOwnerId(bot.ownerId());
            globalCmdBuilder.setActivity(null);
            globalCommands.forEach(globalCmdBuilder::addSlashCommand);
            CommandClient globalClient = globalCmdBuilder.build();

            CommandClientBuilder mgmtCmdBuilder = new CommandClientBuilder();
            mgmtCmdBuilder.setOwnerId(bot.ownerId());
            mgmtCmdBuilder.forceGuildOnly(bot.mainGuildId());
            mgmtCmdBuilder.setActivity(null);
            mgmtCommands.forEach(mgmtCmdBuilder::addSlashCommand);
            CommandClient mgmtClient = mgmtCmdBuilder.build();

            JDABuilder builder = JDABuilder.createDefault(bot.token())
                    .setLargeThreshold(50)
                    .enableCache(CacheFlag.VOICE_STATE)
                    .setMemberCachePolicy(
                            MemberCachePolicy.VOICE
                                    .or(MemberCachePolicy.ONLINE)
                                    .and(MemberCachePolicy.lru(100)
                                            .unloadUnless(MemberCachePolicy.VOICE)))
                    .enableIntents(
                            GatewayIntent.MESSAGE_CONTENT,
                            GatewayIntent.GUILD_MEMBERS,
                            GatewayIntent.DIRECT_MESSAGES,
                            GatewayIntent.DIRECT_MESSAGE_TYPING,
                            GatewayIntent.GUILD_VOICE_STATES,
                            GatewayIntent.GUILD_MESSAGES,
                            GatewayIntent.GUILD_PRESENCES)
                    .setStatus(OnlineStatus.ONLINE)
                    .setActivity(Activity.of(Activity.ActivityType.PLAYING, "your mom"))
                    .addEventListeners(
                            globalClient,
                            mgmtClient,
                            new ListenerAdapter() {
                                @Override
                                public void onReady(ReadyEvent event) {
                                    onReady.accept(event.getJDA());
                                }
                            });

            listeners.forEach(builder::addEventListeners);

            return builder.build();
        };
    }
}
