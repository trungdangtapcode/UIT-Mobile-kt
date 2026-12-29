package vn.edu.uit.mobile.data

import android.content.Context
import java.security.MessageDigest
import kotlinx.serialization.json.*
import vn.edu.uit.mobile.domain.FreeTimeBlockStorage
import vn.edu.uit.mobile.domain.PersonalTimeBlock

fun createFreeTimeBlockStorage(context: Context): FreeTimeBlockStorage = PrivateFreeTimeBlockStorage(StudyPrivateStorage(context, "free_time_blocks", "uit.freetime.blocks.v1"))

/** Each account set owns its data. An empty set is the local, signed-out planner. */
class PrivateFreeTimeBlockStorage(private val storage: StudyStorage) : FreeTimeBlockStorage {
    private fun keyFor(accountIds: Set<String>): String {
        val canonical = accountIds.filter(String::isNotBlank).sorted().joinToString("\n")
        val suffix = if (canonical.isEmpty()) "local" else MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return "free-time-blocks-v1:$suffix"
    }
    override fun load(accountIds: Set<String>): List<PersonalTimeBlock> = runCatching {
        elements(accountIds)?.take(PersonalTimeBlock.MAX_COUNT)?.mapNotNull { runCatching { block(it) }.getOrNull() }?.distinctBy { it.id }.orEmpty()
    }.getOrDefault(emptyList())
    private fun elements(accountIds: Set<String>): JsonArray? {
        val raw = storage.read(keyFor(accountIds)) ?: return null
        require(raw.length <= 64_000)
        val root = Json.parseToJsonElement(raw).jsonObject
        require(root.getValue("version").jsonPrimitive.int == 1)
        return root.getValue("blocks").jsonArray
    }
    override fun loadStrict(accountIds: Set<String>): List<PersonalTimeBlock> {
        val values = elements(accountIds) ?: return emptyList()
        require(values.size <= PersonalTimeBlock.MAX_COUNT)
        return values.map(::block).also { require(it.map { block -> block.id }.distinct().size == it.size) }
    }
    private fun block(element: JsonElement): PersonalTimeBlock {
        val obj = element.jsonObject
        val id = obj.getValue("id").jsonPrimitive.content.trim()
        val title = obj.getValue("title").jsonPrimitive.content.trim()
        val start = obj.getValue("start").jsonPrimitive.long
        val end = obj.getValue("end").jsonPrimitive.long
        require(id.length in 1..128 && title.length in 1..PersonalTimeBlock.MAX_TITLE_LENGTH && start < end)
        return PersonalTimeBlock(id, title, start, end)
    }

    override fun save(accountIds: Set<String>, blocks: List<PersonalTimeBlock>) {
        val key = keyFor(accountIds)
        // Reject a bad write as a whole so it cannot erase a previously valid list.
        require(blocks.size <= PersonalTimeBlock.MAX_COUNT && blocks.distinctBy { it.id }.size == blocks.size)
        require(
            blocks.all {
                it.id.isNotBlank() &&
                    it.id.length <= 128 &&
                    it.title.isNotBlank() &&
                    it.title.length <= PersonalTimeBlock.MAX_TITLE_LENGTH &&
                    it.start < it.end
            }
        )
        if (blocks.isEmpty()) {
            storage.remove(key)
            return
        }
        val payload = buildJsonObject {
            put("version", 1)
            put(
                "blocks",
                JsonArray(
                    blocks.map { block ->
                        buildJsonObject {
                            put("id", block.id)
                            put("title", block.title)
                            put("start", block.start)
                            put("end", block.end)
                        }
                    }
                )
            )
        }
        storage.write(key, payload.toString())
    }

    override fun clear(accountIds: Set<String>) {
        storage.remove(keyFor(accountIds))
    }
}
