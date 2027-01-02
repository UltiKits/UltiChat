# UltiChat — Feature Inventory

This document catalogues every operator- or player-visible function, command, content item and
configuration key in this repository, as read directly from source. It is an internal reference
for UAT execution and issue reconciliation — the public description of these features lives on
<https://doc.ultikits.com/>. Update this file in the same pull request as any feature change.

## Conventions

- **ID grammar:** `<repo-slug>.<area>.<action>`, dot-separated, every segment lowercase ASCII
  drawn from `[a-z0-9-]`. `<repo-slug>` is the repository name lowercased with no separators —
  `ultichat` here, `ultitools`, `ultiessentials`, and `ultitools-example` for
  `UltiTools-External-Example`. `<area>` is the feature section's slug. `<action>` is the verb.
  A `config` row is the one shape that exceeds three segments and is exempt from the
  lowercase-ASCII rule for its key-path suffix:
  `<repo-slug>.config.<file-stem>.<yml key path>`, the key path keeping its own dots and its own
  casing verbatim from the yml file — a config ID is a citation of the key, not a re-derived slug,
  so lowercasing it would make it un-greppable against its own source line. An ID changes only
  when the feature's identity changes, never on rewording. IDs are unique within a repository.
- **Kind**, exactly these eight values: `command`, `config`, `event`, `gui`, `scheduled`,
  `placeholder`, `persistence`, `gate`. Each maps one-to-one onto a reconciliation-table line.
  This module has no `gui` rows (no GUI page class). It consumes PlaceholderAPI variables via
  `PlaceholderAPI#setPlaceholders` and also registers the optional `ultichat` expansion below
  (`UltiKits/UltiChat#43`).
- **Tier**, exactly three: `player`, `admin`, `internal`. Judged from what the feature is for,
  not from whether it carries a permission string — most command executors in this repository
  carry one, so judging by the string alone would make nearly everything `admin`.
- **Manual**, exactly three: `detailed`, `brief`, `none`.
- **Target**, exactly four: `player`, `console`, `both`, or `n/a` — the first three read straight
  off `@CmdTarget` for a `command` row; it is a property, not a tier. `n/a` is for every other
  Kind (`config`, `event`, `gate`, `gui`, `persistence`, `scheduled`, `placeholder`) — the concept
  of "who this targets" does not apply to a config key or a background task the way it applies to
  a command.
- **Permission:** the literal node string, `none`, or `n/a`, each optionally suffixed with the
  literal text `(requireOp=true)` (preceded by one space) when the row's class-level
  `@CmdExecutor` carries that flag — the suffix augments whichever of the three base values
  applies; it is not a fourth value, and a row without it means its class's `requireOp` is
  `false` (or the row's Kind has no such class at all). `none` alone means no permission-node
  restriction at all, for anyone — `PermissionValidator` treats an empty `permission()` as no
  check to run, not as an implicit OP requirement. OP-only access, where it exists, comes from
  the separate `@CmdExecutor` class-level `requireOp` flag, a different mechanism entirely — the
  suffix exists so a reader does not have to cross-reference the class declaration to learn it.
  Neither of this module's two `@CmdExecutor` classes (`ChatAdminCommands`, `ChannelCommands`)
  sets `requireOp = true`, so no `command` row below carries the suffix; both rely on their
  literal permission node alone (`ultichat.admin`, `ultichat.channel`). `n/a` is for every Kind
  that is not `command` — a config key or a scheduled task has no permission node to declare in
  the first place, which is a different fact from a command that declares `none` deliberately.
- **Source:** `ClassName#member` — the class and member that actually reads or applies the
  feature — for every Kind, `config` included: all 48 `config` rows below cite the reading
  member. Unlike the framework's own `config.yml` (read directly via Bukkit's
  `FileConfiguration`, with no bound entity at all), every one of this module's five
  configuration files is a real `@ConfigEntity`/`@ConfigEntry`-bound class, so a config row's
  Source cites whichever class and method actually calls the generated getter — not the config
  class's own field declaration, which merely binds the key, and does not by itself say what the
  running plugin does with the value.
- **Row order:** by section, then by ID ascending within the section.
- **No manual prose:** no troubleshooting column, no explanatory paragraphs, no draft page text.
  A hazard noticed while reading becomes a negative checklist row, not a note here. Where a
  feature's actual runtime behaviour genuinely diverges from what the config key or the public
  doc page describes it as doing (a dead key, an unreachable code path), that fact is itself part
  of "what the feature does" and is stated here as a plain, sourced observation — the same
  standard the framework's own `FEATURES.md` already applies to its documented `#432` defect —
  with the filed issue number, never as advice on how to fix it.

### Reconciliation command family

The canonical form for counting an annotation site across this repository's real sources:

```bash
find <repo-root> -path '*/src/main/java/*' -name '*.java' -not -path '*/target/*' \
  -not -path '*/.worktrees/*' -print0 | xargs -0 grep -nE '^[[:space:]]*@AnnotationName\b' | wc -l
```

This form defeats three measured traps, each of which produces a wrong-but-plausible number
rather than an error:

1. **Multi-root repositories** — UltiBot's sources live under `ultibot-api/`, `ultibot-core/`
   and `ultibot-v1_21_R1/`, so a naive `<repo>/src/main/java` glob returns 0 for it, silently.
   This module is a single-root Maven project (`src/main/java` only), so this trap does not apply
   to it, but the robust `find` form is used regardless — the same command must work unmodified
   across all 18 repositories.
2. **Git worktrees and build output** — UltiEconomy carries
   `.worktrees/economy-v2/src/main/java`, so a `find` without the `-not -path` exclusions above
   reports 48 `@CmdMapping` sites where the real number is 24. This module carries no worktree
   directory.
3. **Javadoc and string literals** — requiring the annotation to start its own line (the
   `^[[:space:]]*@` anchor) is what defeats a javadoc mention or a warning-message string literal
   that merely contains the annotation's name as text; the framework's own `@CmdMapping` count
   drops from 46 to 15 under this anchor. **Corrected 2026-09-29 (UltiKits/UltiChat#40 review,
   Codex round 7)**: this module's naive and line-start counts are no longer identical for every
   annotation kind — `@Scheduled` is now the exception, naive 8 against line-start 5, the three
   extra hits all `{@code @Scheduled}` javadoc mentions added alongside the two new scheduled
   sweep methods below (`AntiSpamService#sweepExpiredEntries`, `AutoReplyListener#sweepExpiredEntries`),
   plus one pre-existing javadoc mention on `AnnouncementConfig`. Every other annotation kind
   measured below remains identical between the two counts. The anchored form is still the one
   used, so the same command remains trustworthy unmodified against every repository in the
   fan-out; this note exists only so the next reader does not treat this document's own,
   now-stale "identical" claim as still true without re-measuring.

**Positive control:** the line-start form returns `@CmdExecutor` = 2, `@CmdMapping` = 9,
`@EventListener` = 6 (classes, one of them registered by hand), `@EventHandler` = 13 (handler methods), `@Scheduled` = 5 (was 3
before UltiKits/UltiChat#40 review added `AntiSpamService#sweepExpiredEntries` and
`AutoReplyListener#sweepExpiredEntries`, both literal-period, not config-bound),
`@ConditionalOnConfig` = 1, `@ConfigEntity` = 5 (classes), `@ConfigEntry` = 48 — confirmed by
reading `ChatAdminCommands.java` (6 `@CmdMapping` sites: the empty format, `reload`, `autoreply list`,
`autoreply add <name> <response...>`, `autoreply setkeyword <name> <keyword...>`, and
`autoreply remove <name>`) and `ChannelCommands.java` (3 sites: the empty format, `list`, `<name>`) directly, not by
trusting the count alone. `autoreply setkeyword <name> <keyword...>`
(`ChatAdminCommands#onAutoReplySetKeyword`) is this module's standing positive control — the row a
prior mechanical approach in this exact codebase silently dropped; its presence below is checked
by name, not merely by count. This document has 7 command rows for the 9 `@CmdMapping` sites: bare `/uchat` only
shows the help, and bare `/ch` opens the page of `ultichat.channel.list` — unlike the framework's own `/upm`/`/ulticloud`
sections, this module has no bare-`help` `@CmdMapping`-free dispatch path documented as an extra
row (see the `## Administration` section's own note on why `/uchat help` and `/ch help` are
deliberately not separate rows here).

## Administration

