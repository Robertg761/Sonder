package app.sonder.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Each book keeps the dates it was started and finished (issue #16). */
@RunWith(AndroidJUnit4::class)
@Config(sdk=[34])
class ReadingDatesTest {
    private val context=ApplicationProvider.getApplicationContext<android.app.Application>()
    private val name="test-${System.nanoTime()}.db"
    private val store by lazy { LibraryStore(context,name) }
    private val today=LocalDate.now().toString()
    private fun book(store:LibraryStore=this.store):Book=runBlocking {
        val track="content://test/${System.nanoTime()}.m4b"
        val id=store.add(Book(title="Project Hail Mary",source="test:${System.nanoTime()}",duration=36_000_000,format="M4B",size=1),listOf(Track(uri=track,name="book.m4b",duration=36_000_000)),emptyList())
        saved(id,store)
    }
    private fun saved(id:Long,store:LibraryStore=this.store)=store.library.value.books.first { it.id==id }

    @Test fun aNewBookHasNoDates() {
        val book=book()
        assertEquals("",book.startedOn);assertEquals("",book.finishedOn)
    }
    @Test fun playingStartsAndReachingTheEndFinishes() = runBlocking<Unit> {
        val book=book()
        store.startListening(book.id)
        assertEquals(today,saved(book.id).startedOn)
        store.progress(book.id,36_000_000,0,finished=true)
        val done=saved(book.id)
        assertEquals(today,done.finishedOn)
        val prompt=store.library.value.completionPrompts.single { it.bookId==book.id }.entry
        assertEquals("The History prompt carries the start date",today,prompt.startedOn)
        assertEquals(today,prompt.loggedOn)
    }
    @Test fun theStartDateIsKeptFromTheFirstListen() = runBlocking<Unit> {
        val book=book()
        store.restoreStatus(book.copy(started=true,startedOn="2026-01-05",position=1000))
        store.progress(book.id,2000,0)
        store.startListening(book.id)
        assertEquals("2026-01-05",saved(book.id).startedOn)
    }
    @Test fun markingFinishedAndUndoing() = runBlocking<Unit> {
        val book=book()
        store.startListening(book.id)
        store.markStatus(book.id,ListeningStatus.FINISHED)
        assertEquals(today,saved(book.id).finishedOn)
        store.markStatus(book.id,ListeningStatus.IN_PROGRESS)
        assertEquals("Unfinishing removes the finish date","",saved(book.id).finishedOn)
        assertEquals("but keeps the start date",today,saved(book.id).startedOn)
        val before=saved(book.id)
        store.markStatus(book.id,ListeningStatus.NOT_STARTED)
        assertEquals("",saved(book.id).startedOn)
        store.restoreStatus(before)
        assertEquals("Undo puts the start date back",today,saved(book.id).startedOn)
    }
    @Test fun playingAFinishedBookAgainKeepsWhenItWasFinished() = runBlocking<Unit> {
        val book=book()
        store.restoreStatus(book.copy(started=true,finished=true,startedOn="2026-01-05",finishedOn="2026-02-01"))
        store.startListening(book.id)
        val again=saved(book.id)
        assertFalse(again.finished);assertEquals("2026-01-05",again.startedOn);assertEquals("2026-02-01",again.finishedOn)
    }
    @Test fun editingABookKeepsItsDates() = runBlocking<Unit> {
        val book=book()
        store.startListening(book.id)
        store.update(saved(book.id).copy(title="Renamed",startedOn=""))
        assertEquals(today,saved(book.id).startedOn)
    }
    @Test fun backupsKeepTheDates() = runBlocking<Unit> {
        val book=book()
        store.restoreStatus(book.copy(started=true,finished=true,startedOn="2026-01-05",finishedOn="2026-02-01"))
        val backup=store.export()
        store.markStatus(book.id,ListeningStatus.NOT_STARTED)
        store.restore(backup)
        assertEquals("2026-01-05",saved(book.id).startedOn);assertEquals("2026-02-01",saved(book.id).finishedOn)
        // A backup from before dates were kept leaves the book's own dates alone.
        val old=JSONObject(backup).apply { getJSONArray("books").getJSONObject(0).apply { remove("startedOn");remove("finishedOn") } }
        store.restore(old.toString())
        assertEquals("2026-01-05",saved(book.id).startedOn);assertEquals("2026-02-01",saved(book.id).finishedOn)
    }
    @Test fun historyEntriesKeepAStartDate() = runBlocking<Unit> {
        val entry=ReadingEntry(title="Dune",loggedOn="2026-03-01",startedOn="2026-02-10")
        store.saveReading(entry)
        assertEquals("2026-02-10",store.library.value.readingHistory.single().startedOn)
        assertEquals(entry,ReadingEntry.fromJson(entry.json()))
        assertThrows(IllegalArgumentException::class.java) { entry.copy(startedOn="2026-03-02").validate() }
    }
    @Test fun upgradingEstimatesFinishDatesAndLeavesStartsBlank() {
        // A library saved by Sonder 1.8.4, before dates were kept.
        val path=context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path,null).use { db ->
            db.execSQL("CREATE TABLE books(id INTEGER PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, narrator TEXT NOT NULL, description TEXT NOT NULL, genre TEXT NOT NULL, cover TEXT NOT NULL, source TEXT NOT NULL, duration INTEGER NOT NULL, position INTEGER NOT NULL DEFAULT 0, added INTEGER NOT NULL, lastPlayed INTEGER NOT NULL DEFAULT 0, favorite INTEGER NOT NULL DEFAULT 0, finished INTEGER NOT NULL DEFAULT 0, speed REAL NOT NULL DEFAULT 1, collection TEXT NOT NULL DEFAULT '', format TEXT NOT NULL, size INTEGER NOT NULL, started INTEGER NOT NULL DEFAULT 0, progressRevision INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE tracks(id INTEGER PRIMARY KEY, bookId INTEGER NOT NULL REFERENCES books(id) ON DELETE CASCADE, uri TEXT NOT NULL UNIQUE, name TEXT NOT NULL, duration INTEGER NOT NULL, offset INTEGER NOT NULL, ordinal INTEGER NOT NULL, sortName TEXT NOT NULL)")
            db.execSQL("CREATE TABLE chapters(bookId INTEGER NOT NULL REFERENCES books(id) ON DELETE CASCADE, title TEXT NOT NULL, start INTEGER NOT NULL, end INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE bookmarks(id INTEGER PRIMARY KEY, bookId INTEGER NOT NULL REFERENCES books(id) ON DELETE CASCADE, position INTEGER NOT NULL, note TEXT NOT NULL, created INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE daily(day TEXT PRIMARY KEY, millis INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE folders(uri TEXT PRIMARY KEY)")
            val columns="id TEXT PRIMARY KEY, title TEXT NOT NULL, author TEXT NOT NULL, percent INTEGER NOT NULL CHECK(percent BETWEEN 0 AND 100), loggedOn TEXT NOT NULL, notes TEXT NOT NULL, source TEXT NOT NULL, duration INTEGER NOT NULL"
            db.execSQL("CREATE TABLE reading_history($columns)")
            db.execSQL("CREATE TABLE reading_prompts($columns, bookId INTEGER NOT NULL UNIQUE REFERENCES books(id) ON DELETE CASCADE, created INTEGER NOT NULL)")
            val played=java.time.LocalDate.of(2026,4,20).atTime(12,0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            fun insert(id:Int,source:String,finished:Int,lastPlayed:Long) = db.execSQL("INSERT INTO books(id,title,author,narrator,description,genre,cover,source,duration,added,lastPlayed,finished,started,format,size) VALUES(?,?,'','','','','',?,1000,0,?,?,1,'M4B',1)",arrayOf<Any>(id,"Book $id",source,lastPlayed,finished))
            insert(1,"logged",1,played)
            insert(2,"played",1,played)
            insert(3,"reading",0,played)
            insert(4,"undated",1,0)
            db.execSQL("INSERT INTO reading_history VALUES('${java.util.UUID.randomUUID()}','Book 1','',100,'2026-03-14','','logged',1000)")
            db.version=4
        }
        val upgraded=LibraryStore(context,name)
        runBlocking { upgraded.refresh() }
        val books=upgraded.library.value.books.associateBy { it.id }
        assertEquals("A completed History entry gives the finish date","2026-03-14",books.getValue(1).finishedOn)
        assertEquals("Otherwise the day it was last played","2026-04-20",books.getValue(2).finishedOn)
        assertEquals("A book still being read has no finish date","",books.getValue(3).finishedOn)
        assertEquals("",books.getValue(4).finishedOn)
        assertTrue("No start dates are guessed",books.values.all { it.startedOn.isEmpty() })
        assertEquals("",upgraded.library.value.readingHistory.single().startedOn)
    }
}
