package com.elite.cleaner
import org.junit.Test
import org.junit.Assert.*
class CleanPolicyTest {
 @Test fun candidates() { assertTrue(CleanPolicy.potentialJunk("file.TMP")); assertFalse(CleanPolicy.potentialJunk("photo.jpg")); assertFalse(CleanPolicy.potentialJunk("backup.zip")) }
 @Test fun measurement() { assertEquals(800L,CleanPolicy.cacheReduction(900,100)); assertEquals(0L,CleanPolicy.cacheReduction(100,900)); assertNull(CleanPolicy.cacheReduction(null,100)) }
}