`ChatAdminCommands` — class-level `@CmdExecutor(permission = "ultichat.admin", description =
"command_description_admin", alias = {"uchat"})` (a language-file key: `UltiChat admin commands` under
`language: en`), `@CmdTarget(BOTH)`. This section covers the one
`@CmdMapping` site (`reload`) that is not part of the Auto-Reply sub-namespace; the other four
sites on this same class are catalogued under `## Auto-Reply` below, all sourced to this same
class.

**Note on `/uchat help` and bare `/uchat`:** both show `ChatAdminCommands#handleHelp`: the framework dispatches a
literal `help`, and the empty-format mapping `ChatAdminCommands#onBare` answers the bare command. Without that
mapping the framework printed its unknown-command line before the help. They are not separate rows. `/ch help`, and bare
`/ch` on the console, show `ChannelCommands#handleHelp`; for a player bare `/ch` opens the channel page.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.uchat.reload | Reload every UltiChat configuration file from disk, and answer with what the framework's reload reported: the success line only when every part reloaded, otherwise `UltiChat reloaded partially; not reloaded: <reasons>` or, when the reload threw, `UltiChat could not be reloaded: <cause>` (`UltiKits/UltiChat#48`). A successful in-memory reload still replies with the green success line when built-in text cannot be written back or an unusable setting falls back; it then sends exactly one yellow, localised `Configuration warnings: <items>. See the server log for details.` line. Items name the file not written (`not written: <file>`) or the fallback key (`fallback: <file>:<key>`); an invalid auto-reply regex, which still disables its rule rather than using a default, is labelled `disabled: <file>:<key>`; an auto-reply `response` or `commands` item that is not text is labelled `ignored: <file>:<key>, #<item>`, counted from 1, or `ignored: <file>:<key>` when it is the whole value. This covers an undefined default channel, unknown boss-bar colour, unknown mention sound, unknown auto-reply mode, invalid regex and auto-reply text that is not text. At most 5 items are shown, each location capped at 100 characters with `...` and CR/LF replaced by spaces; omitted items become `and <count> more`. Full diagnostics remain in the console. A clean reload has no extra warning, including after a previous warning-producing reload; unrelated upgrade/format notices remain console-only. Only the module's reply templates interpret `&` colour codes; echoed keys and the framework's partial reasons or failure cause retain literal ampersand colour codes and placeholder text (`UltiKits/UltiChat#49`). A single-module reload: it does not re-read the framework's `language`, so after changing `language` run a bare `/ul reload` or restart for the config texts to follow it | command | `/uchat reload` | ultichat.admin | both | admin | brief | ChatAdminCommands#onReload |

## Auto-Reply

`ChatAdminCommands` (see `## Administration` above for the class-level annotation) and
`AutoReplyListener`/`AutoReplyService`. Keyword-triggered automatic chat replies with three match
modes (contains/exact/regex), per-rule case sensitivity and permission gating, a global per-player
cooldown, multi-line responses, and console command execution on trigger.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.autoreply.add | Add a new contains-mode auto-reply rule; refuses rather than overwrites if the name already exists, in memory or in `config/autoreply.yml` (a rule an operator wrote by hand since the last reload is never replaced; see `ultichat.autoreply.add-refuses-hand-added-rule`); refuses a name containing `.` with `chat.autoreply.invalid.name`, which names the character — the configuration file stores a rule under its name as a path, so a dotted name was split into two keys and the rule silently renamed and disabled (fixed, `UltiKits/UltiChat#25`); the response is the rest of the line, so it can be a sentence (fixed, `UltiKits/UltiChat#26`: the response used to be one word); refuses a missing or blank last argument with the usage and changes nothing | command | `/uchat autoreply add <name> <response...>` | ultichat.admin | both | admin | brief | ChatAdminCommands#onAutoReplyAdd |
| ultichat.autoreply.add-into-empty-rules | `/uchat autoreply add <name> <response...>` writes the rule into a valid `config/autoreply.yml` that holds no rule: `rules:` left empty after every rule was deleted, `rules: {}`, no `rules` key, no `autoreply` section, a file holding only comments, or the settings in the flat `"autoreply.rules":` form; every other line of the file stays. Before `UltiKits/UltiChat#51` the module's own read of the file refused these with `cannot be read as it is now. Run /uchat reload`, advice that did not help because the file was the same after the reload | persistence | `/uchat autoreply add <name> <response...>` | ultichat.admin | both | admin | brief | AutoReplyService#addRule |
| ultichat.autoreply.add-refuses-hand-added-rule | `/uchat autoreply add <name> <response...>` writes nothing and answers `Rule '<name>' already exists.` when the file already holds a rule of that name that this server has not loaded - an operator added it by hand since the last reload - because the framework's `EntryPresence.MUST_BE_ABSENT` precondition is decided on the read the write is verified against; `add` creates a rule, it never replaces one (`UltiKits/UltiChat#51`) | persistence | `/uchat autoreply add <name> <response...>` | ultichat.admin | both | admin | brief | AutoReplyService#addRule, ChatAdminCommands#reportSaveFailure |
| ultichat.autoreply.list | List every configured auto-reply rule with its keyword, match mode, and response; an entry without content, such as `foo: ~`, is named as having none (`chat.autoreply.list.no.content`) and the rules after it are still listed (fixed, `UltiKits/UltiChat#106`: the command stopped at that entry) | command | `/uchat autoreply list` | ultichat.admin | both | admin | brief | ChatAdminCommands#onAutoReplyList |
| ultichat.autoreply.remove | Remove an existing auto-reply rule by name | command | `/uchat autoreply remove <name>` | ultichat.admin | both | admin | brief | ChatAdminCommands#onAutoReplyRemove |
| ultichat.autoreply.setkeyword | Change an existing rule's keyword, leaving its response, mode, and case-sensitivity untouched; the keyword is the rest of the line, so it can be a phrase such as `server IP` (`UltiKits/UltiChat#26`); writes nothing when `config/autoreply.yml` no longer holds the rule's `keyword:` line - the operator deleted the rule or the line by hand, or the rule never had one (`UltiKits/UltiChat#51`; see `ultichat.autoreply.writes-named-rule-only`); refuses a missing or blank last argument with the usage and changes nothing | command | `/uchat autoreply setkeyword <name> <keyword...>` | ultichat.admin | both | admin | brief | ChatAdminCommands#onAutoReplySetKeyword |
| ultichat.autoreply.trigger | Match an incoming chat message against every configured rule (first match wins; a rule whose keyword is missing or blank, or whose response is a blank text while it has no command, is skipped and named in one WARNING per load; a missing, null or `[]` response is not a blank text: such a rule still matches and starts the cooldown, without a reply); on match, start the cooldown immediately and capture the rule's reply and commands. Paper has no event confirming chat delivery, so waiting two ticks gives the question time to appear first without guaranteeing that order under load (UltiKits/UltiChat#121). Only the original session receives the reply. Commands still run if sending fails. If the player disconnects immediately after asking, commands still run, but a command targeting that player may fail to find them and have no effect. This is more likely in 4.0.7 because commands now run about 0.1 seconds after the question. In the same delayed task, send the rule's response (string or multi-line list) and then dispatch any configured console commands, skipping list items without content and using an unquoted number or `yes`/`no` as the text YAML reads it as (`007` is `7`, `yes` is `true`; fixed, `UltiKits/UltiChat#109`: such an item stopped the reply or the commands after it). A single value in `commands` runs as one command, without the white space around it, and a blank one is no command (fixed, `UltiKits/UltiChat#117`: it was ignored). An item, or a whole value, that YAML reads as key-value pairs or as a nested list, such as the unquoted `- say hi: there`, is neither sent nor run, and the others are (fixed, `UltiKits/UltiChat#116`: it stopped the reply or the commands after it); see `ultichat.config.autoreply.autoreply.rules` for the warning. All of this is subject to a per-rule permission check, a per-player global cooldown, and a bypass permission | event | send a chat message containing a configured keyword | n/a | n/a | player | none | AutoReplyListener#onPlayerChat |
| ultichat.autoreply.writes-named-rule-only | `/uchat autoreply add`, `setkeyword` and `remove` write exactly the rule they name with the framework's `saveOperatorMapEntry` (UltiTools-API 6.3.0): a new rule is set as the module holds it after `add`, removed after `remove`, and only its keyword set after `setkeyword`, and every other rule - one an operator added or edited by hand while the server ran included - and every other key, comment and byte of `config/autoreply.yml` stay, because the framework's write gate publishes the file only when everything outside that rule is byte-identical. Whether the file holds the rule is decided by the framework, on the same read of the file as the write, and not by a reader of the module's own: `add` writes with `EntryPresence.MUST_BE_ABSENT` and `setkeyword` with `EntryPresence.MUST_BE_PRESENT` (UltiTools-API 6.3.0, `UltiKits/UltiTools-Reborn#623`; `UltiKits/UltiChat#51`). So `add` refuses a name the file already holds, one an operator added by hand since the last reload included (`autoreply_exists`: add creates, it never replaces; an entry holding only `~` counts as a rule of that name), and `setkeyword` on a rule the operator deleted by hand, or whose entry has no `keyword:` line, writes nothing and answers `Rule '<name>' has no keyword line in config/autoreply.yml (the rule or its keyword line was deleted by hand, or the rule never had one), so nothing was saved. Run /uchat reload to load the file as it is now; a rule without a keyword line needs the line added by hand.` (`autoreply_not_in_file`). Rule names are read whole, dots included (as the framework reads them). A file the framework cannot read or parse is refused by the framework for both commands, answered `Rule '<name>' was not saved: <reason>. The change was rolled back; ...` (`autoreply_not_saved_refused`); nothing is written and the rule set is unchanged. A valid file is never refused: with no `autoreply` section, no `rules` key, `rules:` left empty, `rules: {}`, only comments, or the settings in the flat `"autoreply.rules":` form, `add` writes the rule into it (see `ultichat.autoreply.add-into-empty-rules`). A file the operator deleted while the server runs holds no rule: `setkeyword` writes nothing, and `add` creates the file holding only the new rule, so nothing the operator wrote is overwritten. After deleting `config/autoreply.yml`, run `/uchat reload` before `/uchat autoreply add`; otherwise the file is recreated holding only the new rule and the shipped `server-ip` and `rules-info` rules are not regenerated (maintainer ruling 2026-10-07: documented, not refused). `setkeyword` writes only the rule's keyword (`saveOperatorMapEntry(EntryPresence.MUST_BE_PRESENT, "autoreply.rules", <name>, "keyword")`), so a hand edit of the same rule's response, mode or commands stays. When the framework refuses the write (for example a file using YAML anchors), or the write fails for any other reason, the rule set is rolled back, the file is unchanged, and the sender is told `Rule '<name>' was not saved: <reason>. The change was rolled back; fix config/autoreply.yml as the server log says, then run the command again.` (`autoreply_not_saved_refused`), and one WARNING in the server log names the rule, the file and the reason (`log_autoreply_not_saved_refused`). Before UltiKits/UltiChat#50 the commands saved the whole configuration: a hand-edited rule was then left unchanged or not removed while the command reported success, and a refused write was reported as success | persistence | `/uchat autoreply add`, `setkeyword`, `remove` | n/a | n/a | admin | detailed | AutoReplyService#saveOrRestore, ChatAdminCommands#reportSaveFailure |
| ultichat.autoreply.persistence | A rule added, keyword-changed, or removed via the `/uchat autoreply` commands is written to `config/autoreply.yml` before the command reports success, so it survives `/uchat reload` and `/ul reload` (both re-`init()` `AutoReplyConfig` straight from disk) as well as a clean server stop. A call that changes no rule — a refused duplicate `add`, a `remove` or `setkeyword` naming no rule, a `setkeyword` to the keyword the rule already has — writes nothing. If the write fails, the in-memory rule set is restored to exactly what it was — same rules, same order, same rule map objects — the sender is told the rule could not be saved (`autoreply_save_failed`) rather than that it succeeded, and the cause is logged with its stack trace; no half-applied rule is left behind. If a panel configuration update replaces the rule set while the change is being saved, the change is in neither the active rules nor the file: the sender is told it did not take effect (`autoreply_not_applied`) rather than that it succeeded, and the panel's rules stay exactly as the panel wrote them (fixed, `UltiKits/UltiChat#29`; this interleaving cannot be produced by hand on a server, and is covered by `ChatAdminCommandsTest$ReplacedByPanel`). Only the rule the command names is written, and nothing else in the file changes (`ultichat.autoreply.writes-named-rule-only`, UltiKits/UltiChat#50) | persistence | add/change/remove a rule via the `/uchat autoreply` commands, then run `/uchat reload` | n/a | n/a | admin | detailed | AutoReplyService#addRule, AutoReplyService#setKeyword, AutoReplyService#removeRule, ChatAdminCommands#reportSaveFailure |

