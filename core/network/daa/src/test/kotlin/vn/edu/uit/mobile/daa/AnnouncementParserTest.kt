package vn.edu.uit.mobile.daa

import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import vn.edu.uit.mobile.domain.*

class AnnouncementParserTest {
    private val source = AnnouncementSource.PORTAL
    private val html = """<main></main><div hidden><a href="/bai-viet/scholarship"><span>Thông báo chung</span><h3>Đăng ký học bổng</h3><p>Excerpt</p><p>03/11/2026</p></a><a href="/bai-viet?category=thong-bao&amp;page=2">2</a></div>"""

    @Test fun observedPublicListFragmentsParseForEverySupportedSource() {
        val names = listOf("portal", "ctsv", "oep", "youth", "research", "faculty")
        AnnouncementSource.entries.zip(names).forEach { (source, file) ->
            val raw = javaClass.getResource("/announcements/$file.html")!!.readText()
            val result = AnnouncementParser.list(source, 0, raw)
            assertTrue(result.items.isNotEmpty(), source.name)
            assertTrue(result.items.all { it.title.isNotBlank() && it.source == source && it.publishedDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }, source.name)
        }
    }

    @Test fun streamedPortalHtmlPreservesDateTitleAndPaginationWithoutJavaScript() {
        val page = AnnouncementParser.list(source, 0, html)
        assertEquals("2026-11-03", page.items.single().publishedDate)
        assertEquals(AnnouncementTopic.SCHOLARSHIP, page.items.single().topic)
        assertTrue(page.more)
        assertEquals("Excerpt", page.items.single().excerpt)
    }

    @Test fun uitNewsIgnoresNavigationAndUsesOneBasedPagination() {
        val news = AnnouncementSource.UIT_NEWS
        val page = AnnouncementParser.list(news, 0, """<a href="/bai-viet/menu">Navigation</a><main><section><div><h3><a href="/bai-viet/news">Campus</a></h3><div><span>20-07-2026</span></div><div class="line-clamp-5">Intro</div></div><a href="?page=2">Next</a></section></main>""")
        assertTrue(page.more)
        assertEquals("https://www.uit.edu.vn/thong-tin-thong-bao?page=2", news.page(1))
        val item = page.items.single()
        assertEquals("2026-07-20", item.publishedDate)
        assertEquals("Intro", item.excerpt)
        val article = AnnouncementParser.article(item, """<main><article><h1>Campus update</h1><p class="italic">21-07-2026</p><div class="rich-text-content"><p>Full text</p></div></article></main>""")
        assertEquals("2026-07-21", article.publishedDate)
        assertEquals("<p>Full text</p>", article.bodyHtml)
        assertNull(AnnouncementUrls.article("/sinh-vien/ho-so", news))
    }

    @Test fun ctsvSearchAcceptsOnlyCompiledPublicTermsAndCanonicalArticles() = runTest {
        val terms = CampusVocabulary.query("Hiện tại UIT trả học bổng qua ngân hàng nào? 00000000").terms
        assertEquals(listOf("ngân hàng", "học bổng"), terms.map { it.publicPhrase })
        val page = """<ol class="search-results node-results">
           <li class="search-result"><h3 class="title"><a href="https://ctsv.uit.edu.vn/bai-viet/change">Bank update</a></h3><p class="search-snippet">Intro <strong>only</strong></p></li>
           <li class="search-result"><h3 class="title"><a href="https://evil.example/bai-viet/other">Other site</a></h3></li>
           <li class="search-result"><h3 class="title"><a href="/sinh-vien/ho-so">Profile</a></h3></li>
           <li class="search-result"><h3 class="title"><a href="/bai-viet/other?auth=token">Query</a></h3></li>
        </ol><a href="/search/node/test?page=1">Next</a>"""
        var requests = 0
        val client = PublicAnnouncementClient(
            HttpClient(
                MockEngine { request ->
                    requests++
                    assertEquals(HttpMethod.Get, request.method)
                    assertEquals("ctsv.uit.edu.vn", request.url.host)
                    assertEquals("/search/node/ngân hàng học bổng", request.url.encodedPath.decodeURLPart())
                    assertNull(request.headers[HttpHeaders.Cookie])
                    assertNull(request.headers[HttpHeaders.Authorization])
                    respond(page, headers = headersOf(HttpHeaders.ContentType, "text/html"))
                }
            )
        )
        val result = client.searchCtsv(terms, 0)
        assertTrue(result.more)
        assertEquals("Intro only", result.items.single().excerpt)
        assertTrue(result.items.single().bodyHtml.isEmpty())
        assertTrue(runCatching { client.searchCtsv(listOf(CampusTerm("confidential", emptyList())), 0) }.isFailure)
        assertTrue(runCatching { client.searchCtsv(terms, 3) }.isFailure)
        assertTrue(runCatching { AnnouncementParser.ctsvSearch(0, "<form>Sign in</form>") }.isFailure)
        assertEquals(1, requests)
    }

