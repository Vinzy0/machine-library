package com.machinelibrary.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinksTest {
    @Test fun `finds the address inside shared text`() {
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ?si=abc"), Links.extract("Check this out: https://youtu.be/dQw4w9WgXcQ?si=abc."))
        assertEquals(listOf("https://en.wikipedia.org/wiki/Gear_(disambiguation)"), Links.extract("(https://en.wikipedia.org/wiki/Gear_(disambiguation))"))
        assertEquals(listOf("HTTP://192.168.1.20:8080/hmi"), Links.extract("HTTP://192.168.1.20:8080/hmi"))
    }

    @Test fun `lists several addresses once each`() =
        assertEquals(listOf("https://a.com/1", "https://b.com"), Links.extract("https://a.com/1, https://b.com https://a.com/1"))

    @Test fun `accepts a typed address without a scheme`() {
        assertEquals(listOf("https://www.skf.com/bearings"), Links.extract(" www.skf.com/bearings "))
        assertEquals(emptyList<String>(), Links.extract("air compressor manual.")) // a sentence, not an address
    }

    @Test fun `rejects everything that is not http or https`() {
        for (bad in listOf("", "hello", "javascript:alert(1)", "file:///etc/hosts", "ftp://example.com/x", "intent://scan/#Intent;end", "https://", "http:///path", "content://a/b"))
            assertEquals(bad, emptyList<String>(), Links.extract(bad))
    }

    @Test fun `names the site`() {
        assertEquals("skf.com", Links.domain("https://www.SKF.com/x"))
        assertTrue(Links.isYouTube(Links.domain("https://m.youtube.com/watch?v=1")))
        assertFalse(Links.isYouTube(Links.domain("https://notyoutube.com/")))
    }

    @Test fun `treats two shares of one video as the same link`() {
        assertTrue(Links.sameTarget("https://youtu.be/dQw4w9WgXcQ?si=one", "https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=two"))
        assertFalse(Links.sameTarget("https://youtu.be/dQw4w9WgXcQ", "https://youtu.be/aaaaaaaaaaa"))
        assertFalse(Links.sameTarget("https://a.com/?v=dQw4w9WgXcQ", "https://b.com/?v=dQw4w9WgXcQ"))
    }

    @Test fun `gives a readable title without a connection`() {
        assertEquals("Plc programming from scratch", Links.fallbackTitle("https://www.udemy.com/course/plc-programming-from-scratch/?x=1"))
        assertEquals("Pump manual", Links.fallbackTitle("https://x.com/files/pump_manual.pdf"))
        assertEquals("skf.com", Links.fallbackTitle("https://www.skf.com/"))
        assertEquals("a.com", Links.fallbackTitle("https://a.com/12-34-56-78"))
    }

    @Test fun `uses the title the sharing app sends`() {
        assertEquals("Align a belt", Links.titleFromSubject("Watch \"Align a belt\" on YouTube"))
        assertEquals("SKF bearings", Links.titleFromSubject("SKF bearings"))
        assertEquals(null, Links.titleFromSubject("https://a.com"))
        assertEquals(null, Links.titleFromSubject(" "))
    }

    @Test fun `reads page metadata in either attribute order`() {
        assertEquals("Bob's pump", metaContent("""<meta property="og:title" content="Bob's pump"/>""", "og:title"))
        assertEquals("/a.jpg", metaContent("""<META content='/a.jpg' name='og:image'>""", "og:image"))
        assertEquals(null, metaContent("""<meta property="og:title:x" content="no">""", "og:title"))
    }
}
