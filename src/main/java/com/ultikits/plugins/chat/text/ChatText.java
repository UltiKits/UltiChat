package com.ultikits.plugins.chat.text;

import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class ChatText {
    private ChatText() {
    }

    public static String log(Messages messages, String key, Arg... args) {
        return PlainTextComponentSerializer.plainText().serialize(messages.render(messages.key(key), Audience.empty(), args));
    }
}
