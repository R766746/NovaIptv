package com.nova.iptv.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class SqlLikeTest {
    @Test
    fun plainTextIsUnchanged() {
        assertEquals("BBC One", SqlLike.escape("BBC One"))
    }

    @Test
    fun wildcardsAreEscaped() {
        assertEquals("100\\% Hits", SqlLike.escape("100% Hits"))
        assertEquals("BBC\\_One", SqlLike.escape("BBC_One"))
    }

    @Test
    fun backslashIsEscapedFirstSoItCannotEscapeTheNextCharacter() {
        // "\%" typed by a user must stay a literal backslash followed by a literal percent.
        assertEquals("\\\\\\%", SqlLike.escape("\\%"))
    }

    @Test
    fun containsWrapsTheEscapedText() {
        assertEquals("%a\\_b%", SqlLike.contains("a_b"))
        assertEquals("%%", SqlLike.contains(""))
    }
}
