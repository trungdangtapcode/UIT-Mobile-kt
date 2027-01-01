package vn.edu.uit.mobile.daa

import io.ktor.client.request.*
import io.ktor.http.*
import java.util.Base64
import kotlinx.serialization.json.*
import vn.edu.uit.mobile.common.*
import vn.edu.uit.mobile.model.*
import vn.edu.uit.mobile.network.*

/** Academic reads for the current student portal; legacy Drupal remains separate. */
class UitPortalClient(private val transport: PortalTransport) {
    suspend fun timetable(): List<DaaTimetableSlot> = UitPortalParser.timetable(parseJson(transport.request("/api/sinh-vien/tkb/dang-ky")))
    suspend fun transcript(): AcademicTranscript = UitPortalParser.transcript(parseJson(transport.request("/api/sinh-vien/bang-diem")))
    suspend fun profile(): StudentProfile = UitPortalParser.profile(transport.request("/sinh-vien/ho-so").toString(Charsets.UTF_8))
    suspend fun profileDetails(): StudentProfileDetails = UitProfileParser.parse(transport.request("/sinh-vien/ho-so").toString(Charsets.UTF_8))
    suspend fun profileInsurance(): ProfileSection = UitProfileParser.insurance(parseJson(transport.request("/api/sinh-vien/bao-hiem")))
    suspend fun profilePortrait(): ByteArray = imageBytes(transport.request("/api/sinh-vien/anh-the"), 2 * 1024 * 1024)
    suspend fun profileScan(documentId: String): ProfileScan {
        val (document, source) = UitProfileParser.scanSource(transport.request("/sinh-vien/ho-so").toString(Charsets.UTF_8), documentId)
        val bytes = if (source.startsWith("data:")) {
            val comma = source.indexOf(',')
            if (comma < 0 || source.substring(0, comma).lowercase() !in setOf("data:image/jpeg;base64", "data:image/png;base64", "data:image/webp;base64", "data:application/pdf;base64") || source.length - comma - 1 > 16 * 1024 * 1024) throw InvalidResponseException("This scan is not a supported image or PDF")
            runCatching { Base64.getDecoder().decode(source.substring(comma + 1)) }.getOrElse { throw InvalidResponseException("This scan contains invalid file data") }
        } else {
            val url = MoodleUrlResolver.resolve("https://portal.uit.edu.vn", source)
            OriginGuardPlugin("https://portal.uit.edu.vn").validate(url)
            transport.request(url)
        }
        return ProfileScan(document.id, document.title, scanBytes(bytes, 12 * 1024 * 1024))
    }
    private fun imageBytes(bytes: ByteArray, limit: Int): ByteArray = bytes.also {
        if (it.size > limit || !isSupportedImage(it)) throw InvalidResponseException("The profile image is unavailable or unsupported")
    }
    private fun scanBytes(bytes: ByteArray, limit: Int): ByteArray = bytes.also {
        val pdf = it.size >= 5 && it.copyOfRange(0, 5).toString(Charsets.US_ASCII) == "%PDF-"
        if (it.size > limit || !(isSupportedImage(it) || pdf)) throw InvalidResponseException("The profile scan is unavailable or unsupported")
    }
    private fun isSupportedImage(it: ByteArray): Boolean {
        val jpeg = it.size >= 3 && it[0] == 0xff.toByte() && it[1] == 0xd8.toByte() && it[2] == 0xff.toByte()
        val png = it.size >= 8 && it.copyOfRange(0, 8).contentEquals(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a))
        val webp = it.size >= 12 && it.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "RIFF" && it.copyOfRange(8, 12).toString(Charsets.US_ASCII) == "WEBP"
        return jpeg || png || webp
    }
    suspend fun exams(): List<DaaExamSlot> {
        val term = parseJson(transport.request("/api/sinh-vien/tkb/dang-ky"))
        val semester = term.int("hocKy")
        val firstDate = term.list("rows").firstNotNullOfOrNull { parsePortalDate(it.str("startDate")) } ?: today()
        // yearId is an internal database ID, whereas this endpoint expects a year name.
        val year = if (firstDate.monthNumber >= 8) firstDate.year else firstDate.year - 1
        if (semester !in 1..3) throw InvalidResponseException("UIT Portal active term is invalid")
        return listOf("midterm", "final_term").flatMap { examination ->
            UitPortalParser.exams(
                parseJson(
                    transport.request("/api/sv/exam-schedule", HttpMethod.Post) {
                        contentType(ContentType.Application.Json)
                        setBody(obj("academic" to emptyList<String>(), "year_name" to year.toString(), "examination" to examination, "semester" to "semester_$semester").toString())
                    }
                )
            )
        }.distinctBy { "${it.classCode}:${it.examDate}:${it.examShift}:${it.startTime}:${it.room}" }
    }
}

