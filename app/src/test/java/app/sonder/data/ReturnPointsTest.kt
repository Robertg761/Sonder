package app.sonder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReturnPointsTest {
    @Test fun firstSkipRemembersWhereListeningWas() {
        assertEquals(ReturnPoint(1,9_000_000,7_200_000),ReturnPoints.chain(null,1,9_000_000,7_200_000))
    }
    @Test fun skippingAgainRightAwayKeepsTheOriginalPlace() {
        // An accidental previous, then previous again trying to fix it.
        val first=ReturnPoints.chain(null,1,9_000_000,7_200_000)
        assertEquals(ReturnPoint(1,9_000_000,3_600_000),ReturnPoints.chain(first,1,7_201_000,3_600_000))
        // Next to get back still leaves the original place to return to.
        assertEquals(ReturnPoint(1,9_000_000,7_200_000),ReturnPoints.chain(ReturnPoint(1,9_000_000,3_600_000),1,3_605_000,7_200_000))
    }
    @Test fun skipAfterListeningOnStartsAFreshPoint() {
        val old=ReturnPoint(1,9_000_000,7_200_000)
        assertEquals(ReturnPoint(1,8_000_000,7_200_000),ReturnPoints.chain(old,1,8_000_000,7_200_000))
    }
    @Test fun anotherBookReplacesThePoint() {
        assertEquals(ReturnPoint(2,50_000,0),ReturnPoints.chain(ReturnPoint(1,9_000_000,7_200_000),2,50_000,0))
    }

    @Test fun bookmarkJumpRemembersThePlaceInTheBook() {
        // Partway through Chapter 37, then back to a bookmark in Chapter 12.
        assertEquals(ReturnPoint(1,9_000_000,2_000_000,bookmark=true),ReturnPoints.visit(null,1,9_000_000,2_000_000))
    }
    @Test fun anotherBookmarkKeepsTheOriginalPlace() {
        val first=ReturnPoints.visit(null,1,9_000_000,2_000_000)
        // However long the first bookmark played, the place in the book is still Chapter 37.
        assertEquals(ReturnPoint(1,9_000_000,5_000_000,bookmark=true),ReturnPoints.visit(first,1,2_900_000,5_000_000))
    }
    @Test fun chapterSkipsWhileOnABookmarkKeepThePlace() {
        val away=ReturnPoint(1,9_000_000,2_000_000,bookmark=true)
        assertEquals(ReturnPoint(1,9_000_000,2_400_000,bookmark=true),ReturnPoints.chain(away,1,2_300_000,2_400_000))
        assertEquals(ReturnPoint(1,9_000_000,1_000_000,bookmark=true),ReturnPoints.chain(away,1,4_000_000,1_000_000))
    }
    @Test fun bookmarkAfterAChapterSkipStartsFromWhereListeningIs() {
        val skip=ReturnPoint(1,9_000_000,7_200_000)
        assertEquals(ReturnPoint(1,7_300_000,2_000_000,bookmark=true),ReturnPoints.visit(skip,1,7_300_000,2_000_000))
    }
    @Test fun bookmarkInAnotherBookReplacesThePoint() {
        assertEquals(ReturnPoint(2,50_000,10_000,bookmark=true),ReturnPoints.visit(ReturnPoint(1,9_000_000,2_000_000,bookmark=true),2,50_000,10_000))
    }
    @Test fun onlyABookmarkInTheSameBookHoldsItsPlace() {
        assertTrue(ReturnPoints.holds(ReturnPoint(1,9_000_000,2_000_000,bookmark=true),1))
        assertFalse(ReturnPoints.holds(ReturnPoint(1,9_000_000,2_000_000,bookmark=true),2))
        assertFalse(ReturnPoints.holds(ReturnPoint(1,9_000_000,7_200_000),1))
        assertFalse(ReturnPoints.holds(null,1))
    }
}