## Channels

`ChannelCommands` — class-level `@CmdExecutor(permission = "ultichat.channel", description =
"command_description_channel", alias = {"ch", "channel"})` (a language-file key: `Channel commands`
under `language: en`), `@CmdTarget(BOTH)`, gated by
`@ConditionalOnConfig(value = "config/channels.yml", path = "channels.enabled")`. Both mapped
methods carry `@CmdTarget(BOTH)` at the class level but each manually refuses a non-player sender
with a red "players only" chat message before doing any work — the class's own code comment
states this is deliberate: a `PLAYER`-only `@CmdTarget` on the wildcard `<name>` mapping would
intercept the literal `list` sub-command before an exact-match check could run, under this
framework's scored format matching (`BaseCommandExecutor.calculateMatchScore`), so both mappings
accept `BOTH` and check `instanceof Player` by hand instead. Named channel-membership assignment
(join/quit bookkeeping) is catalogued here too, sourced to a different class
(`PlayerChannelListener`).

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.channel.assign-on-join | Assign a newly-joined player to the configured default channel; when it needs a permission the player lacks, to `global` if they may use it, otherwise to the first defined channel they may use (`UltiKits/UltiChat#105`); with none, to the default channel, where they can neither send nor receive | event | join the server as any player | n/a | n/a | internal | none | PlayerChannelListener#onPlayerJoin |
| ultichat.channel.cleanup-on-quit | When a player quits, remove their tracked channel assignment from the in-memory map (the assignment is never persisted to disk in the first place — see `## Data persistence`). **Corrected 2026-09-29, maintainer decision reversing this row's own prior description**: quit does NOT touch anti-spam tracking any more. Three earlier designs in turn (`AntiSpamService#cleanup` called from here via `Player#isConnected()`, `UltiKits/UltiChat#20`/`#35`; then a `Bukkit.getPlayer(uuid) == null` check; then a per-connection generation number) each tied anti-spam state to connection lifecycle and each was found to have a reconnect race of its own. The maintainer's final decision is that a reconnect is not an event anti-spam tracking needs to react to at all: anti-spam exists precisely to combine what the SAME player sends before and after a reconnect, so a player who rejoins keeps their existing duplicate/cooldown history exactly as if they had never disconnected. `AntiSpamService#cleanup` no longer exists; `PlayerChannelListener` no longer references `AntiSpamService`. The maps still do not grow without bound — see `ultichat.channel.cleanup-on-quit.neg-table-growth` — but by elapsed time, not by connection lifecycle: a cooldown entry expires once older than `anti-spam.cooldown`'s own declared `@Range` maximum (60 seconds); a duplicate-history entry once older than `anti-spam.duplicate-window`'s declared maximum (600 seconds) while that window is positive, and, while it is `0` (the default: no window-based expiry), only past a separate 24-hour housekeeping ceiling -- a player's duplicate history is cleared after 24 hours without messages (a memory bound; maintainer decision 2026-09-29, UltiKits/UltiChat#40 review) -- so a player who is offline for ten minutes still keeps their history, and one who sends nothing for 24 hours does not (corrected 2026-09-29) | event | quit the server as any player | n/a | n/a | internal | none | PlayerChannelListener#onPlayerQuit |
| ultichat.channel.discordsrv | While DiscordSRV is enabled, refuse to let it forward player chat from a channel whose `permission` is set, whoever speaks; from a channel that is no longer defined; or whose channel is not known. Chat from a channel without a `permission`, all chat while `channels.enabled` is false, and what DiscordSRV takes from another plugin's own event are forwarded as before. The channel and the decision are fixed when Paper calls the first event of the message, with either value of DiscordSRV's `UseModernPaperChatEvent`, and the game delivers the message in that same channel; a switch, quit or reload that the server handles later changes neither. A switch sent right after the message can be handled before that event; the message then counts as spoken in the new channel, in the game and for forwarding alike. A player's messages are forwarded again 20 server ticks (about one second) after they were last in a channel that is not forwarded, however they left it, and after their last message that was not forwarded; delivery in the game does not wait. Connected whichever plugin is enabled first, again after DiscordSRV is stopped and started or replaced by another copy, and released on unload; without DiscordSRV no listener is registered. A DiscordSRV that does not name the triggering event (before 1.26.0) forwards no player chat while channels are enabled, and one without the 1.x API is not covered; each logs one WARNING (`chat.log.discordsrv.outdated`, `chat.log.discordsrv.unavailable`). DiscordSRV's console channel copies the server log and is not covered, nor are alerts in its `alerts.yml` triggered by chat events | event | speak in a channel with DiscordSRV installed and connected | n/a | n/a | admin | detailed | DiscordSrvBridge#onPluginEnable, SpokenChannels#mayForward, SpokenChannels#tick, DiscordSrvSubscriber#refuseFirst |
| ultichat.channel.gate | Register the `ChannelCommands` bean (and therefore the entire `/ch` command and both rows above/below that depend on it) only if `channels.enabled` is `true` at component-scan time; a change to this key takes effect only on a full server restart, not on `/ul reload`/`/uchat reload` — `@ConditionalOnConfig` is evaluated once, at boot | gate | `channels.enabled` in `plugins/UltiTools/pluginConfig/UltiTools-Chat/config/channels.yml`, applied only on a full server restart | n/a | n/a | admin | brief | ChannelCommands#ChannelCommands |
| ultichat.channel.list | Open a page with every channel the player has permission to join: display name, whom it reaches (the server, the same world, or a number of blocks), a lock on a channel with a permission and `Current` on the player's own. A click switches, after checking the command permission, the channel and its permission again, and a bar below the header shows the answer with the display name of the channel. Eight channels a page. Without the resource pack the same channels and answers are a plain dialog, where the button of the player's own channel says `Current` in place of its reach. On the console bare `/ch` shows the help and `/ch list` says that only players can use it | command | `/ch`, `/ch list` | ultichat.channel | both | player | brief | ChannelCommands#onOpen, ChannelCommands#onList, ChannelPage |
| ultichat.channel.permission-lost | Check the channel permission whenever a message is sent and its recipients are chosen, on the server thread. A sender without it is moved to the channel `ultichat.channel.assign-on-join` would pick and told once (`chat.channel.permission.lost.not.sent`); the message is cancelled, reaches neither channel and does not count for anti-spam. A recipient without it does not receive the message, is moved the same way and told once (`chat.channel.permission.lost`). With no usable channel the player stays, each message is refused with `chat.channel.no.permission`, and nothing is received. Regaining the permission does not move the player back (`UltiKits/UltiChat#105`) | event | send or receive chat in a channel after its `permission` was removed | n/a | n/a | player | brief | ChannelService#refuseSending, ChannelService#filterRecipients, ChatListener#processChat |
| ultichat.channel.switch | Switch the sender's active channel, subject to the channel existing and the sender holding that channel's own `permission` key (if any) | command | `/ch <name>` | ultichat.channel | both | player | brief | ChannelCommands#onSwitch |

