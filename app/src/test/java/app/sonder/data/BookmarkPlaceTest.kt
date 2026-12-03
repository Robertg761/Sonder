package app.sonder.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Re-listening to a bookmark must not replace the listener's place in the book (issue #14). */
@RunWith(AndroidJUnit4::class)
@Config(sdk=[34])
class BookmarkPlaceTest {
    private val context=ApplicationProvider.getApplicationContext<android.app.Application>()
    private val store=LibraryStore(context,"test-${System.nanoTime()}.db")
    private val track="content://test/book.m4b"
    private fun book():Book=runBlocking {
        val id=store.add(Book(title="Project Hail Mary",source="test:${System.nanoTime()}",duration=36_000_000,format="M4B",size=1),listOf(Track(uri=track,name="book.m4b",duration=36_000_000)),emptyList())
        store.progress(id,9_000_000,0)
        store.library.value.books.first { it.id==id }
    }
    private fun saved(id:Long)=store.library.value.books.first { it.id==id }

    @Test fun listeningToABookmarkKeepsThePlaceInTheBook() = runBlocking {
        val book=book()
        // Playback saves while the bookmark in Chapter 12 plays, from the player and from a seek.
        store.trackProgress(book.id,track,2_300_000,3_000,hold=true)
        store.progress(book.id,2_400_000,0,hold=true)
        val after=saved(book.id)
        assertEquals("The place in Chapter 37 is kept",9_000_000L,after.position)
        assertTrue("The book still counts as recently played",after.lastPlayed>=book.lastPlayed)
        assertEquals("Listening time still counts",3_000L,store.library.value.daily.values.sum())
    }
    @Test fun listeningNormallyStillMovesThePlace() = runBlocking {
        val book=book()
        store.trackProgress(book.id,track,9_060_000,3_000)
        assertEquals(9_060_000L,saved(book.id).position)
    }
    @Test fun finishingTheBookFromABookmarkStillFinishesIt() = runBlocking {
        val book=book()
        store.trackProgress(book.id,track,36_000_000,0,finished=true,hold=true)
        val after=saved(book.id)
        assertTrue(after.finished);assertEquals(36_000_000L,after.position)
    }
    @Test fun thePlaceSurvivesSonderClosing() {
        context.getSharedPreferences("return_point",android.content.Context.MODE_PRIVATE).edit().clear().commit()
        ReturnPoints(context).visitedBookmark(4,9_000_000,2_000_000)
        val reopened=ReturnPoints(context)
        assertEquals(ReturnPoint(4,9_000_000,2_000_000,bookmark=true),reopened.point.value)
        assertTrue(reopened.holds(4))
        reopened.clearBook(4)
        assertNull(ReturnPoints(context).point.value)
    }
}
