package vn.edu.uit.mobile.data

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import vn.edu.uit.mobile.domain.*

internal data class AssistantRunResult(val facts: List<AssistantFact>, val evidence: List<AssistantEvidence>, val events: List<AssistantToolEvent>, val model: String, val coverage: String, val forumCoverage: AssistantForumCoverage?, val discovery: AssistantDiscoveryReport? = null)

/** Bounded client-owned Responses loop. Provider output never executes as code or arbitrary HTTP. */
internal class AssistantRunner(private val model: AssistantModel?, private val announcements: AnnouncementRepository, private val forum: AssistantForumSource) {
    suspend fun run(workspace: AssistantWorkspace, question: String, language: String, guard: suspend () -> Unit, progress: (AssistantProgress) -> Unit): AssistantRunResult = withTimeout(180000) {
        announcements.initialize()
        val scope = workspace.scope
        val previous = workspace.turns.filter { it.status == AssistantTurnStatus.COMPLETE && !StudentQuestions.routedPrivately(it.question) }
            .takeLast(3).fold("") { context, turn -> CampusVocabulary.query(turn.question, context).text }
        val enabledAtStart = scope.sources.filter { announcements.state.value.sources.getValue(it).enabled }
        suspend fun validateScope() {
            currentCoroutineContext().ensureActive()
            guard()
            check(enabledAtStart.all { announcements.state.value.sources.getValue(it).enabled }) { "Source scope changed" }
        }
        val discovery = if (scope.online) AssistantDiscovery(announcements, forum, scope, question, previous, ::validateScope, progress) else null
        val tools = AssistantContextTools(announcements, scope, forum, discovery)
        if (model == null) {
            val search = requireNotNull(discovery)
            val hits = search.search("", "all", null, 0)
            for (hit in hits.take(3)) {
                if (search.relevantEvidence().size >= 2) break
                validateScope()
                search.read(hit.id)
            }
            validateScope()
            val facts = search.excerpts()
            val supporting = search.relevantEvidence()
            AssistantRules.verify(facts, supporting)
            return@withTimeout AssistantRunResult(
                facts,
                supporting,
                listOf(AssistantToolEvent("search_uit", hits.size), AssistantToolEvent("read_uit_source", search.evidence.size)),
                "",
                tools.coverage(),
                null,
                search.report()
            )
        }
        val input = mutableListOf<JsonElement>()
        input += buildJsonObject {
            put("role", "user")
            put("content", "Workspace coverage: " + tools.coverage())
        }
        workspace.turns.filter { turn ->
            turn.status == AssistantTurnStatus.COMPLETE &&
                turn.model.isNotBlank() &&
                !StudentQuestions.routedPrivately(turn.question) &&
                turn.evidence.all { it.source == null || it.source in enabledAtStart }
        }.takeLast(3).forEach { turn ->
            input += buildJsonObject {
                put("role", "user")
                put("content", turn.question)
            }
            input += buildJsonObject {
                put("role", "assistant")
                put("phase", "final_answer")
                put("content", "Previous answer (historical context only; retrieve new evidence): " + turn.facts.joinToString("\n") { it.text }.take(4000))
            }
        }
        input += buildJsonObject {
            put("role", "user")
            put("content", question)
        }
        val events = mutableListOf<AssistantToolEvent>()
        val seenCalls = mutableSetOf<String>()
        var calls = 0
        var repaired = false
        repeat(AssistantRules.MAX_STEPS) { step ->
            currentCoroutineContext().ensureActive()
            validateScope()
            if (input.sumOf { it.toString().toByteArray(Charsets.UTF_8).size } > 110000) throw StudyAiException("Context limit reached", ChatGptDiagnostic(0, "assistant_context_limit", operation = "assistant", phase = "tool_loop"))
            progress(AssistantProgress("thinking"))
            val data = model.stream(AssistantProtocol.payload(JsonArray(input), step, language, scope.online)) { json ->
                progress(AssistantProgress("writing", draft = AssistantDraft.text(json)))
            }
            validateScope()
            // Clear an unverified preview before validation, repair or tool execution.
            progress(AssistantProgress("verifying"))
            val output = AssistantProtocol.output(data)
            val functionCalls = output.filter { it.jsonObject["type"]?.jsonPrimitive?.content == "function_call" }
            if (functionCalls.isEmpty()) {
                var candidate: List<AssistantFact>? = null
                try {
                    val facts = AssistantProtocol.facts(OpenAiStudyProtocol.directPayload(data).toString())
                    candidate = facts
                    AssistantRules.verify(facts, tools.evidence)
                    require(facts.none { it.kind == AssistantFactKind.FACT } || tools.evidence.isNotEmpty())
                    require(tools.sourcesEnabled())
                    return@withTimeout AssistantRunResult(facts, tools.evidence, events, data.getValue("model").jsonPrimitive.content.take(100), tools.coverage(), tools.forumCoverage, discovery?.report())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: StudyAiException) {
                    throw e
                } catch (_: Exception) {
                    if (repaired || step == AssistantRules.MAX_STEPS - 1) throw StudyAiException("Answer evidence could not be verified", ChatGptDiagnostic(0, "answer_evidence_unverified", operation = "assistant", phase = "validation"))
                    repaired = true
                    input.addAll(output)
                    input += buildJsonObject {
                        put("role", "user")
                        put("content", AssistantProtocol.repairHint(candidate, tools.evidence))
                    }
                }
            } else {
                require(functionCalls.size <= 2 && calls + functionCalls.size <= AssistantRules.MAX_CALLS)
                input.addAll(output) // Includes opaque reasoning items required by reasoning models.
                functionCalls.forEach { raw ->
                    val call = raw.jsonObject
                    val id = call.getValue("call_id").jsonPrimitive.content
                    require(id.length in 1..160 && seenCalls.add(id))
                    val name = call.getValue("name").jsonPrimitive.content
                    if (call["namespace"]?.jsonPrimitive?.contentOrNull?.let { it == "uit" } == false) throw StudyAiException("Unsupported tool namespace", ChatGptDiagnostic(0, "unsupported_tool_namespace", operation = "assistant", phase = "tool_dispatch"))
                    if (name !in AssistantProtocol.toolNames(scope.online)) throw StudyAiException("Unsupported tool", ChatGptDiagnostic(0, "unsupported_tool", operation = "assistant", phase = "tool_dispatch"))
                    val arguments = call.getValue("arguments").jsonPrimitive.content
                    require(arguments.length <= 1000)
                    calls++
                    progress(AssistantProgress(name))
                    validateScope()
                    val result = try {
                        tools.call(name, Json.parseToJsonElement(arguments).jsonObject)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        "{\"error\":\"Selected source unavailable, arguments invalid, or evidence budget reached. Narrow the request or report UNKNOWN.\"}" to 0
                    }
                    validateScope()
                    events += AssistantToolEvent(name, result.second)
                    progress(AssistantProgress(name, result.second))
                    input += buildJsonObject {
                        put("type", "function_call_output")
                        put("call_id", id)
                        put("output", result.first)
                    }
                }
            }
        }
        throw StudyAiException("Assistant step limit reached", ChatGptDiagnostic(0, "assistant_step_limit", operation = "assistant", phase = "tool_loop"))
    }
}
