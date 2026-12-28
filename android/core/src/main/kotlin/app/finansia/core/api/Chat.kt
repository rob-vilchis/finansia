package app.finansia.core.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * A message in the shape of the AI SDK's `UIMessage`, which the website's chat
 * also uses. The server doesn't remember the conversation: it gets all of it
 * every time, including what each tool answered.
 */
data class ChatMessage(val id: String, val isFromUser: Boolean, val parts: List<JsonObject>) {
    /** Markdown. */
    val text: String
        get() = parts.filter { it.type == "text" }.mapNotNull { it.string("text") }.joinToString("\n\n").trim()

    /** It looked something up or changed something. */
    val usedTools: Boolean get() = parts.any { it.isTool }

    /** The last step ended in a tool, so the assistant hasn't had its say about the result. */
    internal val awaitsNextStep: Boolean
        get() {
            val tools = parts.drop(parts.indexOfLast { it.type == "step-start" } + 1).filter { it.isTool }
            return tools.isNotEmpty() && tools.all { it.string("state") in FINISHED }
        }

    /** The provider refuses a conversation with a tool call that has no result. */
    internal fun interrupted() = copy(
        parts = parts
            .filterNot { it.isTool && it.string("state") == "input-streaming" }
            .map { part ->
                if (!part.isTool || part.string("state") in FINISHED) return@map part
                part.with(
                    "state" to JsonPrimitive("output-error"),
                    "errorText" to JsonPrimitive(
                        "The connection was lost before the result arrived. It may have been done: check before repeating it.",
                    ),
                )
            },
    )

    fun toJson() = buildJsonObject {
        put("id", id)
        put("role", if (isFromUser) "user" else "assistant")
        put("parts", JsonArray(parts))
    }

    companion object {
        private val FINISHED = setOf("output-available", "output-error")

        fun question(text: String) = ChatMessage(
            newId(),
            isFromUser = true,
            parts = listOf(buildJsonObject { put("type", "text"); put("text", text) }),
        )

        internal fun answer() = ChatMessage(newId(), isFromUser = false, parts = emptyList())

        private fun newId() = UUID.randomUUID().toString()
    }
}

/** Adds the pieces of a streamed answer to a message, the way the AI SDK's `processUIMessageStream` does. */
internal class AnswerReader(private val before: ChatMessage) {
    private val parts = before.parts.toMutableList()

    /** Where the text being written is, by the id the stream gives it. */
    private val writing = mutableMapOf<String, Int>()

    val answer get() = before.copy(parts = parts.toList())

    /** False when the server says it failed. */
    fun read(chunk: JsonObject): Boolean {
        val id = chunk.string("id").orEmpty()
        when (chunk.type) {
            "error" -> return false
            "start-step" -> parts += buildJsonObject { put("type", "step-start") }
            "finish-step" -> writing.clear()
            "text-start", "reasoning-start" -> {
                writing[id] = parts.size
                parts += buildJsonObject {
                    put("type", chunk.type!!.substringBefore('-'))
                    put("text", "")
                    chunk["providerMetadata"]?.let { put("providerMetadata", it) }
                }
            }
            "text-delta", "reasoning-delta", "text-end", "reasoning-end" -> {
                val index = writing[id] ?: return true
                val written = parts[index].string("text") + chunk.string("delta").orEmpty()
                parts[index] = parts[index].with(
                    "text" to JsonPrimitive(written),
                    // Holds the signature the provider checks when it gets its own words back.
                    "providerMetadata" to (chunk["providerMetadata"] ?: parts[index]["providerMetadata"]),
                )
            }
            "tool-input-available" -> tool(
                chunk,
                "state" to JsonPrimitive("input-available"),
                "input" to chunk["input"],
                "callProviderMetadata" to chunk["providerMetadata"],
            )
            "tool-input-error" -> tool(
                chunk,
                "state" to JsonPrimitive("output-error"),
                "rawInput" to chunk["input"],
                "errorText" to chunk["errorText"],
                "callProviderMetadata" to chunk["providerMetadata"],
            )
            "tool-output-available" -> tool(
                chunk,
                "state" to JsonPrimitive("output-available"),
                "output" to chunk["output"],
            )
            "tool-output-error" -> tool(
                chunk,
                "state" to JsonPrimitive("output-error"),
                "errorText" to chunk["errorText"],
            )
        }
        return true
    }

    private fun tool(chunk: JsonObject, vararg changes: Pair<String, JsonElement?>) {
        val callId = chunk.string("toolCallId") ?: return
        val index = parts.indexOfFirst { it.isTool && it.string("toolCallId") == callId }
        if (index >= 0) {
            parts[index] = parts[index].with(*changes)
        } else {
            val name = chunk.string("toolName") ?: return
            parts += buildJsonObject {
                put("type", "tool-$name")
                put("toolCallId", callId)
            }.with(*changes)
        }
    }
}

private val JsonObject.type get() = string("type")
private val JsonObject.isTool get() = type?.startsWith("tool-") == true
private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.with(vararg changes: Pair<String, JsonElement?>) = JsonObject(
    this + changes.mapNotNull { (key, value) -> value?.let { key to it } },
)
