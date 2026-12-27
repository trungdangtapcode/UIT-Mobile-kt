package vn.edu.uit.mobile.domain

import java.math.BigDecimal
import kotlinx.datetime.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import vn.edu.uit.mobile.common.dateAt
import vn.edu.uit.mobile.model.*

class StudentGradesTest {
    private fun course(code: String, credits: Int, grade: Double?, status: String = "normal") = CourseGradeRow(code, "Same title", credits, null, null, null, null, grade, status)
    private fun grades(vararg terms: List<CourseGradeRow>) = StudentRecord.Grades(
        StudentProvenance(StudentSection.GRADES, "/api/sinh-vien/bang-diem", "bySemester", 1, "fixture-v1"),
        AcademicTranscript(terms.mapIndexed { index, rows -> SemesterGradeSummary("term $index", 8.5, 99, 98, rows) }, 8.25, 87, overallGpa = 8.0)
    )

    @Test fun recognizeDisclosedScoresWithoutTreatingEveryScholarshipDateAsAGrade() {
        val personal = listOf(
            "ĐTB của em là 8,25. Có đủ điều kiện học bổng không?",
            "ĐTBTL8.1 đủ nhận học bổng không?",
            "Em được 8,25 điểm có đủ điều kiện học bổng không?",
            "Em được 8điểm có đủ điều kiện không?",
            "Mình có điểm tổng kết 8.2, xét học bổng được không?",
            "GPA 8.275 có đủ để xin học bổng không?",
            "Tôi đạt 8.25/10, có xin học bổng được không?",
            "My term average is 8.20. Can I get a scholarship?",
            "I got 8. Can I apply for a scholarship?",
            "Em đạt 8 có xin được học bổng không?",
            "I scored 8.25. Can I apply for a scholarship?"
        )
        personal.forEach {
            assertTrue(StudentQuestions.sensitive(it), it)
            assertTrue(StudentQuestions.routedPrivately(it), it)
        }
        assertNull(StudentQuestions.parse("GPA > 8.275").target)
        listOf(
            "Quy định xét học bổng theo GPA HK2 năm học 2026–2027?",
            "Điểm chuẩn xét học bổng là bao nhiêu?",
            "Học bổng nào cộng 5 điểm rèn luyện?",
            "Tôi có thể xem danh sách học bổng ở địa điểm nào trong 2 ngày tới?",
            "Tôi có thể nhận học bổng ngày 5/10 không?",
            "Em được 1 suất học bổng thì có thể đăng ký thêm không?",
            "I got 2 scholarships. What is the policy?",
            "GPA policy for semester 2 scholarships?"
        ).forEach {
            assertFalse(StudentQuestions.sensitive(it), it)
            assertFalse(StudentQuestions.routedPrivately(it), it)
        }
    }

    @Test fun separateReportedMetricsSurviveMissingRows() {
        val data = grades()
        val values = StudentGrades.reported(data)
        assertEquals(listOf(AverageMetric.CUMULATIVE, AverageMetric.OVERALL), values.map { it.metric })
        assertEquals(GradeBlock.MISSING_ROWS, StudentGrades.reconcile(data, AverageMetric.CUMULATIVE).blocked)
        assertEquals(BigDecimal("8.25"), StudentGrades.reconcile(data, AverageMetric.CUMULATIVE).reported)
        assertNotEquals(values.first().id, values.last().id)
    }

    @Test fun refuseToInferAnOfficialRuleOrTreatEarnedCreditsAsTheDenominator() {
        val data = grades(listOf(course("A", 3, 8.0)))
        val policy = AcademicPolicy.UIT_790_2022
        assertEquals(GradeBlock.UNVERIFIED_RULE, StudentGrades.reconcile(data, AverageMetric.CUMULATIVE).blocked)
        assertEquals(GradeBlock.UNKNOWN_SCALE, StudentGrades.reconcile(data, AverageMetric.CUMULATIVE, policy = policy).blocked)
        assertEquals(GradeBlock.AMBIGUOUS_ATTEMPT, StudentGrades.reconcile(data, AverageMetric.OVERALL, policy = policy, scale = 10).blocked)
        val complete = StudentGrades.reconcile(data, AverageMetric.OVERALL, policy = policy, scale = 10, equivalentCodes = emptyMap(), excluded = emptySet())
        assertEquals(3, complete.credits)
        assertFalse(complete.mismatch)
        assertTrue(complete.verifies(complete.id, BigDecimal("8")))
        assertFalse(complete.verifies(complete.id, BigDecimal("9")))
        assertFalse(complete.verifies("other-snapshot", BigDecimal("8")))
        assertNotEquals(complete.id, complete.copy(policy = "later").id)
    }

