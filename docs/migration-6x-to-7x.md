# Migrating UltiChat from UltiTools 6.x to 7.x

Back up the module JAR and its configuration before upgrading. Upgrade to Paper 26.3, Java 25 and UltiTools-API 7.8.0 or later, then replace the module JAR and restart. Optional PlaceholderAPI integration requires 2.12.3 or later. Existing operator configuration still accepts `&` colour codes; it is not MiniMessage.

Custom values in `lang/en.json` and `lang/zh.json` are not imported. Copy each modified message to `plugins/UltiTools/pluginConfig/UltiTools-Chat/messages/<locale>.yml` using the dotted key below, translate colour codes to MiniMessage and use the corresponding named tags from the bundled catalogue. Apply edits with `/ul reload UltiTools-Chat`. Use `/ul reload` for changes to the framework language settings.

### Chat forwarding

UltiChat listens only to Paper's `AsyncChatEvent`. Paper dispatches `AsyncPlayerChatEvent` first: even a legacy `MONITOR` listener can read a message before UltiChat blocks it. Configure DiscordSRV with `UseModernPaperChatEvent: true` so it uses the modern event and honours cancellation there. Since 4.0.5 a channel's `permission` also decides whether DiscordSRV forwards its chat, with either value of that setting; see [DiscordSRV](../README.md#discordsrv). A forwarding plugin that does not support the modern event is not compatible with this upgrade.

### Built-in configuration text

The text in `config/announcements.yml`, `config/chat.yml`, `config/channels.yml` and `config/autoreply.yml` is no longer rewritten to match the server language. Missing values and exact historical defaults use the recipient's language at runtime. Edited values are used as configured. In `language: auto`, either `server IP` or `服务器IP` triggers the server-address reply, and either `rules` or `规则` triggers the rules reply. In a fixed language, only its keywords match. If either field of an example rule is customised, the entire rule uses the configured values.

The example text under `config/` remains configurable in its original YAML file, not via message overrides. Upgrade does not recode player input as MiniMessage.

| New key | Old Chinese | Old English |
| --- | --- | --- |
| `chat.autoreply.added` | `&a自动回复规则 '{0}' 已添加。` | `&aAuto-reply rule '{0}' added.` |
| `chat.autoreply.removed` | `&a自动回复规则 '{0}' 已移除。` | `&aAuto-reply rule '{0}' removed.` |
| `chat.autoreply.not.found` | `&c未找到规则 '{0}'。` | `&cRule '{0}' not found.` |
| `chat.autoreply.exists` | `&c规则 '{0}' 已存在。` | `&cRule '{0}' already exists.` |
| `chat.autoreply.invalid.name` | `&c规则名不能包含 '.'：配置文件会把 '{0}' 拆成两个键，规则将不再生效。请换一个不含 '.' 的名称。` | `&cA rule name cannot contain '.': the configuration file would split '{0}' into two keys, and the rule would stop working. Choose a name without '.'.` |
| `chat.autoreply.keyword.set` | `&a规则 '{0}' 的关键词已设置为 '{1}'。` | `&aRule '{0}' keyword set to '{1}'.` |
| `chat.autoreply.save.failed` | `&c规则 '{0}' 保存失败，更改已回滚。请查看服务器日志。` | `&cRule '{0}' could not be saved; the change was rolled back. See the server log.` |
| `chat.autoreply.not.saved.refused` | `&c规则 '{0}' 未保存：{1}。更改已回滚；请按服务器日志的提示修正 config/autoreply.yml，然后重新执行该命令。` | `&cRule '{0}' was not saved: {1}. The change was rolled back; fix config/autoreply.yml as the server log says, then run the command again.` |
| `chat.autoreply.not.in.file` | `&c规则 '{0}' 在 config/autoreply.yml 中没有 keyword 行（该规则或它的 keyword 行已被手动删除，或该规则本来就没有），因此未保存任何内容。请执行 /uchat reload 载入文件的当前内容；没有 keyword 行的规则需要手动补上这一行。` | `&cRule '{0}' has no keyword line in config/autoreply.yml (the rule or its keyword line was deleted by hand, or the rule never had one), so nothing was saved. Run /uchat reload to load the file as it is now; a rule without a keyword line needs the line added by hand.` |
| `chat.log.autoreply.not.saved.refused` | `自动回复规则 '{RULE}' 未保存，更改已回滚。{REASON}` | `Auto-reply rule '{RULE}' was not saved; the change was rolled back. {REASON}` |
| `chat.autoreply.not.applied` | `&c对规则 '{0}' 的更改未生效：保存时面板替换了自动回复规则。请重新执行该命令。` | `&cThe change to rule '{0}' did not take effect: the panel replaced the auto-reply rules while it was being saved. Run the command again.` |
| `chat.autoreply.list.header` | `&6===== 自动回复规则 =====` | `&6===== Auto-Reply Rules =====` |
| `chat.autoreply.list.entry` | `&7- &f{0} &7-> &f{1} &7[{2}] &7=> &f{3}` | `&7- &f{0} &7-> &f{1} &7[{2}] &7=> &f{3}` |
| `chat.autoreply.list.empty` | `&7没有配置自动回复规则。` | `&7No auto-reply rules configured.` |
| `chat.channel.switched` | `&a已切换到频道: {0}` | `&aSwitched to channel: {0}` |
| `chat.channel.no.permission` | `&c你没有频道 {0} 的权限。` | `&cYou don't have permission for channel {0}.` |
| `chat.channel.not.found` | `&c频道 '{0}' 不存在。` | `&cChannel '{0}' not found.` |
| `chat.channel.removed.moved` | `&e频道 '{0}' 已不存在，你现在位于频道: {1}` | `&eThe channel '{0}' no longer exists. You are now in channel: {1}` |
| `chat.channel.list.header` | `&6===== 聊天频道 =====` | `&6===== Chat Channels =====` |
| `chat.channel.list.entry` | `&7- {0} &7({1})` | `&7- {0} &7({1})` |
| `chat.channel.current` | `&7当前频道: {0}` | `&7Current channel: {0}` |
| `chat.spam.cooldown` | `&c请稍等再发送消息。` | `&cPlease wait before sending another message.` |
| `chat.spam.duplicate` | `&c请勿重复发送消息！` | `&cStop sending duplicate messages!` |
| `chat.spam.caps` | `&c请减少大写字母的使用。` | `&cPlease reduce the amount of uppercase letters.` |
| `chat.spam.auto.muted` | `&c你已被禁言 {0} 秒。` | `&cYou have been muted for {0} seconds.` |
| `chat.spam.auto.mute.remaining` | `&c你还被禁言 {0} 秒。` | `&cYou are muted for another {0} seconds.` |
| `chat.log.placeholder.registration.failed` | `UltiChat：PlaceholderAPI 拒绝注册 ultichat 扩展，频道占位符不可用。请检查 PlaceholderAPI 的注册监听器，然后重启服务器。` | `UltiChat: PlaceholderAPI refused the ultichat expansion registration; channel placeholders are unavailable. Check PlaceholderAPI registration listeners, then restart the server.` |
| `chat.config.reloaded` | `&aUltiChat 配置已重新加载。` | `&aUltiChat configuration reloaded.` |
| `chat.config.reload.warning` | `&e配置警告：{0}。详情请查看服务器日志。` | `&eConfiguration warnings: {0}. See the server log for details.` |
| Retired (UltiChat no longer writes translated defaults back) | `未写回：{0}` | `not written: {0}` |
| `chat.config.reload.warning.fallback` | `回退：{0}` | `fallback: {0}` |
| `chat.config.reload.warning.disabled` | `已禁用：{0}` | `disabled: {0}` |
| `chat.config.reload.warning.more` | `另有 {0} 项` | `and {0} more` |
| `chat.config.reload.partial` | `&eUltiChat 仅部分重新加载；未重新加载：{0}` | `&eUltiChat reloaded partially; not reloaded: {0}` |
| `chat.config.reload.failed` | `&cUltiChat 重新加载失败：{0}` | `&cUltiChat could not be reloaded: {0}` |
| `chat.command.description.channel` | `频道命令` | `Channel commands` |
| `chat.command.description.admin` | `UltiChat 管理命令` | `UltiChat admin commands` |
| `chat.player.only` | `此命令只能由玩家使用。` | `This command can only be used by players.` |
| `chat.help.channel.header` | `=== 频道命令 ===` | `=== Channel Commands ===` |
| `chat.help.channel.list` | `列出可用频道` | `List available channels` |
| `chat.help.channel.switch` | `切换到某个频道` | `Switch to a channel` |
| `chat.help.admin.header` | `=== UltiChat 管理命令 ===` | `=== UltiChat Admin Commands ===` |
| `chat.help.admin.reload` | `重载配置` | `Reload configs` |
| `chat.help.admin.autoreply.list` | `列出自动回复规则` | `List auto-reply rules` |
| `chat.help.admin.autoreply.add` | `添加规则` | `Add rule` |
| `chat.help.admin.autoreply.setkeyword` | `设置规则的关键词` | `Set a rule's keyword` |
| `chat.help.admin.autoreply.remove` | `删除规则` | `Remove rule` |
| `chat.log.autoreply.save.failed` | `修改自动回复规则 '{RULE}' 后无法保存 config/autoreply.yml；该更改已回滚` | `Could not save config/autoreply.yml after changing auto-reply rule '{RULE}'; the change has been rolled back` |
| `chat.log.channel.format.missing.both` | `UltiChat：{FILE} 为频道 '{CHANNEL}' 设置了格式 "{FORMAT}"，当前版本会应用它，因此该频道的聊天行既不显示发送者名字，也不显示消息内容。修复方法：在格式中加入 {player} 或 {displayname}，并加入 {message}；或删除该格式以使用全局聊天格式（UltiKits/UltiChat#16）。` | `UltiChat: {FILE} gives channel '{CHANNEL}' the format "{FORMAT}", which this version applies, so that channel's chat lines show no sender name and no message text. To fix it, add {player} or {displayname}, and add {message} to the format, or remove the format to use the global chat format (UltiKits/UltiChat#16).` |
| `chat.log.channel.format.missing.sender` | `UltiChat：{FILE} 为频道 '{CHANNEL}' 设置了格式 "{FORMAT}"，当前版本会应用它，因此该频道的聊天行不显示发送者名字。修复方法：在格式中加入 {player} 或 {displayname}；或删除该格式以使用全局聊天格式（UltiKits/UltiChat#16）。` | `UltiChat: {FILE} gives channel '{CHANNEL}' the format "{FORMAT}", which this version applies, so that channel's chat lines show no sender name. To fix it, add {player} or {displayname} to the format, or remove the format to use the global chat format (UltiKits/UltiChat#16).` |
| `chat.log.channel.format.missing.message` | `UltiChat：{FILE} 为频道 '{CHANNEL}' 设置了格式 "{FORMAT}"，当前版本会应用它，因此该频道的聊天行不显示消息内容。修复方法：在格式中加入 {message}；或删除该格式以使用全局聊天格式（UltiKits/UltiChat#16）。` | `UltiChat: {FILE} gives channel '{CHANNEL}' the format "{FORMAT}", which this version applies, so that channel's chat lines show no message text. To fix it, add {message} to the format, or remove the format to use the global chat format (UltiKits/UltiChat#16).` |
| `chat.log.unusable.value` | `UltiChat：{FILE} 将 '{KEY}' 设为 "{VALUE}"，本模块无法使用该值，因此改用默认值 {DEFAULT}。请更正该值并执行 /uchat reload。` | `UltiChat: {FILE} sets '{KEY}' to "{VALUE}", which this module cannot use, so it uses {DEFAULT}, the default, instead. Correct the value and run /uchat reload.` |
| `chat.log.default.channel.undefined` | `UltiChat：{FILE} 将 'channels.default-channel' 设为 "{CHANNEL}"，但 'channels.channels' 下没有定义该名称的频道，因此新玩家改为进入频道 '{USED}'（若 global 不需要权限则用 global，否则用文件中第一个不需要权限的频道）。请在其中定义 '{CHANNEL}'，或将 'channels.default-channel' 设为已定义的频道，然后执行 /uchat reload（UltiKits/UltiChat#44）。` | `UltiChat: {FILE} sets 'channels.default-channel' to "{CHANNEL}", but no channel of that name is defined under 'channels.channels', so new players are placed in channel '{USED}' instead (global if it needs no permission, otherwise the first channel in the file that needs none). Define '{CHANNEL}' there, or set 'channels.default-channel' to a defined channel, then run /uchat reload (UltiKits/UltiChat#44).` |
| `chat.log.default.channel.none.defined` | `UltiChat：{FILE} 将 'channels.default-channel' 设为 "{CHANNEL}"，但 'channels.channels' 没有定义任何所有玩家都能加入的频道（即不需要权限的频道），因此新玩家都被放进这一个未定义的频道 '{CHANNEL}'，该频道内的聊天不按范围或世界过滤。请在其中定义一个不需要权限的频道，然后执行 /uchat reload（UltiKits/UltiChat#44）。` | `UltiChat: {FILE} sets 'channels.default-channel' to "{CHANNEL}", but 'channels.channels' defines no channel that every player may join (one without a permission), so new players are all placed in the one undefined channel '{CHANNEL}', and chat in it is not filtered by range or world. Define a channel without a permission there, then run /uchat reload (UltiKits/UltiChat#44).` |
| `chat.log.autoreply.unknown.mode` | `UltiChat：{FILE} 为自动回复规则 '{RULE}' 设置的匹配模式 "{VALUE}" 不是 contains、exact 或 regex，因此该规则按默认的 contains 匹配。请更正模式并执行 /uchat reload。` | `UltiChat: {FILE} gives auto-reply rule '{RULE}' the mode "{VALUE}", which is not contains, exact or regex, so the rule matches as contains, the default. Correct the mode and run /uchat reload.` |
| `chat.log.autoreply.invalid.regex` | `UltiChat：{FILE} 为自动回复规则 '{RULE}' 设置的正则表达式 "{VALUE}" 无效（{ERROR}），因此该规则永远不会触发。请更正后执行 /uchat reload。` | `UltiChat: {FILE} gives auto-reply rule '{RULE}' the regular expression "{VALUE}", which is not valid ({ERROR}), so the rule never fires. Correct it and run /uchat reload.` |
| `chat.log.duplicate.window.applied` | `UltiChat：{FILE} 将 'anti-spam.duplicate-window' 设为 {SECONDS} 秒，当前版本会应用该值：一条重复消息只有在其先前副本不超过 {SECONDS} 秒时才算重复。在此版本之前该设置被忽略，无论相隔多久重复都会计数，因此现在的重复检测比升级前更宽松。要恢复之前的重复计数规则，请将其设为 {DEFAULT}（新的默认值：不按窗口过期，但玩家 24 小时未发消息后其重复记录会被清除）并执行 /uchat reload（UltiKits/UltiChat#14）。` | `UltiChat: {FILE} sets 'anti-spam.duplicate-window' to {SECONDS} seconds, and this version applies it: a repeated message now counts as a duplicate only while its earlier copies are at most {SECONDS} seconds old. Before this version the setting was ignored and repeats counted however far apart they were sent, so duplicate detection is now more permissive than before the upgrade. To restore the previous duplicate-counting rule, set it to {DEFAULT} (the new default: no window-based expiry, but a player's duplicate history is cleared after 24 hours without messages) and run /uchat reload (UltiKits/UltiChat#14).` |
| `chat.removed.key.warning` | `UltiChat：{FILE} 仍包含 '{KEY}'，当前版本已不再读取该键。{REASON} 从文件中删除该键即可消除此警告。` | `UltiChat: {FILE} still contains '{KEY}', which this version no longer reads. {REASON} Delete the key from the file to silence this warning.` |
| `chat.removed.key.reason.mute.duration` | `旧版本中无论该键写的是什么，玩家都从未被自动禁言（UltiKits/UltiChat#15）。该旧键仍然不生效。要主动启用自动禁言，请改用 anti-spam.auto-mute.enabled 与 anti-spam.auto-mute.duration（UltiKits/UltiChat#30）。` | `Earlier versions never muted players automatically, whatever this key said (UltiKits/UltiChat#15). This old key still has no effect. To opt in to automatic muting, use anti-spam.auto-mute.enabled and anti-spam.auto-mute.duration instead (UltiKits/UltiChat#30).` |
| `Configuration default (not a message override)` | `&6[公告] &f` | `&6[Announcement] &f` |
| `Configuration default (not a message override)` | `欢迎！输入 /help 获取帮助。<br>请遵守服务器规则！` | `Welcome! Type /help for assistance.<br>Please follow server rules!` |
| `Configuration default (not a message override)` | `&e欢迎来到服务器！` | `&eWelcome to the server!` |
| `Configuration default (not a message override)` | `&6欢迎！\|\|&7祝你玩得愉快` | `&6Welcome!\|\|&7Enjoy your stay` |
| `Configuration default (not a message override)` | `&a[+] &e%player_name% &7加入了服务器` | `&a[+] &e%player_name% &7joined the server` |
| `Configuration default (not a message override)` | `&c[-] &e%player_name% &7离开了服务器` | `&c[-] &e%player_name% &7left the server` |
| `Configuration default (not a message override)` | `&7========================================<br>&6欢迎，&e%player_name%&6！<br>&7在线：&f%online_players%&7/&f%max_players%<br>&7========================================` | `&7========================================<br>&6Welcome, &e%player_name%&6!<br>&7Online: &f%online_players%&7/&f%max_players%<br>&7========================================` |
| `Configuration default (not a message override)` | `&6欢迎回来` | `&6Welcome Back` |
| `Configuration default (not a message override)` | `&6欢迎新玩家 &e%player_name%&6！` | `&6Welcome new player &e%player_name%&6!` |
| `Configuration default (not a message override)` | `&f[全局]` | `&f[Global]` |
| `Configuration default (not a message override)` | `&a[本地]` | `&a[Local]` |
| `Configuration default (not a message override)` | `&c[管理]` | `&c[Staff]` |
| `Configuration default (not a message override)` | `服务器IP` | `server IP` |
| `Configuration default (not a message override)` | `服务器地址：play.example.com` | `Server address: play.example.com` |
| `Configuration default (not a message override)` | `规则` | `rules` |
| `Configuration default (not a message override)` | `请输入 /rules 查看服务器规则。` | `Please check /rules for server rules.` |
| Retired (UltiChat no longer writes translated defaults back) | `log_config_text_save_failed` | `could not save {FILE} after writing its built-in text` |