## Chat message pipeline

`ChatListener#onChat` (`@EventHandler(priority = LOWEST)` on Paper's `AsyncChatEvent`) is the single
handler backing chat format, `@mention` highlighting, channel-scoped message delivery, anti-spam
enforcement, and emoji-shortcode substitution — five independently config-gated behaviours dispatched
from one method, in this fixed order: anti-spam check (may cancel the event outright) → emoji
substitution (permission-gated) → channel-scoped recipient filtering (if channels are enabled) →
chat format (if enabled) → color-code translation (permission-gated) → `@mention` highlighting and
sound (if enabled). Each sub-behaviour's own config toggle is catalogued at key granularity under
`## Configuration`; this single event row is the "one row per handler" unit per this document's own
convention, and its own config-per-file checklist row (`ultichat.config.chat-yml`) is what actually
exercises each toggle independently.

Colour codes in an emoji mapping are applied whether or not the sender holds `ultichat.color`; codes the sender
types need that permission. A mapping's colour and style end with the emoji, and the text after it returns to the
colour and style it had before, whether those came from the chat format, a mention or the sender's own codes.

Queued chat uses the sender’s channel at enqueue time for both recipient filtering and the channel label, even if the sender switches channels or leaves before delivery.

Paper dispatches the legacy event first. A legacy forwarding listener can see messages before
UltiChat cancels them; a modern listener that ignores cancelled events does not receive them.
DiscordSRV needs `UseModernPaperChatEvent: true` for anti-spam to stop a message before it is forwarded; its channel
rule (`ultichat.channel.discordsrv`) applies with either setting. Legacy-only forwarding plugins are incompatible.

In global and channel formats, PlaceholderAPI variables can sit directly beside the player
slot (`{player}` or `%1$s`) or message slot (`{message}` or `%2$s`), even in mixed formats.
For example, `{player}[%player_world%]` shows the sender’s name followed by the
world in brackets when the PlaceholderAPI player expansion is installed.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.chat.pipeline | Process an outgoing chat message through anti-spam, emoji substitution, channel-scoped recipient filtering, chat formatting, and `@mention` highlighting, in that fixed order (see section note above). A sender holding `ultichat.spam.bypass` skips the anti-spam slice entirely — `ChatListener#handleAntiSpam` returns before `AntiSpamService#checkSpam` or `#recordMessage` run at all, so cooldown, duplicate-detection, and caps-limit enforcement are all bypassed together, not individually | event | send any chat message as a player | n/a | n/a | player | brief | ChatListener#onChat |

### Optional automatic temporary muting (#30)

`anti-spam.auto-mute.enabled` defaults to false. When opted in, cooldown/duplicate/caps refusals
count once per event; at the configured threshold in the inclusive rolling window the event is
refused with `chat.spam.auto.muted`. Subsequent chat gets `chat.spam.auto.mute.remaining` (rounded-up seconds)
until the fixed deadline, without extending it. Accepted messages do not reset strikes. Existing
`ultichat.spam.bypass` bypasses both creation and enforcement; already-cancelled events are ignored.
UUID state survives reconnect and ordinary config reload, not restart/module recreation. Numeric
policy changes reset pending strikes but preserve active deadlines. Disabling either anti-spam or
auto-muting and reloading clears only auto-mute state; re-enabling starts empty. No escalation,
restart persistence, new permission or unmute command is added. Staff recovery is temporary bypass
or disabling/reloading; revoking bypass before expiry restores enforcement. Only UltiChat chat is
covered, not commands or other plugins' private messages. UltiTools loads module overrides from
`messages/<locale>.yml`. An override that omits `chat.spam.auto.muted` or
`chat.spam.auto.mute.remaining` uses the bundled text for those keys. The removed legacy
`anti-spam.mute-duration` remains ignored.

## Join/Quit Messages

`JoinQuitListener` — custom join/quit chat lines, a multi-line welcome message and title shown
only to the joining player, and a server-wide first-join broadcast. The four sub-behaviours, split
across the two `PlayerJoinEvent` handlers (`onPlayerJoin` sets the join line, `afterPlayerJoin` sends
the rest), are independently config-gated (`join-quit.join-message-enabled`,
`join-quit.welcome-enabled`, `join-quit.title.enabled`, and the always-on
`hasPlayedBefore()`-gated first-join broadcast) and are catalogued at key granularity under
`## Configuration`; this event row is the single row for the two `PlayerJoinEvent` handlers.

A join or quit message counts as cleared when Paper would not send it: it is `null`, or it is the empty
component, which is also what the older `setJoinMessage("")` produces. A text of only spaces is not cleared.
A message already cleared when UltiChat's `HIGH` handler runs is left alone. The
first-join broadcast is sent at `MONITOR` and only while the join message is not cleared at that point,
whichever plugin cleared it and at whichever earlier priority; `join-quit.join-message-enabled: false`
does not clear it, so the broadcast still goes out. The server sends the join message after the event,
so the first-join broadcast comes first.
A `join-quit.join-message-format` set to an empty text hides only UltiChat's join message; the first-join
broadcast still goes out.

The welcome lines and the title are sent at `MONITOR` too, before the first-join broadcast. In them the
online count (`%online_players%`, and the count in the built-in lines) covers the players the joining
player can see at that point (`Player#canSee`), that player included. A plugin that hides players only
after the join event, for example on a later tick, is too late for the count. In the join, quit and
first-join texts, which every player receives, `%online_players%` still counts everyone online. A
placeholder that PlaceholderAPI expands, such as `%server_online%`, is not counted by this module.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.joinquit.on-join | Override the join broadcast line, send a multi-line welcome message and a welcome title to the joining player only, and broadcast a server-wide first-join message the first time a never-before-seen player joins (`Player#hasPlayedBefore()`). A join message another plugin has cleared (`null` or empty) is not put back, and then there is no first-join broadcast (`UltiKits/UltiChat#98`). In every one of these texts (and the quit and title texts) the module's own `%player_name%`, `{player}`, `{displayname}`, `%online_players%` and `%max_players%` are filled first, in one pass, and PlaceholderAPI, when installed, expands the rest of the text; `%online_players%` in the welcome lines and title counts only the players the joining player can see (`UltiKits/UltiChat#99`); a nickname containing a `%token%` is shown as written (`UltiKits/UltiChat#42`) | event | join the server as any player | n/a | n/a | player | brief | JoinQuitListener#onPlayerJoin, JoinQuitListener#afterPlayerJoin |
| ultichat.joinquit.on-quit | Override the quit broadcast line, unless another plugin has cleared it (`null` or empty) before UltiChat's `HIGH` handler (`UltiKits/UltiChat#98`) | event | quit the server as any player | n/a | n/a | player | none | JoinQuitListener#onPlayerQuit |

## Scheduled Broadcasts

`AnnouncementService` — three independently-toggled, message-rotating broadcasts. Each runs on the
period its `announcements.*.interval` key gives, in seconds (defaults: chat 300, boss bar 60, title
600), through the framework's config-bound `@Scheduled` (`UltiKits/UltiTools-Reborn#531`; the
annotation carries no literal period, so the config field holds the only default). The first run is
on the tick after the module loads, as before; during server startup no player is online yet, so that
run shows nothing, and a player who joins sees the next run after joining. A changed value takes effect at `/ul reload` or
`/uchat reload`, keeping the task's place in its cycle: the next run is the last run plus the new
interval, or the next tick if that has already passed. An invalid value (below 1 second, or above
`Integer.MAX_VALUE / 20` seconds) refuses the module at load, and on a reload is ignored with a
WARNING while the running interval is kept. The keys were declared but never read before
(`UltiKits/UltiChat#13`). A module using these bindings declares `api-version: 630`.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.announce.bossbar-broadcast | Show a rotating boss-bar message to every online player, in the configured color, removed automatically after the configured duration | scheduled | runs automatically every `announcements.bossbar.interval` seconds (default 60) while `announcements.bossbar.enabled` is true and at least one player is online | n/a | n/a | player | brief | AnnouncementService#broadcastBossBar |
| ultichat.announce.chat-broadcast | Broadcast a rotating chat message (with configured prefix) to every online player | scheduled | runs automatically every `announcements.chat.interval` seconds (default 300) while `announcements.chat.enabled` is true and at least one player is online | n/a | n/a | player | brief | AnnouncementService#broadcastChat |
| ultichat.announce.title-broadcast | Show a rotating title/subtitle to every online player, splitting each configured message on its first double-vertical-bar occurrence into title and subtitle | scheduled | runs automatically every `announcements.title.interval` seconds (default 600) while `announcements.title.enabled` is true and at least one player is online | n/a | n/a | player | brief | AnnouncementService#broadcastTitle |

