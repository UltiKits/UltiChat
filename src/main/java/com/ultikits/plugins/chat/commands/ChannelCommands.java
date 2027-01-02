package com.ultikits.plugins.chat.commands;

import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.abstracts.command.BaseCommandExecutor;
import com.ultikits.ultitools.annotations.ConditionalOnConfig;
import com.ultikits.ultitools.annotations.command.CmdExecutor;
import com.ultikits.ultitools.annotations.command.CmdMapping;
import com.ultikits.ultitools.annotations.command.CmdParam;
import com.ultikits.ultitools.annotations.command.CmdSender;
import com.ultikits.ultitools.annotations.command.CmdTarget;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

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
    private final ChannelPage page;

    @Autowired
    private Messages messages;

    public ChannelCommands(ChannelService channelService, ChannelPage page) {
        this.channelService = channelService;
        this.page = page;
    }

    /** Opens the channel page: /ch. The console gets the help. */
    @CmdMapping(format = "")
    public void onOpen(@CmdSender CommandSender sender) {
        if (sender instanceof Player player) {
            page.open(player);
        } else {
            handleHelp(sender);
        }
    }

    /**
     * Opens the channel page: /ch list
     * 打开频道选择页
     */
    @CmdMapping(format = "list")
    public void onList(@CmdSender CommandSender sender) {
        if (sender instanceof Player player) {
            page.open(player);
        } else {
            messages.send(sender, messages.key("chat.player.only"));
        }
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
        messages.send(sender, page.switchTo((Player) sender, name, Component.text(name)).text());
    }

    @Override
    protected void handleHelp(CommandSender sender) {
        messages.send(sender, messages.key("chat.help.channel.header"));
        messages.send(sender, messages.key("chat.help.channel.open"));
        messages.send(sender, messages.key("chat.help.channel.list"));
        messages.send(sender, messages.key("chat.help.channel.switch"));
    }

    @SuppressWarnings("unused")
    private List<String> getName(Player player) {
        return channelService.getAvailableChannels(player);
    }
}
