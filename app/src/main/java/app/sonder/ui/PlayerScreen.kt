package app.sonder.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.launch
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import app.sonder.data.*

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@UnstableApi
@Composable fun PlayerScreen(vm:LibraryViewModel,book:Book,playback:Playback,onBack:()->Unit,onDetails:()->Unit,onOptions:()->Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val timer by vm.sleep.collectAsStateWithLifecycle()
    val library by vm.library.collectAsStateWithLifecycle()
    val returnPoint by vm.returnPoint.collectAsStateWithLifecycle()
    var chapters by remember(book.id) { mutableStateOf<List<Chapter>>(emptyList()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var speedOpen by remember { mutableStateOf(false) };var timerOpen by remember { mutableStateOf(false) };var bookmarkOpen by remember { mutableStateOf(false) };var note by remember { mutableStateOf("") };var bookmarkPosition by rememberSaveable { mutableLongStateOf(0) }
    var drag by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(book.id,book.duration) { chapters=vm.store.chapters(book.id) }
    val position=drag?.toLong() ?: playback.position
    val currentIndex=chapters.indexOfLast { it.start<=position }.coerceAtLeast(0)
    val current=chapters.getOrNull(currentIndex)
    val numbers=remember(chapters) { chapterNumbers(chapters) }
    val chapterTotal=numbers.count { it!=null }
    // The span follows the playing position, and is held for the whole drag so the track keeps its range while scrubbing or as playback crosses into the next chapter.
    var dragSpan by remember { mutableStateOf<Pair<Long,Long>?>(null) }
    val span=dragSpan ?: trackSpan(chapters,playback.position,book.duration,settings.chapterTrack)
    val (spanStart,spanEnd)=span
    val spanLength=(spanEnd-spanStart).coerceAtLeast(1)
    val spanPosition=(position-spanStart).coerceIn(0,spanLength)
    val bookmarks=library.bookmarks.filter { it.bookId==book.id }
    val listState=rememberLazyListState()
    val scope=rememberCoroutineScope()
    // Row 0 is the player header, so chapter i is list item i+1.
    val currentVisible by remember(currentIndex) { derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.index==currentIndex+1 } } }
    val showJump=tab==0 && chapters.size>1 && listState.firstVisibleItemIndex>0 && !currentVisible
    Scaffold(containerColor=MaterialTheme.colorScheme.background,topBar={
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=12.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            IconAction(Icons.Rounded.KeyboardArrowDown,"Close player",onBack);Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) { Text("NOW LISTENING",style=MaterialTheme.typography.labelSmall,letterSpacing=2.sp,color=MaterialTheme.colorScheme.primary);Text(book.collection.ifBlank { "Your library" },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) };IconAction(Icons.Rounded.MoreHoriz,"Book details",onDetails)
        }
    }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets)) {
        LazyColumn(Modifier.fillMaxSize().widthIn(max=650.dp).align(Alignment.TopCenter),state=listState,contentPadding=PaddingValues(start=24.dp,end=24.dp,bottom=32.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            item {
                // Hidden once listening is back at that place, which happens after tapping Return or catching up.
                val point=returnPoint?.takeIf { it.bookId==book.id && kotlin.math.abs(playback.position-it.position)>5000 }
                // Keeps the last point drawn while the banner animates away.
                val lastPoint=remember { arrayOfNulls<ReturnPoint>(1) };if(point!=null) lastPoint[0]=point
                AnimatedVisibility(point!=null,enter=fadeIn()+slideInVertically(),exit=fadeOut()+slideOutVertically()) {
                    lastPoint[0]?.let { p -> ReturnBanner(chapters.lastOrNull { it.start<=p.position }?.title.orEmpty(),p.position-(chapters.lastOrNull { it.start<=p.position }?.start ?: 0),p.position<playback.position,{ vm.returnTo(book,p) },{ vm.dismissReturn(p) },Modifier.padding(top=8.dp),bookmark=p.bookmark) }
                }
                Spacer(Modifier.height(8.dp));Cover(book,Modifier.widthIn(max=280.dp).fillMaxWidth(.72f).aspectRatio(.74f).shadow(18.dp,RoundedCornerShape(14.dp),ambientColor=Color.Black.copy(alpha=.35f),spotColor=Color.Black.copy(alpha=.35f)).combinedClickable(onClick=onOptions,onLongClickLabel="Book options",onLongClick=onOptions),large=true)
                Spacer(Modifier.height(28.dp));Text(book.title,style=MaterialTheme.typography.headlineMedium,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth());Spacer(Modifier.height(4.dp));Text(book.author,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyLarge,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
                if(book.narrator.isNotBlank()) Text("Narrated by ${book.narrator}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().padding(top=4.dp))
                Spacer(Modifier.height(24.dp));Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) { Text(current?.title ?: "Audiobook",style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);numbers.getOrNull(currentIndex)?.let { Text("Chapter $it of $chapterTotal",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant) } }
                Slider(value=spanPosition.toFloat(),onValueChange={ if(dragSpan==null) dragSpan=span;drag=dragSpan!!.first+it },onValueChangeFinished={ drag?.let { vm.seek(it.toLong()) };drag=null;dragSpan=null },valueRange=0f..spanLength.toFloat(),modifier=Modifier.fillMaxWidth(),colors=SliderDefaults.colors(inactiveTrackColor=MaterialTheme.colorScheme.onSurface.copy(alpha=.1f)))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(clock(spanPosition),style=MaterialTheme.typography.labelMedium);Text("−${clock(spanLength-spanPosition)}",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                Spacer(Modifier.height(18.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                    IconAction(Icons.Rounded.SkipPrevious,"Previous chapter",{ vm.skipChapter(chapters,forward=false) })
                    Column(horizontalAlignment=Alignment.CenterHorizontally) { IconAction(Icons.Rounded.Replay,"Rewind ${settings.rewind} seconds",{ vm.skip(-settings.rewind) });Text("${settings.rewind}s",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                    FilledIconButton(vm::toggle,modifier=Modifier.size(72.dp),shape=CircleShape) { if(playback.buffering) CircularProgressIndicator(Modifier.size(26.dp),color=MaterialTheme.colorScheme.onPrimary,strokeWidth=2.dp) else Icon(if(playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,if(playback.playing) "Pause" else "Play",Modifier.size(36.dp)) }
                    Column(horizontalAlignment=Alignment.CenterHorizontally) { IconAction(Icons.Rounded.Replay,"Forward ${settings.forward} seconds",{ vm.skip(settings.forward) },Modifier.graphicsLayer(scaleX=-1f));Text("${settings.forward}s",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconAction(Icons.Rounded.SkipNext,"Next chapter",{ vm.skipChapter(chapters,forward=true) })
                }
                Spacer(Modifier.height(24.dp));Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    ActionTile(Icons.Rounded.Speed,"${playback.speed}×",{ speedOpen=true },Modifier.weight(1f),"Playback speed",active=playback.speed!=1f)
                    ActionTile(Icons.Rounded.Bedtime,if(timer<0) "Chapter end" else if(timer>0) clock(timer) else "Sleep timer",{ timerOpen=true },Modifier.weight(1f),"Sleep timer",active=timer!=0L)
                    ActionTile(Icons.Rounded.BookmarkAdd,"Bookmark",{ bookmarkPosition=playback.position;bookmarkOpen=true },Modifier.weight(1f),"Add bookmark")
                }
                if(playback.error.isNotBlank()) Text(playback.error,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(top=16.dp),style=MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(20.dp));PrimaryTabRow(selectedTabIndex=tab,containerColor=MaterialTheme.colorScheme.background,divider={ HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant) }) { listOf("Chapters","Bookmarks").forEachIndexed { i,title -> Tab(selected=tab==i,onClick={ tab=i },text={ Text(title) },unselectedContentColor=MaterialTheme.colorScheme.onSurfaceVariant) } };Spacer(Modifier.height(12.dp))
            }
            if(tab==0) itemsIndexed(chapters,key={ _,c -> c.start }) { i,c -> ChapterRow(numbers.getOrNull(i),c,i==currentIndex,{ vm.seek(c.start) }) }
            else if(bookmarks.isEmpty()) item { EmptyState(Icons.Rounded.BookmarkBorder,"Keep the good parts","Save a moment with a note so you can return to it later.") }
            else itemsIndexed(bookmarks,key={ _,b -> b.id }) { _,b -> Row(Modifier.fillMaxWidth().clickable { vm.openBookmark(book,b.position,start=false) }.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Rounded.Bookmark,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(16.dp));Column(Modifier.weight(1f)) { Text(b.note,style=MaterialTheme.typography.bodyLarge);Text(clock(b.position),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary) };IconAction(Icons.Rounded.DeleteOutline,"Delete bookmark",{ vm.deleteBookmark(b.id) },tint=MaterialTheme.colorScheme.onSurfaceVariant) } }
        }
        AnimatedVisibility(showJump,Modifier.align(Alignment.BottomCenter).padding(bottom=20.dp),enter=fadeIn()+slideInVertically { it/2 },exit=fadeOut()+slideOutVertically { it/2 }) {
            val above=listState.firstVisibleItemIndex>currentIndex+1
            Surface(onClick={ scope.launch { listState.animateScrollToItem(currentIndex+1) } },shape=CircleShape,color=MaterialTheme.colorScheme.inverseSurface,contentColor=MaterialTheme.colorScheme.inverseOnSurface,shadowElevation=6.dp) {
                Row(Modifier.padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) { Icon(if(above) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text("Current chapter",style=MaterialTheme.typography.labelLarge) }
            }
        }
        }
    }
    // A bookmark saved without a note is named after its chapter rather than a generic "Bookmark".
    val bookmarkChapter=chapters.lastOrNull { it.start<=bookmarkPosition }?.title.orEmpty()
    if(bookmarkOpen) AlertDialog(onDismissRequest={ bookmarkOpen=false },title={ Text("Bookmark at ${clock(bookmarkPosition)}") },text={ OutlinedTextField(note,{ note=it },label={ Text("Add a note") },placeholder={ if(bookmarkChapter.isNotBlank()) Text(bookmarkChapter) },supportingText={ if(note.isBlank() && bookmarkChapter.isNotBlank()) Text("Leave blank to name it after the chapter") },minLines=3,modifier=Modifier.fillMaxWidth()) },confirmButton={ TextButton({ vm.bookmark(note.ifBlank { bookmarkChapter },bookmarkPosition,book.id);note="";bookmarkOpen=false;tab=1 }) { Text("Save bookmark") } },dismissButton={ TextButton({ bookmarkOpen=false }) { Text("Cancel") } })
    if(speedOpen) ModalBottomSheet(onDismissRequest={ speedOpen=false },containerColor=MaterialTheme.colorScheme.background,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.padding(horizontal=24.dp).padding(bottom=32.dp)) {
            Text("At your own pace",style=MaterialTheme.typography.headlineMedium);Spacer(Modifier.height(8.dp));Text("${playback.speed}× · ${duration(((book.duration-playback.position)/playback.speed).toLong())} remaining",color=MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(playback.speed,{ vm.speed((it*20).toInt()/20f) },valueRange=.5f..3f)
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf(.75f,1f,1.25f,1.5f,2f).forEach { value -> ChoiceChip("${value}×",playback.speed==value,{ vm.speed(value) }) } }
            Row(Modifier.fillMaxWidth().padding(top=16.dp),verticalAlignment=Alignment.CenterVertically) { Text("Preserve voice pitch",modifier=Modifier.weight(1f));Switch(settings.preservePitch,{ vm.preferences.update(settings.copy(preservePitch=it)) }) }
        }
    }
    if(timerOpen) ModalBottomSheet(onDismissRequest={ timerOpen=false },containerColor=MaterialTheme.colorScheme.background,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.padding(horizontal=24.dp).padding(bottom=32.dp)) {
            Text("Drift off to a story",style=MaterialTheme.typography.headlineMedium);Text("Playback pauses when the timer ends.",color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=8.dp,bottom=20.dp))
            listOf(15,30,45,60,90).forEach { minutes -> TimerOption("$minutes minutes",{ vm.timer(minutes);timerOpen=false }) }
            TimerOption("End of this chapter",{ vm.timer(-1);timerOpen=false },selected=timer<0)
            if(timer!=0L) TextButton({ vm.timer(0);timerOpen=false },Modifier.fillMaxWidth()) { Text("Turn off timer",color=MaterialTheme.colorScheme.error) }
        }
    }
}
/** The start and end of what the playback track covers: the chapter playing at [position], or the whole book. */
internal fun trackSpan(chapters:List<Chapter>,position:Long,duration:Long,chapterMode:Boolean):Pair<Long,Long> {
    val index=chapters.indexOfLast { it.start<=position }
    if(!chapterMode || index<0) return 0L to duration
    val start=chapters[index].start
    val end=chapters.getOrNull(index+1)?.start ?: duration
    return if(end>start) start to end else 0L to duration
}
/**
 * Offers the place a chapter skip or bookmark jump left behind. [inChapter] is how far into [chapter] it was; [behind] is
 * true when the skip went forward past it. For a [bookmark], the place stays saved as the listener's place in the book,
 * and [onDismiss] means staying at the bookmark instead.
 */
@Composable internal fun ReturnBanner(chapter:String,inChapter:Long,behind:Boolean,onReturn:()->Unit,onDismiss:()->Unit,modifier:Modifier=Modifier,bookmark:Boolean=false) {
    Surface(modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.secondaryContainer,contentColor=MaterialTheme.colorScheme.onSecondaryContainer) {
        if(bookmark) Column(Modifier.padding(start=16.dp,top=12.dp,end=8.dp,bottom=4.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bookmark,null,Modifier.size(22.dp));Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Listening to a bookmark",style=MaterialTheme.typography.titleSmall)
                    Text("Your place is saved at ${clock(inChapter)} into ${chapter.ifBlank { "the book" }}",style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                TextButton(onDismiss) { Text("Stay here") }
                TextButton(onReturn) { Text("Return to my place") }
            }
        } else Row(Modifier.padding(start=16.dp,top=6.dp,bottom=6.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Rounded.History,null,Modifier.size(22.dp));Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical=6.dp)) {
                Text(if(behind) "Skipped ahead by mistake?" else "Skipped back by mistake?",style=MaterialTheme.typography.titleSmall)
                Text("You were ${clock(inChapter)} into ${chapter.ifBlank { "the book" }}",style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            TextButton(onReturn) { Text("Return") }
            IconAction(Icons.Rounded.Close,"Dismiss",onDismiss,tint=MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
@Composable private fun TimerOption(label:String,onClick:()->Unit,selected:Boolean=false) { Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick=onClick).padding(horizontal=4.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically) { Text(label,style=MaterialTheme.typography.bodyLarge,modifier=Modifier.weight(1f));if(selected) Icon(Icons.Rounded.Check,"Selected",tint=MaterialTheme.colorScheme.primary) } }