## PlaceholderAPI expansion

`UltiChatExpansion` lives outside the module's component-scan package so an absent optional
PlaceholderAPI dependency does not cause class-linking failures during discovery. No new config
keys, permission nodes or persistent state are introduced. The bare welcome tokens are not renamed;
what `%online_players%` counts is described under `## Join/Quit Messages`.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.placeholder.channel | Current online player's raw channel ID, read from ChannelService on every request (including its default/fallback when no assignment is tracked); empty text for no online player or `channels.enabled: false`; unknown parameters return null to PAPI and stay unresolved. Exact lowercase parameter `channel` | placeholder | `%ultichat_channel%` in any PlaceholderAPI consumer | n/a | n/a | player | brief | UltiChatExpansion#onPlaceholderRequest |
| ultichat.placeholder.channel-display | Current online player's channel display name, with the existing channel color-code translation and raw-ID fallback for an undefined channel/display name; changes with channel switches and configuration reloads. Empty text for no online player or disabled channels. Exact lowercase parameter `channel_display` | placeholder | `%ultichat_channel_display%` in any PlaceholderAPI consumer | n/a | n/a | player | brief | UltiChatExpansion#onPlaceholderRequest |
| ultichat.placeholder.lifecycle | Register identifier `ultichat` when PlaceholderAPI is enabled at module activation; no registration while absent/disabled. Refused registration logs `chat.log.placeholder.registration.failed` and leaves chat running. Survives `/papi reload` (`persist` true) and module config reloads without re-registration; module unload removes only the registration still owned by that exact instance, so an old module's unload cannot remove a replacement. Installing/removing PAPI requires server restart | event | module start/unload and `/papi reload` | n/a | n/a | admin | brief | UltiChat#registerSelf, UltiChat#onUnregister, UltiChatExpansion#register, UltiChatExpansion#persist, UltiChatExpansion#run |

## Data persistence

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.channel.membership-not-persisted | A player's active channel assignment lives only in an in-memory map (`ChannelService#playerChannels`) — it is never written to disk anywhere in this module (no `@Table`/`DataOperator` usage exists in this module's source at all). Every player's channel reverts to `channels.default-channel` on their next join after any server restart, regardless of what they had switched to before | persistence | switch channel with `/ch <name>`, then restart the server and rejoin | n/a | n/a | internal | brief | ChannelService#playerChannels, PlayerChannelListener#onPlayerJoin |

(See `## Auto-Reply`'s `ultichat.autoreply.persistence` row for the auto-reply rule set's own
write-on-change behaviour — it is catalogued in that section, not here, because it is a
consequence of the `/uchat autoreply` commands specifically, not a module-wide storage guarantee — it
writes a configuration file, and this module still has no `@Table`/`DataOperator` storage at all.)

## Module lifecycle