    @Test fun repeatAndEquivalentAttemptsKeepTheirLineageAndHighestGrade() {
        val data = grades(
            listOf(course("A", 3, 7.0), course("B", 2, 4.0), course("SPORT", 2, 9.0)),
            listOf(course("A", 3, 9.0), course("A2", 3, 6.0), course("C", 1, 8.0), course("T", 3, null, "BL"))
        )
        fun calculated(metric: AverageMetric) = StudentGrades.reconcile(data, metric, policy = AcademicPolicy.UIT_790_2022, scale = 10, equivalentCodes = mapOf("A2" to "A"), excluded = setOf("SPORT"))
        val cumulative = calculated(AverageMetric.CUMULATIVE)
        assertEquals(7, cumulative.rows.size)
        assertEquals(4, cumulative.credits)
        assertEquals(2, cumulative.rows.count { it.treatment == GradeTreatment.PREVIOUS_ATTEMPT })
        assertEquals(BigDecimal("8.75"), cumulative.displayed)
        assertTrue(cumulative.mismatch)
        assertEquals(6, calculated(AverageMetric.OVERALL).credits)
        assertEquals(GradeTreatment.SPECIAL, cumulative.rows.last().treatment)
    }

    @Test fun projectionRetainsUnresolvedInputsAndDoesNotChangeThePortal() {
        val data = grades(listOf(course("A", 3, 8.0), course("B", 4, null), course("C", 2, null, "I"), course("D", 2, null, "M"), course("E", 2, null, "exempt")))
        val cached = StudentGrades.project(data, "term 0", emptyMap())
        assertEquals(GradeBlock.MISSING_SCORE, cached.blocked)
        assertNull(cached.displayed)
        assertEquals(BigDecimal("9.77"), StudentGrades.requiredAverage(cached, BigDecimal("9"), true).value)
        val key = cached.rows[1].key
        val projection = StudentGrades.project(data, "term 0", mapOf(key to BigDecimal.TEN))
        assertTrue(projection.hypothetical)
        assertEquals(BigDecimal("9.14"), projection.displayed)
        assertEquals(7, projection.credits)
        assertNull(data.transcript.semesters.single().courses[1].totalScore)
        assertThrows(IllegalArgumentException::class.java) { StudentGrades.project(data, "term 0", mapOf(key to BigDecimal("10.01"))) }
        assertThrows(IllegalArgumentException::class.java) { StudentGrades.project(data, "term 0", mapOf(cached.rows[0].key to BigDecimal.TEN)) }
        assertEquals(GradeBlock.NO_CREDITS, StudentGrades.project(grades(listOf(course("A", 0, 8.0))), "term 0", emptyMap()).blocked)
        assertEquals(GradeBlock.UNKNOWN_STATUS, StudentGrades.project(grades(listOf(course("A", 3, 8.0, "replaced"))), "term 0", emptyMap()).blocked)
        assertEquals(BigDecimal("8.01"), StudentGrades.project(grades(listOf(course("A", 1, 8.0), course("B", 1, 8.01))), "term 0", emptyMap()).displayed)
    }

    @Test fun requiredAverageMatchesAnIndependentSearchInHundredths() {
        val random = kotlin.random.Random(106)
        repeat(5000) {
            val known = random.nextInt(1, 31)
            val pending = random.nextInt(1, 31)
            val score = random.nextInt(0, 1001)
            val goal = random.nextInt(0, 1001)
            val strict = random.nextBoolean()
            val data = grades(listOf(course("A", known, score / 100.0), course("B", pending, null)))
            val trace = StudentGrades.project(data, "term 0", emptyMap())
            val actual = StudentGrades.requiredAverage(trace, BigDecimal.valueOf(goal.toLong(), 2), strict)
            // Enumerating hundredths avoids using the solver's division and rounding rules as the oracle.
            val minimum = (goal + if (strict) 1 else 0) * (known + pending)
            val expected = (0..1000).firstOrNull { candidate -> score * known + candidate * pending >= minimum }
            assertEquals(expected != null, actual.feasible)
            if (expected != null) assertEquals(expected, requireNotNull(actual.value).movePointRight(2).intValueExact())
        }
    }

    @Test fun finalExamRequiresKnownWeightsAndCompletedComponents() {
        val partial = course("AA", 3, null)
        assertEquals(GradeBlock.INVALID_WEIGHTS, StudentGrades.requiredFinal(partial, BigDecimal("8")).unavailable)
        val weighted = partial.copy(weights = GradeWeights(20, 30, 0, 50), processScore = 9.0)
        assertEquals(GradeBlock.MISSING_COMPONENT, StudentGrades.requiredFinal(weighted, BigDecimal("8")).unavailable)
        assertEquals(BigDecimal("7.60"), StudentGrades.requiredFinal(weighted.copy(midtermScore = 8.0), BigDecimal("8")).value)
        assertFalse(StudentGrades.requiredFinal(weighted.copy(midtermScore = 7.0), BigDecimal.TEN).feasible)
    }