object UitPortalParser {
    fun timetable(data: JsonElement): List<DaaTimetableSlot> {
        val rows = data.field("rows") as? JsonArray ?: throw InvalidResponseException("UIT Portal timetable rows are missing")
        return rows.flatMap { row ->
            val start = parsePortalDate(row.str("startDate")) ?: throw InvalidResponseException("UIT Portal timetable start date is invalid")
            val end = parsePortalDate(row.str("endDate")) ?: throw InvalidResponseException("UIT Portal timetable end date is invalid")
            row.list("slots").map { slot ->
                val day = slot.int("thu").let { if (it == 8) 7 else it - 1 }
                val first = slot.int("tietBatDau")
                val last = slot.int("tietKetThuc")
                if (day !in 1..7 || first !in 1..10 || last !in first..10 || end < start) throw InvalidResponseException("UIT Portal timetable slot is invalid")
                DaaTimetableSlot(row.str("code"), row.str("subjectCode"), row.str("subjectName"), row.int("credit"), day, first, last, slot.str("room"), row.str("lecturer"), start.toString(), end.toString(), row.int("weekly2").coerceAtLeast(1))
            }
        }
    }

    fun transcript(data: JsonElement): AcademicTranscript {
        val summary = data.field("bySemester").field("summary")
        fun score(value: String) = number(value)?.takeIf { it.isFinite() && it in 0.0..10.0 }
        val groups = data.field("bySemester").field("semester_groups") as? JsonArray
        val rowsMissing = groups == null ||
            groups.any { group ->
                val subjects = group.field("subjects") as? JsonArray
                subjects == null || subjects.any { it !is JsonObject }
            }
        if (rowsMissing && score(summary.str("gpa_accumulated")) == null && score(summary.str("gpa_all")) == null) {
            throw InvalidResponseException("UIT Portal transcript semesters are missing")
        }
        val semesters = if (rowsMissing) emptyList() else requireNotNull(groups)
        val earned = summary.int("accumulated_credits")
        val total = data.field("byCtdt").field("statistics").int("total_program_credit")
        return AcademicTranscript(
            semesters = semesters.map { semester ->
                val courses = semester.list("subjects").map { row ->
                    val weights = (row.field("weights") as? JsonObject)?.let { fields ->
                        fun percent(key: String) = number(fields.str(key))?.takeIf { it in 0.0..100.0 && it % 1.0 == 0.0 }?.toInt()
                        GradeWeights(percent("process"), percent("midterm"), percent("practice"), percent("final"))
                    }
                    val credits = number(row.str("number_of_credit"))?.takeIf { it in 0.0..Int.MAX_VALUE.toDouble() && it % 1.0 == 0.0 }?.toInt()
                    val totalScore = row.str("course_point").trim()
                    CourseGradeRow(
                        row.str("subject_code"), row.str("subject_name"), credits ?: 0,
                        score(row.str("process_point")), score(row.str("midterm_score")), score(row.str("practice_point")),
                        score(row.str("final_point")), score(totalScore), row.str("status_point").trim(),
                        row.str("id").takeIf { it.isNotBlank() }, weights,
                        incompleteCredits = credits == null,
                        invalidScore = totalScore.isNotEmpty() && score(totalScore) == null
                    )
                }
                val label = semester.str("semester_label").trim()
                val year = semester.str("year_name").trim().ifBlank { null }
                val name = when {
                    year == null || label.contains(year) -> label
                    label.isEmpty() -> year
                    else -> "$label · $year"
                }
                SemesterGradeSummary(
                    name,
                    score(semester.str("average_point")),
                    semester.int("total_credit"),
                    courses.filter { (it.totalScore ?: 0.0) >= 5.0 }.sumOf { it.credits },
                    courses,
                    year,
                    semester.str("semester_key").ifBlank { null }
                )
            },
            semesterRowsMissing = rowsMissing,
            cumulativeGpa = score(summary.str("gpa_accumulated")),
            overallGpa = score(summary.str("gpa_all")),
            attemptedCredits = summary.str("total_credits_all").toIntOrNull()?.takeIf { it >= 0 },
            totalCreditsEarned = earned,
            graduationProgress = total.takeIf { !rowsMissing && it > 0 }?.let { (earned * 100.0 / it).coerceIn(0.0, 100.0) }
        )
    }

    fun exams(data: JsonElement): List<DaaExamSlot> {
        val items = data.field("items") as? JsonArray ?: throw InvalidResponseException("UIT Portal exam items are missing")
        return items.mapNotNull { row ->
            val date = parsePortalDate(row.str("date")) ?: return@mapNotNull null
            val shift = Regex("\\d+").find(row.str("shift"))?.value?.toIntOrNull() ?: 0
            val time = Regex("\\d{1,2}:\\d{2}").find(row.str("start_time"))?.value?.let { value ->
                val parts = value.split(':')
                runCatching { kotlinx.datetime.LocalTime(parts[0].toInt(), parts[1].toInt()).toString() }.getOrNull()
            }
            if (time == null && shift !in 1..4) throw InvalidResponseException("UIT Portal exam start time is invalid")
            DaaExamSlot(row.str("section_class_code").ifBlank { row.str("section_class_id") }, row.str("subject_name").ifBlank { row.str("subject_code") }, shift, date.toString(), row.str("room"), startTime = time)
        }
    }

    fun profile(body: String): StudentProfile {
        val objects = flightObjects(body)
        val data = objects.firstOrNull { "studentCode" in it && "academic" in it } ?: throw InvalidResponseException("UIT Portal profile data is missing")
        val academic = data.field("academic")
        return StudentProfile(data.str("studentCode"), data.str("fullName"), parsePortalDate(data.field("personal").str("date_of_birth"))?.toString().orEmpty(), academic.str("faculty_name"), academic.str("training_program"))
    }

    internal fun flightObjects(body: String): List<JsonObject> = PortalFlightReader.objects(body)
}