`UltiChat#registerSelf` (module enable) and `UltiChat#onReload` (after the framework has reloaded
this module's configuration files — reached by `/uchat reload` and by `/ul reload`) run four
upgrade checks: the removed-key check, the duplicate-window notice, the
channel-format notice and the default-channel notice, move players out of removed channels on reload (`ultichat.lifecycle.removed-channel-move`), and name each setting whose value this module
cannot use (`UltiChat#warnAboutUnusableValues`, recorded per key in the configuration rows below). Deleting a `@ConfigEntry` stops the framework writing that key into a fresh file
but does nothing to files already on disk: the framework writes a declared default only for a key
that is missing, so an upgraded install keeps the key and its value with no indication that the
value stopped meaning anything.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.lifecycle.channel-format-warning | On module enable and again on every reload, while `channels.enabled` and `chat.format-enabled` are both true, for each channel whose own `format` is in effect (set, and not one of the three historical defaults ignored at runtime — `ultichat.lifecycle.config-text-language`) and lacks a sender token (`{player}`, `{displayname}`) or the message token (`{message}`), log exactly one WARNING naming the module (`UltiChat`), the path of the operator's `config/channels.yml`, the channel and its format, what its lines are missing (`no sender name`, `no message text`, or both) and what to add, or to remove the format to use the global one. The format still applies as written. Exists because a format edited in an earlier version of this module had no effect, so an operator had no reason to notice it names no player; after the upgrade it applies (`UltiKits/UltiChat#16`) | event | automatic, at module enable and at `/uchat reload` or `/ul reload` | n/a | n/a | admin | brief | UltiChat#registerSelf, UltiChat#onReload, UltiChat#warnAboutIncompleteChannelFormats |
| ultichat.lifecycle.command-permissions | On module enable, register the two command permission roots with Bukkit: `ultichat.channel` (`/ch`) granted to every player and `ultichat.admin` (`/uchat`) to operators; a node already registered when the module starts (another plugin's, or an earlier UltiChat instance's on a hot swap) is left exactly as it is, and nothing is removed on unload, because Bukkit's `removePermission` leaves the default grant behind (the nodes stay registered until the next start after an uninstall). The framework registers no module permission and reads no `permissions:` block of a module's `plugin.yml`, so an unregistered node would be operator-only | event | automatic, at module enable | n/a | n/a | admin | brief | UltiChat#registerCommandPermissions, ChatPermissions#register |
| ultichat.lifecycle.config-text-language | Runtime text that is still a default from any release or absent is rendered in the recipient’s language, without writing the configured value back. An edited value is kept. For the two example auto-replies, both the keyword and response must be absent or known defaults; editing either field makes the entire rule custom | config | built-in announcements, join/quit and welcome, channel labels, or example auto-replies | n/a | n/a | admin | brief | ConfigTextDefaults#isBuiltIn |
| ultichat.lifecycle.default-channel-warning | On module enable and again on every reload, while `channels.enabled` is true, if `channels.default-channel` names no channel defined under `channels.channels`, log exactly one WARNING naming the module (`UltiChat`), the path of the operator's `config/channels.yml`, the key, the configured name and the channel new players are placed in instead: `global` if it is defined and needs no permission, otherwise the first channel in file order that needs none; when there is no such channel the warning says instead that new players are all placed in the one undefined channel and chat in it is not filtered by range or world. The configured name is printed as written. Exists because the setting was accepted without a word and new players were placed in a channel that does not exist (`UltiKits/UltiChat#44`; maintainer rule 2026-09-27, refuse and name) | event | automatic, at module enable and at `/uchat reload` or `/ul reload` | n/a | n/a | admin | brief | UltiChat#registerSelf, UltiChat#onReload, UltiChat#warnAboutUndefinedDefaultChannel, ChannelService#resolveDefaultChannel |
| ultichat.lifecycle.duplicate-window-warning | On module enable and again on every reload, if the loaded `anti-spam.duplicate-window` is above 0 (its declared default, meaning no window-based expiry, but a player's duplicate history is cleared after 24 hours without messages), log exactly one WARNING naming the module (`UltiChat`), the path of the operator's `config/chat.yml`, the key and its value in force; saying the value now applies (a repeat counts only while its earlier copies are at most that many seconds old), that before this version the setting was ignored and repeats counted however far apart they were sent, so duplicate detection is more permissive than before the upgrade; and telling the operator to set it to 0 (the new default: no window-based expiry, but a player's duplicate history is cleared after 24 hours without messages) and run `/uchat reload` to restore the previous duplicate-counting rule. Nothing is logged at 0. Exists because an upgraded server's file holds the 60 that earlier versions wrote into it, which this version applies for the first time (`UltiKits/UltiChat#14`) | event | automatic, at module enable and at `/uchat reload` or `/ul reload` | n/a | n/a | admin | brief | UltiChat#registerSelf, UltiChat#onReload, UltiChat#warnIfDuplicateWindowShortened |
| ultichat.lifecycle.removed-channel-move | On every reload (`/uchat reload`, `/ul reload`), while `channels.enabled` is true, each player whose tracked channel is no longer defined under `channels.channels` is moved to the channel `ultichat.channel.assign-on-join` would pick for them and, if online, told once in a single line naming the removed channel and the new one, or, when they may use no channel, that they have no permission for any other (`chat.channel.removed.none.usable`). A player in a defined channel, or already in that fallback, is left alone; a second reload tells nobody again. Exists because a stored assignment pointed at a channel that no longer exists (`UltiKits/UltiChat#45`, same defect class as #44) | event | automatic, at `/uchat reload` or `/ul reload` | n/a | n/a | admin | brief | UltiChat#onReload, ChannelService#moveFromRemovedChannels |
| ultichat.lifecycle.removed-key-warning | On module enable and again on every reload, read the operator's own `config/chat.yml` and log one WARNING if it still holds `anti-spam.mute-duration`, the one key this version removed. The warning names the module (`UltiChat`), the file's path and the key, says the key is no longer read and that earlier versions never muted players automatically, points to the separate opt-in anti-spam.auto-mute.enabled/duration settings, cites `UltiKits/UltiChat#30`, and tells the operator to delete the key to silence it. (The three announcement interval keys are not on this list: they are live settings again, `UltiKits/UltiChat#13`.) Nothing is logged when the file holds none of them, when the file is absent, or when it cannot be parsed — the framework's own config loading already reports an unparseable file | event | automatic, at module enable and at `/uchat reload` or `/ul reload` | n/a | n/a | admin | brief | UltiChat#registerSelf, UltiChat#onReload, RemovedConfigKeys#warnAboutLeftovers |

## Configuration

Every `@ConfigEntry`-annotated field across this module's five `@ConfigEntity` classes (48 keys
total: `AnnouncementConfig` 15, `AutoReplyConfig` 3, `ChannelConfig` 3, `ChatConfig` 25,
`EmojiConfig` 2 — matching the reconciliation table's own `@ConfigEntry` count of 48 exactly).
Several of these keys already have a behavioural row above (auto-reply rules, the channel gate,
join/quit messages, the chat pipeline, scheduled broadcasts) — that row documents the *feature*
the key drives, this row documents the *key* itself, at file-and-key granularity, so the
reconciliation table can prove every key is accounted for without also making every behavioural
row carry a `config` Kind.

**Every key below has an observable effect.** Five keys used to be listed here as having none. The
three announcement intervals are now bound to their broadcasts (`UltiKits/UltiChat#13`, see
`## Scheduled Broadcasts`); `anti-spam.mute-duration`, which was read only inside a method nothing
called, was deleted (`UltiKits/UltiChat#15`; its replacement is the separate opt-in `anti-spam.auto-mute` namespace, `UltiKits/UltiChat#30`);
`anti-spam.duplicate-window` is now read (`UltiKits/UltiChat#14`).

The examples below quote English defaults. Missing text and exact historical defaults for
announcements, join/quit, channel labels and example replies use the recipient's language at runtime.
UltiChat does not rewrite these settings. Operator-edited text is shown as configured; an edit to
either an example rule's keyword or response makes the whole rule custom.

| ID | Feature | Kind | How to reach | Permission | Target | Tier | Manual | Source |
|---|---|---|---|---|---|---|---|---|
| ultichat.config.announcements.announcements.bossbar.color | Boss-bar announcement color, a `BarColor` name (upper case). A value that names none is replaced by `BLUE`, the default, and named in one WARNING at module enable and on every reload (file, key, value, the default used) | config | `config/announcements.yml: announcements.bossbar.color (default: BLUE)` | n/a | n/a | admin | brief | AnnouncementService#broadcastBossBar, UltiChat#warnAboutUnusableValues |
| ultichat.config.announcements.announcements.bossbar.duration | Boss-bar display duration before automatic removal | config | `config/announcements.yml: announcements.bossbar.duration (default: 10)` | n/a | n/a | admin | brief | AnnouncementService#broadcastBossBar |
| ultichat.config.announcements.announcements.bossbar.enabled | Enable the rotating boss-bar announcement | config | `config/announcements.yml: announcements.bossbar.enabled (default: false)` | n/a | n/a | admin | brief | AnnouncementService#broadcastBossBar |
| ultichat.config.announcements.announcements.bossbar.interval | The boss-bar broadcast's period, in seconds, bound to `AnnouncementService#broadcastBossBar` through the framework's config-bound `@Scheduled`; range 1 to `Integer.MAX_VALUE / 20` (an invalid value refuses the module at load, and on reload is ignored with a WARNING keeping the running period); a change applies at `/ul reload` or `/uchat reload`, keeping the task's place in its cycle; a panel edit is validated against the same binding range when it is saved, so an out-of-range value is refused there rather than stored (the framework's binding rule, UltiKits/UltiTools-Reborn#531). There is no `@Range` on the field: the binding owns the range, by design (`UltiKits/UltiChat#13`, `UltiKits/UltiTools-Reborn#531`) | config | `config/announcements.yml: announcements.bossbar.interval (default: 60)` | n/a | n/a | admin | brief | AnnouncementService#broadcastBossBar |
| ultichat.config.announcements.announcements.bossbar.messages | Boss-bar message pool, rotated in order on each firing; rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/announcements.yml: announcements.bossbar.messages (default: 1 entry)` | n/a | n/a | admin | none | AnnouncementService#broadcastBossBar |
| ultichat.config.announcements.announcements.chat.enabled | Enable the rotating chat-line announcement | config | `config/announcements.yml: announcements.chat.enabled (default: true)` | n/a | n/a | admin | brief | AnnouncementService#broadcastChat |
| ultichat.config.announcements.announcements.chat.interval | The chat broadcast's period, in seconds, bound to `AnnouncementService#broadcastChat` through the framework's config-bound `@Scheduled`; range 1 to `Integer.MAX_VALUE / 20` (an invalid value refuses the module at load, and on reload is ignored with a WARNING keeping the running period); a change applies at `/ul reload` or `/uchat reload`, keeping the task's place in its cycle; a panel edit is validated against the same binding range when it is saved, so an out-of-range value is refused there rather than stored (the framework's binding rule, UltiKits/UltiTools-Reborn#531). There is no `@Range` on the field: the binding owns the range, by design (`UltiKits/UltiChat#13`, `UltiKits/UltiTools-Reborn#531`) | config | `config/announcements.yml: announcements.chat.interval (default: 300)` | n/a | n/a | admin | brief | AnnouncementService#broadcastChat |
| ultichat.config.announcements.announcements.chat.messages | Chat announcement message pool, rotated in order on each firing; rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/announcements.yml: announcements.chat.messages (default: 2 entries)` | n/a | n/a | admin | none | AnnouncementService#broadcastChat |
| ultichat.config.announcements.announcements.chat.prefix | Prefix prepended to every chat announcement line; rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/announcements.yml: announcements.chat.prefix (default: "&6[Announcement] &f")` | n/a | n/a | admin | none | AnnouncementService#broadcastChat |
| ultichat.config.announcements.announcements.title.enabled | Enable the rotating title/subtitle announcement | config | `config/announcements.yml: announcements.title.enabled (default: false)` | n/a | n/a | admin | brief | AnnouncementService#broadcastTitle |
| ultichat.config.announcements.announcements.title.fade-in | Title fade-in duration, in ticks | config | `config/announcements.yml: announcements.title.fade-in (default: 10)` | n/a | n/a | admin | none | AnnouncementService#broadcastTitle |
| ultichat.config.announcements.announcements.title.fade-out | Title fade-out duration, in ticks | config | `config/announcements.yml: announcements.title.fade-out (default: 20)` | n/a | n/a | admin | none | AnnouncementService#broadcastTitle |
| ultichat.config.announcements.announcements.title.interval | The title broadcast's period, in seconds, bound to `AnnouncementService#broadcastTitle` through the framework's config-bound `@Scheduled`; range 1 to `Integer.MAX_VALUE / 20` (an invalid value refuses the module at load, and on reload is ignored with a WARNING keeping the running period); a change applies at `/ul reload` or `/uchat reload`, keeping the task's place in its cycle; a panel edit is validated against the same binding range when it is saved, so an out-of-range value is refused there rather than stored (the framework's binding rule, UltiKits/UltiTools-Reborn#531). There is no `@Range` on the field: the binding owns the range, by design (`UltiKits/UltiChat#13`, `UltiKits/UltiTools-Reborn#531`) | config | `config/announcements.yml: announcements.title.interval (default: 600)` | n/a | n/a | admin | brief | AnnouncementService#broadcastTitle |
| ultichat.config.announcements.announcements.title.messages | Title/subtitle message pool, double-vertical-bar-separated, rotated in order on each firing; rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/announcements.yml: announcements.title.messages (default: 1 entry)` | n/a | n/a | admin | none | AnnouncementService#broadcastTitle |
| ultichat.config.announcements.announcements.title.stay | Title stay duration, in ticks | config | `config/announcements.yml: announcements.title.stay (default: 70)` | n/a | n/a | admin | none | AnnouncementService#broadcastTitle |
| ultichat.config.autoreply.autoreply.cooldown | Global per-player cooldown between auto-reply triggers | config | `config/autoreply.yml: autoreply.cooldown (default: 10)` | n/a | n/a | admin | brief | AutoReplyListener#isOnCooldown |
| ultichat.config.autoreply.autoreply.enabled | Enable the auto-reply system entirely | config | `config/autoreply.yml: autoreply.enabled (default: true)` | n/a | n/a | admin | brief | AutoReplyListener#onPlayerChat |
| ultichat.config.autoreply.autoreply.rules | The rule set itself — a map of rule name to `{keyword, response, mode, case-sensitive, permission, commands}`; also written by the `/uchat autoreply` commands, which save this file as they run (see `ultichat.autoreply.persistence`); the two example rules use both English and Chinese keywords in auto and reply in the recipient's language while they are still a built-in pair (`ultichat.lifecycle.config-text-language`). A rule whose `mode` is not `contains`, `exact` or `regex` (any case) matches as `contains`, one whose `regex` keyword does not compile never fires, and an item or value of `response` or `commands` that YAML does not read as text is ignored (`UltiKits/UltiChat#116`); each is named with its rule in one WARNING at module enable and on every reload | config | `config/autoreply.yml: autoreply.rules (default: 2 entries)` | n/a | n/a | admin | detailed | AutoReplyService#getRules, AutoReplyService#ignoredEntries, UltiChat#warnAboutUnusableValues |
| ultichat.config.channels.channels.channels | The channel definitions map — one entry per channel, each `{display-name, permission, range, cross-world}` plus an optional `format`. When channels are enabled and `chat.yml`'s `chat.format-enabled` is true (both defaults), a channel's `format` replaces the chat line for its members, with `{display}` replaced by the channel's colorized display name alongside `{world}`, `{player}`, `{displayname}` and `{message}`; a channel without one gets the global `chat.yml` `chat.format` with its display name in front; with `chat.format-enabled` false no line format is set at all, channel format or not. A `format` byte-for-byte equal to one of the three strings earlier versions shipped (`{display}&f: {message}`, `{display}&7: {message}`, `&c[Staff] &f{player}&7: {message}`) is ignored at runtime without removing it from the file (`ultichat.lifecycle.config-text-language`), so an upgraded server retains its global fallback format and the on-disk setting; a one-character change makes it apply. The shipped channels set no `format` (`UltiKits/UltiChat#16`). The shipped channels' `display-name` is rendered in the recipient’s language while still a built-in default (`UltiKits/UltiChat#18`) | config | `config/channels.yml: channels.channels (default: 3 entries — global, local, staff, none with a format)` | n/a | n/a | admin | detailed | ChannelService#getChannelFormat, ChatListener#applyChatFormat |
| ultichat.config.channels.channels.default-channel | The channel a player is assigned on join, and the fallback returned for a player with no tracked assignment. When no channel of that name is defined under `channels.channels`, players are placed in `global` if that is defined and needs no permission, otherwise in the first channel in file order that needs none, and the module names the setting at load (`ultichat.lifecycle.default-channel-warning`); with no such channel the configured name is kept and new players are all placed in that one undefined channel, whose chat is not filtered by range or world (`UltiKits/UltiChat#44`) | config | `config/channels.yml: channels.default-channel (default: global)` | n/a | n/a | admin | brief | ChannelService#getPlayerChannel, ChannelService#resolveDefaultChannel, PlayerChannelListener#onPlayerJoin |
| ultichat.config.channels.channels.enabled | Two distinct effects: gates whether `ChannelCommands` (`/ch`) is registered at boot (see `ultichat.channel.gate`, restart required either way), AND is read live on every chat message by `ChatListener#onChat` to decide whether channel-scoped recipient filtering and the channel-display-name format prefix apply — the second effect DOES take immediate effect on `/uchat reload`/`/ul reload`, unlike the first | config | `config/channels.yml: channels.enabled (default: true)` | n/a | n/a | admin | detailed | ChatListener#onChat, ChannelCommands#ChannelCommands |
| ultichat.config.chat.anti-spam.auto-mute.duration | Fixed temporary chat mute in seconds, range 5-600. Attempts while muted do not extend it. A changed value applies to future mutes, not existing deadlines | config | `config/chat.yml: anti-spam.auto-mute.duration (default: 30)` | n/a | n/a | admin | brief | AntiSpamService#refreshAutoMuteSettings, AntiSpamService#checkSpam |
| ultichat.config.chat.anti-spam.auto-mute.enabled | Explicit opt-in to automatic temporary muting; also requires anti-spam.enabled. Disabling either switch and reloading clears auto-mute state. The legacy anti-spam.mute-duration never enables it | config | `config/chat.yml: anti-spam.auto-mute.enabled (default: false)` | n/a | n/a | admin | brief | AntiSpamService#refreshAutoMuteSettings, AntiSpamService#checkSpam |
| ultichat.config.chat.anti-spam.auto-mute.threshold | Number of cooldown/duplicate/caps refusals in the rolling window that imposes a mute, range 2-20. Each event counts once; accepted messages do not reset strikes. Changing numeric settings resets pending strikes only | config | `config/chat.yml: anti-spam.auto-mute.threshold (default: 3)` | n/a | n/a | admin | brief | AntiSpamService#refreshAutoMuteSettings, AntiSpamService#checkSpam |
| ultichat.config.chat.anti-spam.auto-mute.window | Rolling refusal-counting window in seconds, range 1-600. Strikes exactly at the boundary count. State is UUID-scoped across reconnect/reload, not restart/module recreation; stale entries are reclaimed on read and by the existing minute sweep | config | `config/chat.yml: anti-spam.auto-mute.window (default: 60)` | n/a | n/a | admin | brief | AntiSpamService#refreshAutoMuteSettings, AntiSpamService#checkSpam, AntiSpamService#sweepExpiredEntries |
| ultichat.config.chat.anti-spam.caps-limit | Maximum uppercase-letter percentage before a message is refused as excessive caps; a value of `0` or `100`+ disables this specific check | config | `config/chat.yml: anti-spam.caps-limit (default: 70)` | n/a | n/a | admin | brief | AntiSpamService#isExcessiveCaps |
| ultichat.config.chat.anti-spam.cooldown | Minimum seconds between a player's messages before the next one is refused | config | `config/chat.yml: anti-spam.cooldown (default: 2)` | n/a | n/a | admin | brief | AntiSpamService#checkCooldown |
| ultichat.config.chat.anti-spam.duplicate-window | Duplicate-detection time window, in seconds, range 0-600. `0`, the declared default, means no window-based expiry: every retained copy counts toward `anti-spam.max-duplicate` however old, the count-only detection of earlier versions of this module, which never read this key -- but a player's duplicate history is cleared after 24 hours without messages (a memory bound; maintainer decision 2026-09-29, UltiKits/UltiChat#40 review), so after 24 silent hours the same message is accepted again. A positive value is a window: a retained copy sent longer ago than that stops counting (a copy exactly that old still counts, and the history is dropped only once it is older than the ceiling, 600 seconds, so at `600` the window and the cleanup agree), so a repeat is refused only when enough identical copies fall inside it. An upgraded server keeps the value earlier versions wrote into its file (60), which now takes effect and is announced at load (`ultichat.lifecycle.duplicate-window-warning`). `UltiKits/UltiChat#14` | config | `config/chat.yml: anti-spam.duplicate-window (default: 0 = no window-based expiry; history cleared after 24 hours without messages)` | n/a | n/a | admin | brief | AntiSpamService#isDuplicate |
| ultichat.config.chat.anti-spam.enabled | Enable the anti-spam system entirely (cooldown, duplicate detection, caps limiting and opt-in automatic muting); disabling and reloading clears auto-mute state | config | `config/chat.yml: anti-spam.enabled (default: true)` | n/a | n/a | admin | brief | AntiSpamService#checkSpam |
| ultichat.config.chat.anti-spam.max-duplicate | Number of consecutive identical messages that trigger a duplicate refusal — when `anti-spam.duplicate-window` is positive, each must also have been sent within that many seconds; also the number of accepted messages a player's history retains | config | `config/chat.yml: anti-spam.max-duplicate (default: 3)` | n/a | n/a | admin | brief | AntiSpamService#isDuplicate |
| ultichat.config.chat.chat.format | The chat message format string, `{world}`/`{player}`/`{message}`/`{displayname}` placeholders plus PlaceholderAPI variables, applied when `chat.format-enabled` is true. `{world}` shows the sender’s world. Without PlaceholderAPI, the previous default token `%player_world%` also shows that name. With PlaceholderAPI installed, its expansions handle percent tokens. In global and channel formats, only configured slots substitute the player and message. PlaceholderAPI output containing `%1$s` or `%2$s` shows those tokens literally. A variable’s closing `%` never starts a slot. The display name goes in as literal text after every other step: a `{message}` or a PlaceholderAPI placeholder inside it is shown as written, its `&` colour codes still show as colour (`UltiKits/UltiChat#32`) | config | `config/chat.yml: chat.format (default: "&7[&f{world}&7] &f{player}&7: &f{message}")` | n/a | n/a | admin | brief | ChatListener#applyChatFormat |
| ultichat.config.chat.chat.format-enabled | Enable custom chat formatting via `chat.format` | config | `config/chat.yml: chat.format-enabled (default: true)` | n/a | n/a | admin | brief | ChatListener#onChat |
| ultichat.config.chat.join-quit.first-join-message | Server-wide broadcast the first time a never-before-seen player joins, not sent when another plugin has cleared the join message; empty string disables it (checked, not merely a falsy default); rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/chat.yml: join-quit.first-join-message (default: "&6Welcome new player &e%player_name%&6!")` | n/a | n/a | admin | brief | JoinQuitListener#afterPlayerJoin |
| ultichat.config.chat.join-quit.join-message-enabled | Enable overriding the join broadcast line | config | `config/chat.yml: join-quit.join-message-enabled (default: true)` | n/a | n/a | admin | brief | JoinQuitListener#onPlayerJoin |
| ultichat.config.chat.join-quit.join-message-format | The join broadcast line's format string; rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/chat.yml: join-quit.join-message-format (default: "&a[+] &e%player_name% &7joined the server")` | n/a | n/a | admin | brief | JoinQuitListener#onPlayerJoin |
| ultichat.config.chat.join-quit.quit-message-enabled | Enable overriding the quit broadcast line | config | `config/chat.yml: join-quit.quit-message-enabled (default: true)` | n/a | n/a | admin | brief | JoinQuitListener#onPlayerQuit |
| ultichat.config.chat.join-quit.quit-message-format | The quit broadcast line's format string; rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/chat.yml: join-quit.quit-message-format (default: "&c[-] &e%player_name% &7left the server")` | n/a | n/a | admin | brief | JoinQuitListener#onPlayerQuit |
| ultichat.config.chat.join-quit.title.enabled | Enable a welcome title/subtitle shown only to the joining player. Distinct field from `AnnouncementConfig#titleEnabled` — same generated `isTitleEnabled()` getter name, different class, different config file | config | `config/chat.yml: join-quit.title.enabled (default: true)` | n/a | n/a | admin | brief | JoinQuitListener#afterPlayerJoin |
| ultichat.config.chat.join-quit.title.main | Welcome title's main line; rendered in the recipient’s language while still a built-in default (`ultichat.lifecycle.config-text-language`) | config | `config/chat.yml: join-quit.title.main (default: "&6Welcome Back")` | n/a | n/a | admin | none | JoinQuitListener#sendWelcomeTitle |
| ultichat.config.chat.join-quit.title.sub | Welcome title's subtitle line | config | `config/chat.yml: join-quit.title.sub (default: "&7%player_name%")` | n/a | n/a | admin | none | JoinQuitListener#sendWelcomeTitle |
| ultichat.config.chat.join-quit.welcome-enabled | Enable a multi-line welcome message sent only to the joining player | config | `config/chat.yml: join-quit.welcome-enabled (default: true)` | n/a | n/a | admin | brief | JoinQuitListener#afterPlayerJoin |
| ultichat.config.chat.join-quit.welcome-lines | The welcome message's lines, sent in order; rendered in the recipient’s language while still a built-in default, compared as a whole list (`ultichat.lifecycle.config-text-language`) | config | `config/chat.yml: join-quit.welcome-lines (default: 4 lines)` | n/a | n/a | admin | none | JoinQuitListener#sendWelcomeMessage |
| ultichat.config.chat.mentions.enabled | Enable `@player`-mention highlighting and sound | config | `config/chat.yml: mentions.enabled (default: true)` | n/a | n/a | admin | brief | ChatListener#onChat |
| ultichat.config.chat.mentions.format | The highlight format applies to each complete, case-sensitive name of an online player after `@`, whatever characters the name holds (for example `.Steve`). A letter A–Z or a–z, a digit or an underscore straight after the name means it is not that player; when several online names fit, the longest one is used. A player the sender cannot see (`Player#canSee` is false, as for a vanished player) is left out of the highlighting, so the message is the same as if that player were offline; that player still hears the sound. Each eligible player hears at most one sound per message | config | `config/chat.yml: mentions.format (default: "&e@{player}&r")` | n/a | n/a | admin | none | ChatListener#processMentions |
| ultichat.config.chat.mentions.self-mention | Whether a player mentioning their own name counts as a mention (highlight + sound) | config | `config/chat.yml: mentions.self-mention (default: false)` | n/a | n/a | admin | none | ChatListener#processMentions |
| ultichat.config.chat.mentions.sound | The sound played to a mentioned player. An empty value plays no sound. Paper registry names and legacy sound aliases are supported. An unrecognised name plays the default sound instead and is named in one WARNING at module enable and on every reload (file, key, value, the default used) | config | `config/chat.yml: mentions.sound (default: ENTITY_EXPERIENCE_ORB_PICKUP)` | n/a | n/a | admin | brief | ChatListener#playMentionSound, UltiChat#warnAboutUnusableValues |
| ultichat.config.emojis.emojis.enabled | Enable emoji-shortcode substitution in chat messages (permission-gated by `ultichat.emoji`) | config | `config/emojis.yml: emojis.enabled (default: true)` | n/a | n/a | admin | brief | EmojiService#replaceEmojis |
| ultichat.config.emojis.emojis.mappings | Shortcode-to-text mapping table (default 4 entries: `:heart:`, `:star:`, `:smile:`, `:sword:`); additional mappings may be added by hand. A value may hold the colour codes a holder of `ultichat.color` may type; they apply for every sender who may use emoji and colour only the emoji | config | `config/emojis.yml: emojis.mappings (default: 4 entries)` | n/a | n/a | admin | none | EmojiService#replaceEmojis, EmojiText |
