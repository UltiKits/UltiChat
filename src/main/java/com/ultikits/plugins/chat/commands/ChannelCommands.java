package com.ultikits.plugins.chat.commands;

import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.ConditionalOnConfig;
import com.ultikits.ultitools.annotations.command.CmdExecutor;
import com.ultikits.ultitools.annotations.command.CmdMapping;
import com.ultikits.ultitools.annotations.command.CmdParam;
import com.ultikits.ultitools.annotations.command.CmdSender;
import com.ultikits.ultitools.annotations.command.CmdTarget;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;

/**
 * Channel switching commands for players.
 * 玩家频道切换命令。
 *
 * @author wisdomme
 * @version 1.0.0
 */
@CmdTarget(CmdTarget.CmdTargetType.BOTH)
@CmdExecutor(permission = "ultichat.channel", description = "chat.command.description.channel", alias = {"ch", "channel"})
@ConditionalOnConfig(value = "config/channels.yml", path = "channels.enabled")
public class ChannelCommands extends BaseCommandExecutor {

    private final ChannelService channelService;

    @Autowired
    private Messages messages;

    public ChannelCommands(ChannelService channelService) {
        this.channelService = channelService;
    }

    /** {@code /ch} alone: without this mapping the framework answers "unknown command" before the help. */
    @CmdMapping(format = "")
    public void onBare(@CmdSender CommandSender sender) {
        handleHelp(sender);
    }

    /**
     * List available channels: /ch list
     * 列出可用频道
     */
    @CmdMapping(format = "list")
    public void onList(@CmdSender CommandSender sender) {
        if (!(sender instanceof Player)) {
            messages.send(sender, messages.key("chat.player.only"));
            return;
        }
        Player player = (Player) sender;

        messages.send(sender, messages.key("chat.channel.list.header"));

        List<String> channels = channelService.getAvailableChannels(player);
        if (channels.isEmpty()) {
            return;
        }

        String currentChannel = channelService.getPlayerChannel(player.getUniqueId());

        for (String channelName : channels) {
            String displayName = channelService.getChannelDisplayName(channelName, sender);
            messages.send(sender, messages.key("chat.channel.list.entry"),
                    Arg.component("display", LegacyConfigText.sectionText(displayName)), Arg.string("channel", channelName));
        }

        messages.send(sender, messages.key("chat.channel.current"), Arg.component("display",
                LegacyConfigText.sectionText(channelService.getChannelDisplayName(currentChannel, sender))));
    }

    /**
     * Switch to a channel: /ch <name>
     */
    @CmdMapping(format = "<name>")
    public void onSwitch(
            @CmdSender CommandSender sender,
            @CmdParam(value = "name", suggest = "getName") String name
    ) {
        // Skip conflict with list subcommand
        if ("list".equalsIgnoreCase(name)) {
            return;
        }

        if (!(sender instanceof Player)) {
            messages.send(sender, messages.key("chat.player.only"));
            return;
        }
        Player player = (Player) sender;

        // Check channel exists
        Map<String, Object> channelDef = channelService.getChannelDef(name);
        if (channelDef == null) {
            messages.send(player, messages.key("chat.channel.not.found"), Arg.string("channel", name));
            return;
        }

        // Check permission
        if (!channelService.hasChannelPermission(player, name)) {
            messages.send(player, messages.key("chat.channel.no.permission"), Arg.string("channel", name));
            return;
        }

        channelService.setPlayerChannel(player.getUniqueId(), name);
        String displayName = channelService.getChannelDisplayName(name, player);
        messages.send(player, messages.key("chat.channel.switched"),
                Arg.component("display", LegacyConfigText.sectionText(displayName)));
    }

    @Override
    protected void handleHelp(CommandSender sender) {
        messages.send(sender, messages.key("chat.help.channel.header"));
        messages.send(sender, messages.key("chat.help.channel.list"));
        messages.send(sender, messages.key("chat.help.channel.switch"));
    }

    @SuppressWarnings("unused")
    private List<String> getName(Player player) {
        return channelService.getAvailableChannels(player);
    }
}
