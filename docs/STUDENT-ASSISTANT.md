# My UIT data

This screen answers questions about the selected student's saved academic
records. It works offline. It has no AI provider, gateway, web search, account
write, attachment download or transcript export capability.

## First use

1. Open **Today → Ask UIT Assistant → My UIT data**. The source panel in a
   public workspace also offers this entry.
2. Choose one linked account. Select only the categories needed for your
   question. Every category starts off. Unavailable categories have a sign-in
   action. Account selection uses the linked service identity, never a student
   number typed into chat.
3. Tap **Use selected data**. Choose a suggested question or type a question
   about your timetable, deadlines, tuition or grades. Recognized questions
   from the ordinary assistant composer can lead directly to the permission
   screen. The requested category is marked and remains unchecked.
4. Review the source and last successful save time. **Refresh this answer**
   reads only its categories. For upcoming Moodle deadlines the calendar
   request also covers the last 30 days to find recent personal extensions.
   A failed refresh keeps the prior data and date.
5. Choose the lock row or settings icon to adjust access. **Revoke access and
   clear chat** removes the grant, questions, answers and pending work. The
   trash action clears turns and the unsent draft while retaining the
   current category choices.

## Boundaries

The account adapter reads only the selected snapshot row. The combined
home-screen snapshot can include several accounts and is never an assistant
data source. The Academic screen takes profile, transcript and student services
from one Portal account. The first linked Portal account takes precedence over
legacy DAA data. A missing section stays unavailable for that person even if a
second account has a complete record.
The Portal account created by the unified sign-in is paired only with an
unambiguous Courses session from the expected origin and the same positive
service identity. Unrelated Moodle sessions stay separate. A change to a
linked service lease invalidates the private conversation.

The grant covers one account and a set of categories. The app checks the
grant revision and selected session before a read and again before publishing
its result. Replacing or removing the account, changing categories, revoking
or clearing the chat cancels incompatible work. A late result cannot populate
a newer conversation. Closing the private screen stops an ongoing read.
The grant and up to twelve turns live in the activity's view model. Ending the
app process clears them. They do not enter the public assistant store, model
input, exports, analytics or diagnostic reports.

Clearing the chat does not delete the normal Room cache used by other screens.
Removing a linked account clears the corresponding service cache. The
[Privacy Policy](PRIVACY-AND-TERMS.md) describes app storage and backup limits.

| Category | Source contract | Fields available in the private conversation |
| --- | --- | --- |
| Academic transcript | Portal `GET /api/sinh-vien/bang-diem` | Reported averages, semesters, course attempts, credits, scores, statuses and supplied weights |
| Timetable | Portal `GET /api/sinh-vien/tkb/dang-ky` | Class code, title, lesson times and room for the requested window |
| Moodle deadlines | Courses AJAX `core_calendar_get_calendar_monthly_view`, with bounded `mod_assign_get_submission_status` on refresh | Task, course, due time, known submission state and current permission when available |
| Tuition | Existing Portal `POST /api/sv/tuition` field-list read | Term, remaining amount, due dates, extension and payment status |

