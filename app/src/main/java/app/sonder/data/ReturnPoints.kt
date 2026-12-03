package app.sonder.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where listening was ([position]) before a chapter skip or a bookmark jump, and where it landed ([landed]).
 * Positions are from the start of the book. A [bookmark] point is the listener's real place in the book while they
 * re-listen to a bookmark: until they return, catch up, or choose to stay, progress saves don't move the book's place.
 */
data class ReturnPoint(val bookId:Long,val position:Long,val landed:Long,val bookmark:Boolean=false)

/**
 * Remembers the place left behind by the last previous or next chapter skip, from any button, or by jumping to a
 * bookmark, so it can be returned to from the player. Kept on disk so it survives Sonder being closed.
 */
class ReturnPoints(context:Context) {
    private val prefs=context.getSharedPreferences("return_point",Context.MODE_PRIVATE)
    private val state=MutableStateFlow(load())
    val point=state.asStateFlow()

    @Synchronized fun skipped(bookId:Long,from:Long,to:Long) { set(chain(state.value,bookId,from,to)) }
    /** Listening jumped from the book's real place, [spot], to a bookmark at [to]. */
    @Synchronized fun visitedBookmark(bookId:Long,spot:Long,to:Long) { set(visit(state.value,bookId,spot,to)) }
    @Synchronized fun clear(expected:ReturnPoint?=state.value) { if(expected!=null && state.value==expected) set(null) }
    /** Forgets any point in [bookId], for when its progress is reset or the book is removed. */
    @Synchronized fun clearBook(bookId:Long) { if(state.value?.bookId==bookId) set(null) }
    @Synchronized fun clearAll() { set(null) }
    /** True while [bookId] is away on a bookmark, so its saved place must stay where it is. */
    fun holds(bookId:Long)=holds(state.value,bookId)

    private fun set(point:ReturnPoint?) {
        state.value=point
        val editor=prefs.edit()
        if(point==null) editor.clear() else editor.putLong("bookId",point.bookId).putLong("position",point.position).putLong("landed",point.landed).putBoolean("bookmark",point.bookmark)
        editor.apply()
    }
    private fun load():ReturnPoint? = prefs.getLong("bookId",0).takeIf { it>0 }?.let { ReturnPoint(it,prefs.getLong("position",0),prefs.getLong("landed",0),prefs.getBoolean("bookmark",false)) }

    companion object {
        /** Listening this far past where the last skip landed means a new skip starts a new return point. */
        const val CHAIN_MS=120_000L
        /** A bookmark this close to the listener's place is not a trip away from it. */
        const val NEARBY_MS=5_000L

        /**
         * Skips pressed in a row, such as previous twice to escape an accidental previous, keep the place from before
         * the first one. Any other skip replaces the point with the place it left. While listening to a bookmark, skips
         * keep the book's real place: they move around the bookmark's part of the book, not the listener's place.
         */
        fun chain(current:ReturnPoint?,bookId:Long,from:Long,to:Long):ReturnPoint {
            if(current!=null && current.bookId==bookId && current.bookmark) return current.copy(landed=to)
            if(current!=null && current.bookId==bookId && kotlin.math.abs(from-current.landed)<=CHAIN_MS) return current.copy(landed=to)
            return ReturnPoint(bookId,from,to)
        }

        /**
         * Jumping to a bookmark remembers [spot], the place in the book, so re-listening doesn't lose it. Going from one
         * bookmark to another keeps the place from before the first.
         */
        fun visit(current:ReturnPoint?,bookId:Long,spot:Long,to:Long):ReturnPoint {
            if(current!=null && current.bookId==bookId && current.bookmark) return current.copy(landed=to)
            return ReturnPoint(bookId,spot,to,bookmark=true)
        }

        fun holds(point:ReturnPoint?,bookId:Long)=point!=null && point.bookmark && point.bookId==bookId
    }
}
