package dev.mita.reader

internal sealed interface Command {
    data object FromHere : Command
    data class Choose(val kind: Kind) : Command
    data object Cancel : Command
    data object Unsupported : Command
    data object Unavailable : Command
    data object Denied : Command
    data object Timeout : Command
}

private val request = Regex("""(?:please )?(read|describe)(?: me)? (?:(?:this|the|that) )?([a-z ]+?)(?: please)?""")

// Match the entire command. Extra instructions never become a broader read.
internal fun parseCommand(raw: String?): Command {
    if (raw == null || raw.length > 120) return Command.Unsupported
    val line = raw.lowercase().trim().trimEnd('.', '?', '!').replace(Regex("""[\s,]+"""), " ")
    if (line in setOf("cancel", "stop", "never mind", "nevermind", "cancel please")) return Command.Cancel
    val (action, what) = request.matchEntire(line)?.destructured ?: return Command.Unsupported
    if (what in setOf("image", "picture", "photo", "graph", "diagram", "chart", "visual"))
        return Command.Choose(Kind.VISUAL)
    if (action != "read") return Command.Unsupported
    return when (what) {
        "from here", "page" -> Command.FromHere
        "article" -> Command.Choose(Kind.ARTICLE)
        "post", "tweet" -> Command.Choose(Kind.POST)
        "response", "answer", "chatgpt response", "chat gpt response" -> Command.Choose(Kind.RESPONSE)
        "thread" -> Command.Choose(Kind.THREAD)
        "message" -> Command.Choose(Kind.MESSAGE)
        else -> Command.Unsupported
    }
}

// Main-thread only. The service and a private foreground dialog share a
// one-shot session. No transcript, audio or captured text travels in intents.
internal class CommandSession(private val deliver: (Command) -> Unit) {
    private var active = true
    var dismiss: (() -> Unit)? = null

    fun end(result: Command? = null) {
        if (!active) return
        active = false
        if (current === this) current = null
        dismiss?.invoke()
        dismiss = null
        if (result != null) deliver(result)
    }

    companion object { var current: CommandSession? = null }
}