    @Test fun neverMixYearsAndDoNotGuessAmbiguousTermOrPolicy() {
        val old = grades(listOf(course("A", 2, 7.0))).transcript.semesters.single()
            .copy(semesterName = "HK1 · 2025-2026", year = "2025-2026", termKey = "semester_1")
        val current = old.copy(semesterName = "HK1 · 2026-2027", year = "2026-2027")
        val next = current.copy(semesterName = "HK2 · 2026-2027", termKey = "semester_2")
        val at = dateAt(LocalDate(2026, 12, 20), LocalTime(15, 0))
        val terms = listOf(old, current, next)
        val question = StudentQuestions.parse("GPA học kỳ 1 năm 2026-2027 lớn hơn 8,75?")
        assertEquals(BigDecimal("8.75"), question.target)
        assertEquals(current, StudentGrades.selectTerm(terms, question, at))
        assertEquals(old, StudentGrades.selectTerm(terms, question.copy(year = "2025"), at))
        assertNull(StudentGrades.selectTerm(terms, question.copy(year = "2024"), at))
        assertNull(StudentGrades.selectTerm(terms, StudentQuestions.parse("GPA"), at))
        val selected = question.copy(selectedTerm = next.semesterName)
        assertEquals(next, StudentGrades.selectTerm(terms, StudentQuestions.parse("Nếu được 10?", selected), at))
        val historical = question.copy(year = "2025", selectedTerm = old.semesterName)
        for (prompt in listOf("GPA kỳ này lớn hơn 9 thì sao?", "My GPA this semester", "GPA ki nay", "Current term GPA")) {
            val currentQuery = StudentQuestions.parse(prompt, historical)
            assertNull(currentQuery.term)
            assertNull(currentQuery.year)
            assertNull(currentQuery.selectedTerm)
            assertEquals(current, StudentGrades.selectTerm(listOf(old, current), currentQuery, at))
        }
        val ambiguous = grades().copy(transcript = AcademicTranscript(listOf(old, old)))
        assertEquals(GradeBlock.UNKNOWN_TERM, StudentGrades.project(ambiguous, old.semesterName, emptyMap()).blocked)
        val partial = grades(listOf(course("A", 1, 6.0)), emptyList())
        assertEquals(GradeBlock.MISSING_ROWS, StudentGrades.reconcile(partial, AverageMetric.CUMULATIVE).blocked)
        val inconsistent = grades(listOf(course("A", 1, 6.0)))
        val conflict = StudentGrades.reconcile(inconsistent, AverageMetric.OVERALL, policy = AcademicPolicy.UIT_790_2022, scale = 10, equivalentCodes = mapOf("A" to "B", "B" to "C"), excluded = emptySet())
        assertEquals(GradeBlock.AMBIGUOUS_ATTEMPT, conflict.blocked)
    }

    @Test fun incompleteCourseInputsNeverProduceAnAverageAndRequirementsIncludeTheEquation() {
        val missing = course("A", 0, 5.0).copy(incompleteCredits = true)
        val invalid = course("B", 3, null).copy(invalidScore = true)
        for (row in listOf(missing, invalid)) {
            val result = StudentGrades.project(grades(listOf(row, course("C", 3, 10.0))), "term 0", emptyMap())
            assertEquals(GradeBlock.INCOMPLETE_COURSE, result.blocked)
            assertNull(result.displayed)
        }
        val pending = course("P", 2, null)
        val trace = StudentGrades.project(grades(listOf(course("A", 3, 8.0), pending)), "term 0", emptyMap())
        assertFalse(StudentGrades.requiredAverage(trace, BigDecimal.TEN, true).feasible)
        assertEquals(GradeBlock.OUT_OF_RANGE, StudentGrades.requiredAverage(trace, BigDecimal("9.001"), true).unavailable)
        assertEquals(GradeBlock.OUT_OF_RANGE, StudentGrades.requiredFinal(pending, BigDecimal("12")).unavailable)
        val equation = requireNotNull(StudentGrades.requiredAverage(trace, BigDecimal("8.50"), true).equation)
        assertEquals(BigDecimal("8.51"), equation.target)
        assertEquals(5, equation.totalWeight)
        assertEquals(2, equation.remainingWeight)
        assertEquals(0, equation.knownPoints.compareTo(BigDecimal("24")))
    }

