# UltiChat

[![UltiTools-API](https://img.shields.io/badge/UltiTools--API-7.15.0-blue)](https://github.com/UltiKits/UltiTools-Reborn)

智能聊天管理模块 / Smart Chat Management Module

需要 UltiTools-API 7.15.0 或更高版本；如使用 PlaceholderAPI，请安装 2.12.3 或更高版本。

Requires UltiTools-API 7.15.0 or later (`api-version: 71500`). Optional PlaceholderAPI integration requires version 2.12.3 or later.

从 UltiEssentials 提取的独立聊天功能模块，提供自动回复、聊天格式、公告广播、频道系统等 8 大功能。

Standalone chat module extracted from UltiEssentials with 8 features: auto-reply, chat format, announcements, channels, mentions, anti-spam, join/quit messages, and custom emojis.

### 从 6.x 升级 / Upgrading from 6.x

Back up the module JAR and configuration before upgrading. Existing configuration still accepts `&` colours and legacy mention sound names. Custom `lang/` entries are not imported automatically: use the [message key table](docs/migration-6x-to-7x.md) to copy your customised entries to `plugins/UltiTools/pluginConfig/UltiTools-Chat/messages/<locale>.yml` and convert them to MiniMessage. Restart after replacing the JAR; use `/ul reload UltiTools-Chat` when editing message overrides.

UltiChat handles chat only on Paper's `AsyncChatEvent`. Paper dispatches the legacy `AsyncPlayerChatEvent` first, so legacy forwarding plugins can read a message before UltiChat's anti-spam check blocks it. Set `UseModernPaperChatEvent: true` in DiscordSRV so that it does not forward blocked messages; [channel permissions](#discordsrv) apply with either setting. Forwarders that do not support the modern event are incompatible.

UltiChat 仅处理 Paper 的 `AsyncChatEvent`。Paper 先派发旧版 `AsyncPlayerChatEvent`，监听旧事件的转发插件可能在 UltiChat 拦截刷屏消息前读到它。请在 DiscordSRV 设置 `UseModernPaperChatEvent: true`，它才不会转发被拦截的消息；[频道权限](#discordsrv)在两种设置下都生效。不支持现代聊天事件的转发插件不兼容。

Built-in texts display in each recipient's language without rewriting your settings. The two example auto-replies accept both English and Chinese keywords under `language: auto`; a fixed language accepts only its own keywords. If you edit either the keyword or response, the whole rule uses the values you set.

## 功能 / Features

| 功能 | Feature | 说明 |
|------|---------|------|
| 智能自动回复 | Auto-Reply | 关键词匹配（精确/包含/正则），多行回复，冷却时间 |
| 聊天格式 | Chat Format | 自定义前缀/后缀，颜色代码，PlaceholderAPI |
| 入退消息 | Join/Quit | 自定义入服/退服消息，首次入服奖励，欢迎标题 |
| 定时广播 | Broadcasts | 聊天/Boss栏/标题三种广播，轮播消息 |
| @提及 | Mentions | @玩家名高亮提示+音效 |
| 聊天频道 | Channels | 全局/本地/自定义频道，范围限制，权限控制 |
| 防刷屏 | Anti-Spam | 冷却时间/重复检测/大写限制，按权限豁免 |
| 自定义表情 | Emojis | `:shortcode:` 替换为自定义文本/颜色，颜色只作用于表情本身 |

## 命令 / Commands

### 管理命令 / Admin Commands

| 命令 | 权限 | 说明 |
|------|------|------|
| `/uchat reload` | `ultichat.admin` | 重载配置 / Reload configs |
| `/uchat autoreply list` | `ultichat.admin` | 列出自动回复规则 / List auto-reply rules |
| `/uchat autoreply add <name> <response...>` | `ultichat.admin` | 添加规则（回复可为一句话）/ Add rule (the response may be a sentence) |
| `/uchat autoreply setkeyword <name> <keyword...>` | `ultichat.admin` | 修改规则关键词（可为词组）/ Change a rule's keyword (may be a phrase) |
| `/uchat autoreply remove <name>` | `ultichat.admin` | 移除规则 / Remove rule |

### 频道命令 / Channel Commands

| 命令 | 权限 | 说明 |
|------|------|------|
| `/ch`, `/ch list` | `ultichat.channel` | 打开频道选择页，点一下切换 / Open the channel page, click to switch |
| `/ch <name>` | `ultichat.channel` | 切换频道 / Switch channel |

## 配置 / Configuration

配置文件位于插件数据目录 `config/` 下：

| 文件 | 说明 |
|------|------|
| `config/chat.yml` | 聊天格式、@提及、入退消息、反刷屏 |
| `config/autoreply.yml` | 自动回复规则（关键词、匹配模式、回复内容、冷却） |
| `config/channels.yml` | 频道定义（显示名、范围、权限、跨世界、可选的频道格式） |
| `config/announcements.yml` | 定时广播（聊天/Boss栏/标题，消息列表，间隔秒数，默认 300 / 60 / 600；`/ul reload` 即生效） |
| `config/emojis.yml` | 表情开关与自定义表情映射（值里可写颜色代码，如 `":heart:": "&c❤"`） |

### 自动回复示例 / Auto-Reply Example

```yaml
autoreply:
  enabled: true
  cooldown: 5             # 全局冷却（秒）/ global cooldown (seconds)
  rules:
    greeting:
      keyword: "你好"
      mode: contains      # exact / contains / regex
      case-sensitive: false
      response:
        - "&a欢迎来到服务器！"
        - "&7输入 /help 查看帮助"
      commands:           # 可选，以控制台身份执行 / optional, run as the console
        - "say 欢迎 {player}"
      permission: ""
```

`keyword` 为空或只有空格的规则不会触发；`response` 写了空文字（如 `""`）、又没有 `commands` 的规则也不会。控制台会写明是哪条规则，
`/uchat reload` 也会列出位置；文件不会被改动，其他规则照常。
没有写 `response`、冒号后面留空或写成 `[]` 的规则不算在内：它仍会触发并开始冷却，但不发送回复，控制台也不提示。
`response` 没有文字、但写了 `commands` 的规则照常触发：只执行命令，不发送空行。
A rule with an empty or blank `keyword` never triggers, and neither does one whose `response` is an empty text, such as
`""`, and that has no `commands`. The console names the rule and `/uchat reload` lists its place; the file is not changed and the other rules
keep working.
This does not cover a rule without `response`, with nothing after the colon, or with `[]`: it still triggers and starts
the cooldown, but sends no reply, and the console does not name it.
A rule whose `response` has no text but that has `commands` still triggers: it runs the commands and sends no empty line.

规则匹配后立即开始冷却。UltiChat 等两刻（通常约 0.1 秒）让提问先显示，再发送回复，最后执行命令。
玩家提问后几乎立刻下线时，命令仍会执行，但针对该玩家的命令可能因找不到人而不生效。4.0.7 将命令推迟到提问后约 0.1 秒执行，因此比以前更容易遇到这种情况。服务器严重卡顿时，回复仍可能先于提问显示。
The cooldown starts when the rule matches. UltiChat waits two ticks (usually about 0.1 seconds) to let the question appear,
then sends the reply and runs the commands.
If the player disconnects immediately after asking, commands still run, but a command targeting that player may fail to find them and have no effect.
This is more likely in 4.0.7 because commands now run about 0.1 seconds after the question.
Under heavy server load, the reply may still appear before the question.

`response` 和 `commands` 都可以写成列表，也可以只写一个值：`commands: "say hello"` 会执行一次。
Both `response` and `commands` take a list or a single value: `commands: "say hello"` runs once.

`response` 和 `commands` 里的文字请加引号：不带引号的 `007` 会被 YAML 读成 `7`，`yes` 会读成 `true`，`12:30` 会读成 `750`；
有不带引号的日期（如 `2026-12-25`）时，整个列表都不会生效，控制台会有警告。
Put quotes around the texts in `response` and `commands`: YAML reads an unquoted `007` as `7`, `yes` as `true` and
`12:30` as `750`. An unquoted date, such as `2026-12-25`, drops the whole list, with a warning in the console.

不带引号、又含有冒号加空格的文字（如 `- say hi: there`）会被 YAML 读成键值对，不是文字。这一条不会发送或执行，其余条目照常；
启动和重载时，控制台会写明是哪条规则的哪一条，`/uchat reload` 也会列出位置。加上引号即可：`- "say hi: there"`。
YAML reads an unquoted text that holds a colon followed by a space, such as `- say hi: there`, as a key and a value, not
as text. That item is neither sent nor run; the others are. The console names the rule and the item at startup and on
every reload, and `/uchat reload` lists where it is. Put quotes around it: `- "say hi: there"`.

### 频道示例 / Channel Example

```yaml
channels:
  enabled: true
  default-channel: global
  channels:
    global:
      display-name: "&f[全局]"
      permission: ""
      range: -1
      cross-world: true
      # 不设 format 时：chat.yml 的 chat.format 前加频道显示名
      # Without format: chat.yml's chat.format with the display name in front
    local:
      display-name: "&a[本地]"
      # 可选：频道自己的格式，{display} = 频道显示名（需 chat.format-enabled: true）
      # Optional: the channel's own format, {display} = display name (needs chat.format-enabled: true)
      format: "{display} &f{player}&7: {message}"
      permission: ""
      range: 100
      cross-world: false
```

`chat.format` 和频道格式可用 `{player}`、`{displayname}`、`{message}` 和 `{world}`（发送者所在世界）；`{world}` 无需 PlaceholderAPI。
`chat.format` and channel formats accept `{player}`, `{displayname}`, `{message}` and `{world}` (the sender's world); `{world}` needs no PlaceholderAPI.

玩家失去所在频道的权限后，在发送消息或本应收到消息时会被移到默认频道，并收到一次提示；正在发送的那条消息不会发出，
权限恢复后也不会自动换回。默认频道需要该玩家没有的权限时，改用其可用的 `global`，否则用文件中第一个可用的频道
（进服时，以及所在频道被删除后重载时，同样如此）；没有任何可用频道的玩家不能收发频道消息。
A player who loses the permission of their channel is moved to the default channel, and told once, when they send a
message or would receive one. The message being sent is not delivered, and regaining the permission does not move the
player back. If the default channel needs a permission the player lacks, `global` is used if they may use it, otherwise
the first channel in the file they may use (also on joining, and on a reload that removes their channel). A player who may use no channel can neither send nor
receive channel chat.

#### DiscordSRV

安装 DiscordSRV（1.26.0 或更高的 1.x 版本）时，频道的 `permission` 也决定聊天是否转发到 Discord，无需另外设置：

- 频道设了 `permission`（如出厂的 `staff`）：不转发，不论谁发言。
- 频道没有 `permission` 或留空（如出厂的 `global`、`local`）：照常转发。想继续转发某个频道，请去掉它的 `permission`。
- `channels.enabled: false`：全部照常转发。
- 无法确定消息属于哪个频道，或该频道已没有定义：不转发。

以发言时所在的频道为准，之后退出或重载配置都不影响。说完在同一瞬间就切换频道时，服务器可能先处理切换，这条消息就按新频道算，
游戏内显示和转发都以新频道为准。

离开不转发的频道后约 1 秒内，该玩家在其他频道的发言也不转发；这期间每发一条，从那一条起重新计算。这 1 秒不影响游戏内的聊天。

这只作用于 DiscordSRV 转发的玩家聊天，其他转发插件不受此控制。DiscordSRV 的以下两项功能也不受此控制，请自行检查它们的设置：

- 控制台频道：它同步服务器日志，日志里有所有频道的聊天，请只对可以阅读全部频道的人开放。
- `alerts.yml` 里由聊天事件触发的提醒：它直接读取聊天，不看频道。DiscordSRV 默认没有启用这样的提醒。

With DiscordSRV installed (1.26.0 or later, 1.x), a channel's `permission` also decides whether its chat is forwarded to
Discord. There is nothing to configure:

- A channel with a `permission`, such as the shipped `staff`, is not forwarded, whoever speaks.
- A channel without one, or with an empty one, such as the shipped `global` and `local`, is forwarded as before. To keep
  forwarding a channel, remove its `permission`.
- With `channels.enabled: false` everything is forwarded as before.
- A message whose channel cannot be determined, or whose channel is no longer defined, is not forwarded.

The channel is the one the player was in when they spoke; leaving the server or a reload afterwards does not matter. When a
player switches channels in the same instant as they speak, the server may handle the switch first. The message then
counts as spoken in the new channel, both in the game and for forwarding.

For about one second after a player leaves a channel that is not forwarded, what they say in another channel is not
forwarded either; each message sent in that time starts the second again. This second does not affect chat in the game.

This covers the player chat that DiscordSRV forwards; other forwarding plugins are not covered. Neither are two other
features of DiscordSRV, so check their settings yourself:

- The console channel: it copies the server log, which holds the chat of every channel, so open it only to people who may
  read them all.
- Alerts in `alerts.yml` that a chat event triggers: they read the chat directly, whatever the channel. DiscordSRV enables
  no such alert by default.

### 频道选择页 / Channel page

`/ch` 或 `/ch list` 打开频道选择页：列出你有权限加入的频道、消息能传多远，并标出当前频道；带金锁的频道需要权限。点一下就切换，
结果写在页里。每页 8 个频道。没有安装资源包的玩家看到普通对话框，内容相同。`/ch <频道>` 仍然直接切换；控制台不能打开这一页。

`/ch` or `/ch list` opens a page with the channels you have permission to join, how far your messages reach and which
one you are in; a gold lock marks a channel that needs a permission. Click one to switch; the page shows the result.
Each page holds 8 channels. Players without the resource pack get a plain dialog with the same content. `/ch <name>`
still switches directly; the console cannot open the page.

### 表情 / Emojis

表情默认只有管理员（OP）能用。要让普通玩家也能用，请在权限插件里给他们 `ultichat.emoji`，例如 LuckPerms：
`/lp group default permission set ultichat.emoji true`。没有这个权限的玩家输入 `:heart:`，会原样显示 `:heart:`。

Only operators can use emojis by default. To let other players use them, grant `ultichat.emoji` in your permission
plugin, for example with LuckPerms: `/lp group default permission set ultichat.emoji true`. When a player without it types
`:heart:`, the text stays `:heart:`.

## 权限 / Permissions

| 权限 | 说明 |
|------|------|
| `ultichat.admin` | 管理命令；默认仅 OP / Admin commands; operators by default |
| `ultichat.channel` | 频道命令；默认所有玩家 / Channel commands; every player by default |
| `ultichat.color` | 在聊天中输入颜色代码；表情映射里的颜色不需要 / Type colour codes in chat; not needed for the colours of an emoji mapping |
| `ultichat.emoji` | 使用自定义表情；默认仅 OP / Emoji shortcodes; operators by default |
| `ultichat.spam.bypass` | 豁免防刷屏 / Bypass anti-spam |
| `ultichat.autoreply.bypass` | 不触发自动回复 / Bypass auto-reply |
| 频道的 `permission` 值 / a channel's `permission` value | 加入并使用该频道（如出厂 staff 频道的 `ultichat.channel.staff`）/ Join and use that channel (e.g. `ultichat.channel.staff` for the shipped staff channel) |

@提及没有权限节点，由 `config/chat.yml` 的 `mentions.enabled` 与 `mentions.self-mention` 控制。
Mentions have no permission node; `mentions.enabled` and `mentions.self-mention` in `config/chat.yml` control them.

## Optional temporary anti-spam mutes / 可选的反刷屏临时禁言

Automatic muting is **off by default**. The first start of this version writes the missing `anti-spam.auto-mute` keys, with the defaults below and `enabled: false`, into your existing `config/chat.yml` without touching your other settings. To opt in, set `anti-spam.auto-mute.enabled: true` there (adjust the other three values if you like), then run `/uchat reload`. After that edit the section reads:

```yaml
  auto-mute:
    enabled: true
    threshold: 3
    window: 60
    duration: 30
```

Cooldown, duplicate and caps refusals each count once. The third refusal in a rolling 60 seconds mutes that UUID for 30 seconds; the boundary is included. Accepted messages do not reset the count. Muted attempts are refused without extending the deadline. Threshold accepts 2–20, window 1–600 seconds and duration 5–600 seconds. The existing `anti-spam.enabled` must also be true.

Strikes and mutes survive reconnects and ordinary config reloads, **not a server restart or module recreation**. Changing the numeric settings resets pending strikes but keeps active deadlines; reloading identical settings changes nothing. Disabling either enable switch and reloading clears auto-mute state, so re-enabling starts empty. Existing cooldown/duplicate history is unaffected.

`ultichat.spam.bypass` exempts both triggering and enforcement. There is no new unmute command: staff can temporarily grant that existing permission for one player, or disable automatic muting and reload to clear all automatic mutes. Revoking bypass before a mute expires restores its enforcement. Only chat handled by UltiChat is muted, not commands or another plugin's private messages. There is no escalation or restart persistence.

An older `anti-spam.mute-duration` key stays ignored and never opts a server in. Existing configuration and customized language files are not replaced; missing notice keys fall back to the jar's catalogue. Muted players see an onset notice and then the remaining seconds rounded up.

自动禁言**默认关闭**。本版本首次启动时，框架会把缺少的 `anti-spam.auto-mute` 各键（取上述默认值，`enabled: false`）写入已有的 `config/chat.yml`，不改动其他设置。要启用，只需把 `anti-spam.auto-mute.enabled` 改为 `true`（其余三项可按需调整），再执行 `/uchat reload`。冷却、重复和大写限制每拦截一条消息计一次；滚动 60 秒内第 3 次触发时禁言 30 秒，恰好位于窗口边界的记录仍计入。合规消息不清空计数，禁言中的尝试不会延长时间。次数范围 2–20，窗口 1–600 秒，禁言 5–600 秒；原有 `anti-spam.enabled` 也必须开启。

记录跨重连和普通配置重载保留，但**不跨服务器重启或模块重新创建**。更改数字配置会清空尚未触发禁言的计数，不改变已有禁言的到期时间；相同配置重载不变。关闭任一启用开关并重载会清空自动禁言记录，重新开启从零开始，原有冷却与重复消息历史不变。`ultichat.spam.bypass` 同时豁免触发和执行；没有新增解除禁言命令，可临时给单个玩家该权限，或关闭自动禁言并重载以清除全部记录。禁言到期前撤回豁免权限会恢复拦截。不影响命令和其他插件的私聊，不递增惩罚，也不持久化到磁盘。旧 `anti-spam.mute-duration` 仍无效，不会作为启用依据；服主配置与语言文件不会被替换，缺少的新提示从 jar 补全。

## PlaceholderAPI expansion / 占位符扩展

When PlaceholderAPI is installed and enabled before UltiChat loads, other plugins can use:

| Placeholder | Value / 值 |
|-------------|------------|
| `%ultichat_channel%` | Current channel ID, e.g. `global` or `local` / 当前频道 ID |
| `%ultichat_channel_display%` | Current channel's display name, with color codes applied, e.g. `[Local]` / 当前频道显示名（含颜色） |

For example, run `/papi parse me %ultichat_channel%` as an online player, switch with
`/ch local`, and parse again: the value changes to `local`. Display names follow the
current `config/channels.yml`, including changes loaded by `/uchat reload` or `/ul reload`.
A player without a tracked assignment gets the same default/fallback channel as chat.
These placeholders are read-only and add no permission nodes or configuration keys.

Known placeholders return empty text without an online player or while `channels.enabled`
is false. Unknown parameters stay unresolved; use the exact lowercase spellings above.
The expansion survives `/papi reload` and is removed when UltiChat unloads. Install or remove
PlaceholderAPI with a server restart, not a runtime plugin-manager reload. UltiChat still
works without PlaceholderAPI. Existing welcome tokens such as `%online_players%` and
`%max_players%` are not renamed to expansion tokens. In the welcome message and title,
`%online_players%` counts the players the joining player can see, that player included.

在 UltiChat 加载前安装并启用 PlaceholderAPI，即可在其他插件中使用上表的占位符。
在线玩家可执行 `/papi parse me %ultichat_channel%`，再用 `/ch local` 切换频道并重新解析，
结果会变为 `local`。显示名随配置重载更新；无在线玩家或关闭频道功能时返回空文本。
占位符只读，不新增权限或配置；`/papi reload` 后仍保留，UltiChat 卸载时移除。
安装或移除 PlaceholderAPI 后请重启服务器；原有欢迎消息中的占位符不改名。
在欢迎消息和欢迎标题里，`%online_players%` 只算进服玩家看得见的玩家（包括自己）。

## 已知限制 / Known Limitations

### Hand-written auto-reply files / 手写的自动回复文件

The auto-reply commands preserve hand-written configuration rather than repairing incomplete or
invalid entries. For these unusual file shapes, edit `config/autoreply.yml` yourself, then run
`/uchat reload` before using the commands again (see [#53](https://github.com/UltiKits/UltiChat/issues/53)):

- **A rule without a `keyword:` line:** it cannot trigger, and `setkeyword` refuses to add its
  first keyword because the command changes only an existing keyword entry. Add the `keyword:`
  line inside that rule by hand; its response and other settings are not rewritten by the command.
- **`autoreply.rules` is not a YAML map:** for example, `rules: not a map`. If a rule is still
  loaded from before that edit, `setkeyword` replies that it has no keyword line, although the
  actual problem is the parent `rules` value. `add` also refuses to write. Restore `rules` to a
  map of rule names and their settings; neither command changes the malformed file.
- **A null placeholder such as `foo: ~`:** it does not define a usable rule, but `add foo` replies
  `Rule 'foo' already exists.` because the name is present in the file. Replace the placeholder
  with a complete rule, or delete that placeholder entry, reload, then use `add foo` to create it.
  The refused `add` leaves the placeholder and its comments unchanged. `/uchat autoreply list` names
  such an entry as having no content, and `/uchat autoreply remove foo` deletes it.

手写的不完整或结构异常配置不会被命令自动修复：规则缺少 `keyword:` 行时请手动补上；
`autoreply.rules` 必须是规则名到规则设置的 YAML 映射（不能写成字符串）；`foo: ~` 占位条目
仍算文件中已存在的名称，请手动补成完整规则，或删除该占位条目后再用 `add` 创建；
`/uchat autoreply list` 会标明这类条目没有内容，也可以用 `/uchat autoreply remove foo` 删除它。
编辑后先运行 `/uchat reload`，再继续使用命令；拒绝写入不会覆盖服主的配置。

### Other limitations / 其他限制

- **频道选择页 / Channel page:** 装了资源包时，频道名不显示颜色和下划线等样式；太长的名字会截断，鼠标悬停可看全名。频道从配置里删除后，
  给玩家的提示写的是频道 id，因为显示名已经不在了。
  With the resource pack, channel names have no colours or styles such as underline. A name that is too long is cut;
  hover over it for the whole name. When a channel is deleted from the configuration, the notice to its players shows
  the channel id, because the display name is gone.
- **删除 `config/autoreply.yml` 之后 / After deleting `config/autoreply.yml`:** 请先执行 `/uchat reload`，再执行 `/uchat autoreply add`。否则文件会被重新创建且只包含新规则，出厂示例规则 `server-ip` 与 `rules-info` 不会恢复。
  Run `/uchat reload` before `/uchat autoreply add`; otherwise the file is recreated holding only the new rule and the shipped `server-ip` and `rules-info` example rules do not come back.

## 构建 / Build

```bash
# 在仓库根目录执行 / run from the repository root
mvn clean package
```

JAR 文件: `target/UltiChat-<version>.jar`

## 测试 / Testing

```bash
# 在仓库根目录执行 / run from the repository root
mvn test
```

746 tests; 97.09% line coverage and 92.29% branch coverage (JaCoCo, `mvn -B -T 1 verify`).

## License / 许可证

Licensed under the [MIT License](LICENSE).