    @Test fun portalSearchSendsOnlyTheCompiledPhraseAndRecognizesFilteredPagination() = runTest {
        val term = CampusVocabulary.query("Đăng ký học phần 2026–2027, hồ sơ 00000000").terms.single()
        val resultPage = """
            <a href="/bai-viet/amendment"><h3>Schedule amendment</h3><p>11/08/2026</p></a>
            <a href="/bai-viet?category=thong-bao&amp;q=%C4%91%C4%83ng+k%C3%BD+h%E1%BB%8Dc+ph%E1%BA%A7n&amp;page=2">Next</a>
        """.trimIndent()
        val emptyPage = """
            <form action="/bai-viet"><input name="category" value="thong-bao"></form>
            <p>0 kết quả cho "đăng ký học phần"</p>
        """.trimIndent()
        var requests = 0
        val client = PublicAnnouncementClient(
            HttpClient(
                MockEngine { request ->
                    assertEquals("portal.uit.edu.vn", request.url.host)
                    assertEquals("/bai-viet", request.url.encodedPath)
                    assertEquals("đăng ký học phần", request.url.parameters["q"])
                    assertEquals("thong-bao", request.url.parameters["category"])
                    assertNull(request.headers[HttpHeaders.Cookie])
                    assertNull(request.headers[HttpHeaders.Authorization])
                    val html = if (++requests == 1) {
                        assertNull(request.url.parameters["page"])
                        resultPage
                    } else {
                        assertEquals("2", request.url.parameters["page"])
                        emptyPage
                    }
                    respond(html, headers = headersOf(HttpHeaders.ContentType, "text/html"))
                }
            )
        )
        val first = client.searchPortal(term, 0)
        assertEquals("Schedule amendment", first.items.single().title)
        assertTrue(first.more)
        assertTrue(client.searchPortal(term, 1).items.isEmpty())
        assertTrue(runCatching { client.searchPortal(CampusTerm("private", emptyList()), 0) }.isFailure)
        assertEquals(2, requests)
    }

    @Test fun unknownTemplateFailsInsteadOfReplacingGoodCacheWithAnEmptyList() {
        assertThrows(IllegalStateException::class.java) { AnnouncementParser.list(source, 0, "<h1>Sign in</h1>") }
    }

    @Test fun articleKeepsFormattingTablesImagesAndAttachmentsAndRemovesExecutableMarkup() {
        val article = AnnouncementParser.article(AnnouncementParser.list(source, 0, html).items.single(), """<article><h1>Scholarship</h1><time>03/11/2026</time><div class="prose-content"><p><b>Deadline</b> <a href="/uploads/rules.pdf">Rules</a></p><table><tr><th>Type</th><th>Due</th></tr><tr><td>One</td><td>Tomorrow</td></tr></table><img src="/uploads/poster.png" onerror="alert(1)"><script>bad()</script><form action="/change">Submit</form></div></article>""")
        assertFalse(article.bodyHtml.contains("script"))
        assertFalse(article.bodyHtml.contains("onerror"))
        assertFalse(article.bodyHtml.contains("form"))
        assertTrue(article.bodyHtml.contains("https://portal.uit.edu.vn/uploads/rules.pdf"))
        val blocks = AnnouncementParser.blocks(article)
        assertTrue(blocks.any { it.kind == ForumBlockKind.TABLE })
        assertTrue(blocks.any { it.kind == ForumBlockKind.IMAGE })
    }

    @Test fun observedPortalMediaRouteIsAllowedWithoutAllowingPersonalProfileApis() {
        assertTrue(AnnouncementUrls.publicAsset("https://portal.uit.edu.vn/media/ir.attachment/36566701/file"))
        assertFalse(AnnouncementUrls.publicAsset("https://portal.uit.edu.vn/media/ir.attachment/36566701/file?token=secret"))
        assertFalse(AnnouncementUrls.publicAsset("https://ctsv.uit.edu.vn/media/ir.attachment/36566701/file"))
        assertNotEquals(announcementText("学費"), announcementText("奨学金"))
    }

    @Test fun urlsRejectCredentialsUnsafeSchemesAndAccountEndpoints() {
        for (url in listOf("javascript:alert(1)", "http://portal.uit.edu.vn/bai-viet/a", "https://x:secret@portal.uit.edu.vn/bai-viet/a", "https://portal.uit.edu.vn/sinh-vien/hoc-bong", "https://evil.example/bai-viet/a")) assertNull(AnnouncementUrls.article(url, source))
        assertFalse(AnnouncementUrls.publicAsset("https://portal.uit.edu.vn/api/sinh-vien/anh-the"))
        assertFalse(AnnouncementUrls.publicAsset("https://evil.example/uploads/a.png"))
    }

    @Test fun transportUsesAnonymousGetAndRejectsExternalRedirectsAndOversizedBodies() = runTest {
        var calls = 0
        val client = HttpClient(
            MockEngine { request ->
                calls++
                assertEquals(HttpMethod.Get, request.method)
                assertNull(request.headers[HttpHeaders.Cookie])
                assertNull(request.headers[HttpHeaders.Authorization])
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.example/"))
            }
        ) { followRedirects = false }
        try {
            PublicAnnouncementClient(client).list(source, 0)
            fail<Unit>("Expected rejection")
        } catch (_: IllegalArgumentException) { }
        assertEquals(1, calls)
        val oversized = HttpClient(MockEngine { respond("x", headers = headersOf(HttpHeaders.ContentType to listOf("text/html"), HttpHeaders.ContentLength to listOf("9999999"))) })
        try {
            PublicAnnouncementClient(oversized).list(source, 0)
            fail<Unit>("Expected size rejection")
        } catch (_: IllegalStateException) { }
    }
}