    @Test fun ordinaryStudentPromptsRouteLocallyAndPublicQuestionsStayPublic() {
        val kinds = mapOf(
            "What classes do I have today?" to StudentQuestionKind.TIMETABLE,
            "What is my remaining tuition balance?" to StudentQuestionKind.TUITION,
            "Đăng ký khám sức khỏe giúp tôi" to StudentQuestionKind.READ_ONLY,
            "Tôi đã khám sức khỏe ở nơi khác rồi thì có cần khám lại ở UIT không?" to StudentQuestionKind.HELP,
            "Hạn cập nhật tài khoản ngân hàng để nhận học bổng theo Nghị định 179 là khi nào?" to StudentQuestionKind.HELP,
            "Lịch khám của tôi" to StudentQuestionKind.HEALTH_APPOINTMENT,
            "Tính tài khoản theo MSSV 00000000" to StudentQuestionKind.SENSITIVE_INPUT,
            "GPA hiện tại của tôi là bao nhiêu?" to StudentQuestionKind.GPA,
            "Tôi nên làm gì để GPA kỳ này lớn hơn 9?" to StudentQuestionKind.PROJECT,
            "Nếu tất cả môn còn lại tôi đều được 10 thì GPA kỳ này cao nhất có thể đạt bao nhiêu?" to StudentQuestionKind.MAXIMUM,
            "Vì sao GPA bạn tính khác số trên Portal?" to StudentQuestionKind.EXPLAIN_GPA,
            "Bài nào của tôi đã quá hạn nhưng vẫn còn được nộp?" to StudentQuestionKind.DEADLINES,
            "Dựa trên lịch học và deadline của tôi, tối nay tôi nên ưu tiên làm việc gì?" to StudentQuestionKind.PRIORITIES
        )
        kinds.forEach { (prompt, kind) -> assertEquals(kind, StudentQuestions.parse(prompt).kind, prompt) }
        assertFalse(StudentQuestions.routedPrivately("Summarize the deadline from this post"))
        assertFalse(StudentQuestions.routedPrivately("Quy định GPA học bổng là gì?"))
        assertTrue(StudentQuestions.routedPrivately("GPA mình 8.2 có đủ điều kiện nhận học bổng không?"))
        assertTrue(StudentQuestions.routedPrivately("CPA em 8,2 xin được học bổng không?"))
        assertTrue(StudentQuestions.routedPrivately("GPA minh du dieu kien hoc bong khong?"))
        assertTrue(StudentQuestions.routedPrivately("GPA8.2 xin học bổng được không?"))
        assertFalse(StudentQuestions.routedPrivately("How to find the GPA policy for this scholarship?"))
        assertTrue(StudentQuestions.routedPrivately("Scholarship eligibility for a GPA of 8.2?"))
        assertTrue(StudentQuestions.routedPrivately("GPA của tôi có đủ điều kiện không?"))
        assertTrue(StudentQuestions.routedPrivately("My deadlines"))
        assertTrue(StudentQuestions.routedPrivately("Số tài khoản của tôi 00000000"))
        assertNull(StudentQuestions.parse("GPA > 10.5").target)
        assertNull(StudentQuestions.parse("GPA > 9.888").target)
        assertFalse(StudentQuestions.parse("GPA >= 9").strict)
    }

    @Test fun followUpsRetainTheTargetOnlyInThisConversation() {
        val plan = StudentQuestions.parse("GPA ky nay lon hon 9 thi can lam gi?")
        assertEquals(StudentQuestionKind.PROJECT, plan.kind)
        assertEquals(BigDecimal("9"), plan.target)
        assertTrue(plan.strict)
        val fixed = StudentQuestions.parse("Nếu môn nhiều tín chỉ nhất chỉ được 8 điểm?", plan)
        assertEquals(StudentQuestionKind.FIX_HEAVIEST, fixed.kind)
        assertEquals(BigDecimal("8"), fixed.assumedScore)
        assertEquals(plan.target, fixed.target)
        assertEquals(StudentQuestionKind.FINAL_EXAM, StudentQuestions.parse("Vậy cần bao nhiêu điểm cuối kỳ?", fixed).kind)
        assertEquals(StudentQuestionKind.HELP, StudentQuestions.parse("Nơi nhận quà đầu năm học?").kind)
        assertEquals(StudentQuestionKind.READ_ONLY, StudentQuestions.parse("Cập nhật tài khoản ngân hàng và đăng ký khám sức khỏe giúp tôi.").kind)
        val deadlines = StudentQuestions.parse("Tuần này tôi có deadline nào?")
        assertEquals(StudentPeriod.NEXT_WEEK, StudentQuestions.parse("Còn tuần sau thì sao?", deadlines).period)
        assertEquals(StudentQuestionKind.DEADLINES, StudentQuestions.parse("Còn tuần sau?", deadlines).kind)
        val day = LocalDate(2026, 12, 27)
        val next = StudentWindow.of(StudentPeriod.NEXT_WEEK, dateAt(day, LocalTime(20, 0)))
        assertEquals(LocalDate(2026, 12, 28), next.first)
        assertEquals(LocalDate(2027, 1, 3), next.last)
    }
}
