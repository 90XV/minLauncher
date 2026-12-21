package com.minlauncher.app.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubParserTest {

    private fun buildZip(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun parse_readsSpineChaptersHeadingsParagraphsAndEntities_andStripsScripts() {
        val epubBytes = buildZip(
            mapOf(
                "META-INF/container.xml" to """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                """.trimIndent(),
                "OEBPS/content.opf" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Sample Book</dc:title>
                      </metadata>
                      <manifest>
                        <item id="ch2" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
                        <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine>
                        <itemref idref="ch1"/>
                        <itemref idref="ch2"/>
                      </spine>
                    </package>
                """.trimIndent(),
                "OEBPS/Text/ch1.xhtml" to """
                    <html>
                      <head><title>Opening</title><style>body { color: red; }</style></head>
                      <body>
                        <script>alert('xss')</script>
                        <h1>Chapter One</h1>
                        <p>Hello&nbsp;&mdash; &ldquo;world&rdquo;&#x2026;</p>
                      </body>
                    </html>
                """.trimIndent(),
                "OEBPS/Text/ch2.xhtml" to """
                    <html>
                      <body>
                        <h2>Second Part</h2>
                        <p>Line one<br/>Line two</p>
                      </body>
                    </html>
                """.trimIndent()
            )
        )

        val book = EpubParser.parse(ByteArrayInputStream(epubBytes), "Fallback")

        assertEquals("Sample Book", book.title)
        assertEquals(2, book.chapters.size)
        assertEquals("Opening", book.chapters[0].title)
        assertEquals(
            listOf(
                EpubBlock.Heading("Chapter One"),
                EpubBlock.Paragraph("Hello — “world”…")
            ),
            book.chapters[0].blocks
        )
        assertEquals("Second Part", book.chapters[1].title)
        assertTrue(book.chapters[0].blocks.none { it.text.contains("alert") || it.text.contains("color: red") })
    }

    @Test
    fun normalizeZipPath_rejectsTraversalAndEmptyEntries() {
        assertNull(EpubParser.normalizeZipPath("../secret.txt"))
        assertNull(EpubParser.normalizeZipPath("OEBPS/../../secret.txt"))
        assertNull(EpubParser.normalizeZipPath("/"))
        assertEquals("OEBPS/ch1.xhtml", EpubParser.normalizeZipPath("/OEBPS/ch1.xhtml"))
    }

    @Test
    fun parseIndexAndChapter_loadsSingleChapterLazilyWithNcxTitles() {
        val epubBytes = buildZip(
            mapOf(
                "META-INF/container.xml" to """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                """.trimIndent(),
                "OEBPS/content.opf" to """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Lazy Book</dc:title>
                      </metadata>
                      <manifest>
                        <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                        <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="ch2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine toc="ncx">
                        <itemref idref="ch1"/>
                        <itemref idref="ch2"/>
                      </spine>
                    </package>
                """.trimIndent(),
                "OEBPS/toc.ncx" to """
                    <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
                      <navMap>
                        <navPoint id="n1" playOrder="1">
                          <navLabel><text>Prologue</text></navLabel>
                          <content src="ch1.xhtml#start"/>
                        </navPoint>
                        <navPoint id="n2" playOrder="2">
                          <navLabel><text>Chapter Two</text></navLabel>
                          <content src="ch2.xhtml"/>
                        </navPoint>
                      </navMap>
                    </ncx>
                """.trimIndent(),
                "OEBPS/ch1.xhtml" to "<html><body><p>First body</p></body></html>",
                "OEBPS/ch2.xhtml" to "<html><head><style>.x{}</style></head><body><h1>Two</h1><p>Second body</p></body></html>"
            )
        )

        val index = EpubParser.parseIndex(ByteArrayInputStream(epubBytes), "Fallback")
        assertEquals("Lazy Book", index.title)
        assertEquals(listOf("Prologue", "Chapter Two"), index.chapters.map { it.title })

        val ch2 = EpubParser.parseChapter(ByteArrayInputStream(epubBytes), index.chapters[1])
        assertEquals(
            listOf(EpubBlock.Heading("Two"), EpubBlock.Paragraph("Second body")),
            ch2.blocks
        )
    }
}