The last endpoint is the same read operation used by Student Services. It
does not initiate a payment. The assistant record omits bank details, payment
history, notes, profile fields and documents. Health appointment questions
link to the [Portal appointment page](https://portal.uit.edu.vn/sinh-vien/kham-suc-khoe).
There is no verified appointment read in this adapter. It cannot tell whether
a particular student is exempt, registered or eligible.

## Dates, sources and missing data

Times use Vietnam local time. Weeks begin on Monday. The next 48 hours start
at the question time. The overdue window spans the preceding 30 days. Time
ranges include the start and exclude the end. The timetable uses the Portal
schedule. Students should also check instructor cancellations and make-up
notices. A missing snapshot has a different message from an empty result.

A record includes its service path, field, section-specific successful save
time and a local version digest. Expand **Source and timestamp** to inspect
them. Legacy data without a successful section timestamp remains undated.
A failure, an incomplete result, an unknown timestamp or a timestamp more
than 24 hours old triggers a warning. For a multi-month calendar, the oldest
covered successful month determines freshness.

A deadline refresh checks at most eight distinct relevant assignments, using
a 15-second budget for status reads. The adapter uses AJAX only and never opens
an assignment page to infer submission. Calendar action buttons are insufficient
to establish permission. A positive result requires explicit submission access,
enabled submissions, an unlocked attempt and a pending state. Missing fields,
unavailable methods and stale events stay unresolved. Submission permissions
exist only for the current answer. Submitted tasks are hidden. Display limits
are 12 deadlines, 25 meetings and six tuition periods, with omitted counts shown.

For an upcoming window the adapter considers assignments from the previous
30 days as well as the requested dates. It checks tasks already due in the
window first, then recent earlier deadlines. Hitting the eight-assignment or
time limit marks coverage as incomplete. An extension with an original date
outside that lookback may be missed if no override is already cached.

The effective deadline determines which answer contains a task. For example,
an assignment originally due yesterday with a personal extension until this
evening belongs in the next 48 hours and leaves the overdue list. The app
keeps the override and check time with the account's calendar event in Room.
A later calendar read preserves it only when the event, assignment, course
and original due time still agree. An explicit zero from the submission API
clears it. A missing field preserves the last known value. Schedule, Today,
Inbox and the widget consume the projected event time while the source month
still determines which calendar read can remove it.

## Reading official values

The Portal presents two different summary metrics. The app preserves their
labels in the localized interface and displays each available value.

| Metric | Portal field relative to `bySemester` |
| --- | --- |
| Cumulative GPA | `summary.gpa_accumulated` |
| Overall GPA | `summary.gpa_all` |
| Semester GPA | `semester_groups[].average_point` |

If the server returns a GPA summary without the semester list or omits
course collections, the app updates the summary and retains the last
complete semester rows for that account. Both the assistant and Academic
show the older row timestamp separately, including when that timestamp is
unknown. The app skips official reconciliation for that combination. An
explicit empty semester array clears the old rows.

The lowest reported semester average compares available semester summaries
from a complete response. It does not establish which course caused a change. The transcript
sheet shows the selected term's course and component scores from the same
account. If the term is ambiguous, select it in the answer. The next grade
question can reuse that selection. Asking about the current term clears
previously selected historical years and semesters. If multiple terms still
qualify, the student chooses one. A refresh that cannot identify the same
term requires an explicit selection again.

For official reconciliation, the [published credit-system regulation,
Articles 24–25, printed pages 20–21](https://daa.uit.edu.vn/sites/daa/files/202309/790-qd-dhcntt_28-9-22_quy_che_dao_tao.pdf#page=20)
is a reference. The Portal contract inspected on 2026-12-27 did not establish
the complete applicable program, cohort rules, equivalences and exclusions.
The app therefore preserves the reported values and discloses the unresolved
rule. It does not infer a four-point conversion or substitute earned credits
for an unknown denominator.

The deterministic policy check has separate inputs for policy version, scale,
excluded courses and equivalences. It keeps all attempts, associates the
eligible best attempt with its original term and distinguishes a failed attempt
from an exempt or ungraded row. Tests cover the reference policy with controlled
inputs. The production adapter supplies no automatic policy assignment.
An official recalculation remains unavailable without that evidence.

## Editable semester scenarios

**Try a calculation** creates a local hypothetical ten-point scenario. The
selected semester supplies credits and completed scores. An editable field
represents each pending score. Completed results remain fixed. Zero-credit,
exempt and I, M or BL rows are outside this scenario. Missing credits, unknown
statuses, invalid scores and ambiguous terms prevent a definitive average.

The current target, strict comparison and per-course edits belong to the
private turn. A follow-up uses the edited scenario only for the same account,
semester and transcript version. Changing the account or permissions clears
private turns. A new snapshot or a different semester can use values stated
in the new question, with no estimates inherited from the old record. Asking
for an all-tens scenario or fixing the highest-credit course replaces earlier
course estimates for that scenario.

For included credits $c_i$ and scores $g_i$, the numerator is
$N = \sum_i c_i g_i$ and the denominator is $D = \sum_i c_i$. The estimated
average is $N / D$ for $D > 0$. The phone uses decimal arithmetic for products
and totals. The displayed scenario rounds half up to two decimals. The trace
shows each course, its inclusion or exclusion, the credit total and the weighted
sum. The local calculation identifier binds the snapshot, policy, metric, rows
and estimates. The provider never supplies an academic number.

For $P$ pending credits and target $T$, the required average is
$\max(0, (T(D+P)-N)/P)$, rounded upward to two decimals. A strict target of
**above 9** uses 9.01 as a conservative planning threshold. This rule concerns
the local scenario. Term-level institutional rounding may differ. If a result
exceeds ten, the app shows that the assumed target is unreachable. Students
can assign ten to all remaining courses or reset estimates.

For example, a hypothetical completed three-credit course at 8 and four
remaining credits give $(9.01 \times 7 - 24) / 4 = 9.7675$. The required
average shown is **9.77**. Assigning 10 to the remaining credits gives
$64 / 7$, displayed as **9.14**. These numbers come from a test fixture.

For a course target $G$ and percentage weights $w_i$, the final-exam
requirement is $(100G - \sum_i w_i g_i) / w_{final}$. All weights must be
known and total 100, the final weight must be positive, and each other
nonzero component needs a recorded score. A missing mark never becomes zero.
The result rounds upward to two decimals. A semester target is never used
implicitly as an individual course target. Individual exam minima or special
grading decisions may still apply.

## Verification

The [evaluation record](research/ASSISTANT-DISCOVERY-EVALUATION.md) lists
anonymous retrieval, the separate private comparison and remaining release
gates. All committed phone tests for personal records use synthetic accounts.
