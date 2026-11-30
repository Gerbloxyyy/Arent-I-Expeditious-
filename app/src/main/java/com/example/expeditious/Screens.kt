package com.example.expeditious

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private fun fmtDate(d: LocalDate, short: Boolean = false): String =
    d.format(DateTimeFormatter.ofPattern(if (short) "MMM d" else "MMM d, yyyy"))

private fun fmtMs(ms: Long): String =
    fmtDate(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate())

/* ---------------------------------------------------------------- Postcards */

private const val MAX_PER_DAY = 3

@Composable
fun PostcardsScreen(s: AppState) {
    val ctx = LocalContext.current
    val today = LocalDate.now().toString()
    val todayCount = s.postcards.count { it.day == today }
    val canAdd = todayCount < MAX_PER_DAY
    val dayCount = s.postcards.map { it.day }.distinct().size
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var line by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<Postcard?>(null) }
    var viewer by remember { mutableStateOf(false) }
    val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        s.changeReminder(granted)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading(
                    "Pocket Postcards",
                    "$dayCount of 365 days filed, ${s.postcards.size} ${if (s.postcards.size == 1) "postcard" else "postcards"} in all."
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Daily reminder at 8 PM", modifier = Modifier.weight(1f))
                    Switch(
                        checked = s.reminder,
                        onCheckedChange = { on ->
                            if (!on) {
                                s.changeReminder(false)
                            } else if (Build.VERSION.SDK_INT >= 33 &&
                                ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                askPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                s.changeReminder(true)
                            }
                        }
                    )
                }
                if (s.postcards.isNotEmpty()) {
                    OutlinedButton(onClick = { viewer = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Flip through the stack")
                    }
                }
                if (!canAdd) {
                    Panel { Text("You’ve filed $MAX_PER_DAY postcards today. The stack is full until tomorrow.") }
                } else {
                    Panel {
                        Text("Today: $todayCount of $MAX_PER_DAY postcards", fontWeight = FontWeight.Bold)
                        PhotoPicker(s.store, photo) { photo = it }
                        OutlinedTextField(
                            value = line,
                            onValueChange = { if (it.length <= 140) line = it },
                            label = { Text("One line about this moment") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ErrorText(err)
                        Button(onClick = {
                            val p = photo
                            when {
                                p == null -> err = "Add a photo first."
                                line.isBlank() -> err = "Write one line first."
                                else -> {
                                    s.add(Postcard(UUID.randomUUID().toString(), today, p, line.trim(), System.currentTimeMillis()))
                                    photo = null; line = ""; err = ""
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Add to the stack") }
                    }
                }
            }
        }
        if (s.postcards.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Empty("Your stack is empty. File your first postcard above.") }
        }
        itemsIndexed(s.postcards, key = { _, p -> p.id }) { i, p ->
            PostcardCard(s.store, p, i) { del = p }
        }
    }
    if (viewer) PostcardViewer(s.store, s.postcards) { viewer = false }
    del?.let { p ->
        ConfirmDelete("Delete this postcard?", onYes = { s.remove(p); del = null }, onNo = { del = null })
    }
}

@Composable
private fun FlipCard(
    store: Store, p: Postcard, tilt: Float, sample: Int, textSize: Int, modifier: Modifier = Modifier
) {
    var flipped by remember { mutableStateOf(false) }
    val rot by animateFloatAsState(if (flipped) 180f else 0f, label = "flip")
    val navy = Color(0xFF14213D)
    val red = Color(0xFFD62839)
    val date = LocalDate.parse(p.day)

    Surface(
        onClick = { flipped = !flipped },
        shape = RoundedCornerShape(3.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        modifier = modifier
            .aspectRatio(1.5f)
            .graphicsLayer { rotationY = rot; rotationZ = tilt; cameraDistance = 12f * density }
    ) {
        Box(Modifier.fillMaxSize().padding(6.dp)) {
            if (rot <= 90f) {
                Photo(store, p.photo, Modifier.fillMaxSize(), sample = sample, desc = "Postcard photo")
                Text(
                    fmtDate(date, short = true), color = red, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .rotate(-4f)
                        .background(Color.White)
                        .border(1.5.dp, red, RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) {
                    Text(
                        p.text, color = navy, fontFamily = FontFamily.Cursive,
                        fontSize = textSize.sp, lineHeight = (textSize + 2).sp
                    )
                    Text(
                        fmtDate(date), color = Color(0xFF5D6B82), fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        }
    }
}

@Composable
private fun PostcardCard(store: Store, p: Postcard, index: Int, onDelete: () -> Unit) {
    val tilt = listOf(-1.6f, 1.2f, -0.6f)[index % 3]
    Box(Modifier.fillMaxWidth()) {
        FlipCard(store, p, tilt, sample = 2, textSize = 18, modifier = Modifier.fillMaxWidth())
        Surface(
            onClick = onDelete,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp).size(28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("×", color = MaterialTheme.colorScheme.background, fontSize = 16.sp)
            }
        }
    }
}

/** Full-screen swipe-through of every postcard, newest first. Tap a card to flip it. */
@Composable
private fun PostcardViewer(store: Store, cards: List<Postcard>, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val pager = rememberPagerState { cards.size }
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${pager.currentPage + 1} of ${cards.size}", fontWeight = FontWeight.Bold)
                    TextButton(onClick = onClose) { Text("Close") }
                }
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    pageSpacing = 16.dp,
                    verticalAlignment = Alignment.CenterVertically
                ) { page ->
                    FlipCard(store, cards[page], tilt = 0f, sample = 1, textSize = 28, modifier = Modifier.fillMaxWidth())
                }
                Text(
                    "Swipe for more. Tap a postcard to flip it.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ Museum */

private val curatorNotes = listOf<(String) -> String>(
    { n -> "A $n of uncertain origin. Experts agree it has presence. Please do not touch, tempting as it is." },
    { n -> "Once overlooked, this $n now commands the room. Scholars call its quiet confidence unmistakable." },
    { n -> "This $n was found exactly where it was left. Its meaning is still debated, mostly by its owner." },
    { n -> "The $n represents a defining moment in everyday life. It asks nothing of you, which is rare." },
    { n -> "A rare surviving $n. Curators note its remarkable ordinariness, which they consider a feat." }
)

@Composable
fun MuseumScreen(s: AppState) {
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<Exhibit?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Tiny Museum", "${s.exhibits.size} ${if (s.exhibits.size == 1) "exhibit" else "exhibits"} on display.")
                Panel {
                    PhotoPicker(s.store, photo) { photo = it }
                    OutlinedTextField(
                        value = name, onValueChange = { if (it.length <= 60) name = it },
                        label = { Text("Exhibit name (e.g. The Lucky Mug)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc, onValueChange = { desc = it },
                        label = { Text("Curator’s description (make it up)") },
                        minLines = 3, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = {
                        val n = name.trim().replace(Regex("^the\\s+", RegexOption.IGNORE_CASE), "")
                            .lowercase().ifEmpty { "object" }
                        desc = curatorNotes.random()(n)
                    }) { Text("Write a curator’s note for me") }
                    ErrorText(err)
                    Button(onClick = {
                        val p = photo
                        when {
                            p == null -> err = "Add a photo of the object."
                            name.isBlank() -> err = "Give the exhibit a name."
                            else -> {
                                s.add(Exhibit(UUID.randomUUID().toString(), System.currentTimeMillis(), p, name.trim(), desc.trim()))
                                photo = null; name = ""; desc = ""; err = ""
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Put it on display") }
                }
            }
        }
        if (s.exhibits.isEmpty()) item { Empty("The gallery is bare. Photograph something you like.") }
        itemsIndexed(s.exhibits, key = { _, e -> e.id }) { i, e ->
            ExhibitCard(s.store, e, i + 1) { del = e }
        }
    }
    del?.let { e ->
        ConfirmDelete("Remove this exhibit?", onYes = { s.remove(e); del = null }, onNo = { del = null })
    }
}

@Composable
private fun ExhibitCard(store: Store, e: Exhibit, number: Int, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = BorderStroke(1.dp, cs.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDelete) { Text("Remove") }
            }
            Box(
                Modifier.fillMaxWidth().background(cs.background).border(1.dp, cs.outline).padding(14.dp)
            ) {
                Photo(
                    store, e.photo, Modifier.fillMaxWidth().heightIn(max = 300.dp),
                    scale = ContentScale.Fit, desc = e.name
                )
            }
            Row(Modifier.padding(top = 12.dp).height(IntrinsicSize.Min)) {
                Box(Modifier.width(4.dp).fillMaxHeight().background(cs.primary))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(e.name, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                    Text("Exhibit $number, acquired ${fmtMs(e.created)}", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    if (e.desc.isNotEmpty()) Text(e.desc, modifier = Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/* ---------------------------------------------------------------- Capsules */

private enum class Span(val label: String, val add: (LocalDateTime) -> LocalDateTime) {
    Week("1 week", { it.plusWeeks(1) }),
    Month("1 month", { it.plusMonths(1) }),
    Year("1 year", { it.plusYears(1) })
}

@Composable
fun CapsulesScreen(s: AppState) {
    val ctx = LocalContext.current
    var msg by rememberSaveable { mutableStateOf("") }
    var spanIdx by rememberSaveable { mutableIntStateOf(0) }
    var err by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<Capsule?>(null) }

    fun seal() {
        val sp = Span.values()[spanIdx]
        val opens = sp.add(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        s.add(Capsule(UUID.randomUUID().toString(), System.currentTimeMillis(), opens, sp.label, msg.trim(), false))
        msg = ""; err = ""
    }
    val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { seal() }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("Time Capsule Texts", "Write to your future self. It stays sealed until the date.")
                Panel {
                    OutlinedTextField(
                        value = msg, onValueChange = { msg = it },
                        label = { Text("Dear future me…") },
                        minLines = 4, modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Span.values().forEachIndexed { i, sp ->
                            FilterChip(selected = spanIdx == i, onClick = { spanIdx = i }, label = { Text(sp.label) })
                        }
                    }
                    ErrorText(err)
                    Button(onClick = {
                        if (msg.isBlank()) err = "Write a message first."
                        else if (Build.VERSION.SDK_INT >= 33 &&
                            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) askPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else seal()
                    }, modifier = Modifier.fillMaxWidth()) { Text("Seal it") }
                }
            }
        }
        if (s.capsules.isEmpty()) item { Empty("No capsules yet. Seal your first message above.") }
        items(s.capsules, key = { it.id }) { c -> CapsuleCard(c, { s.open(c) }, { del = c }) }
    }
    del?.let { c ->
        ConfirmDelete("Delete this letter?", onYes = { s.remove(c); del = null }, onNo = { del = null })
    }
}

@Composable
private fun CapsuleCard(c: Capsule, onOpen: () -> Unit, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val now = System.currentTimeMillis()
    val locked = c.opens > now
    val days = Math.ceil((c.opens - now) / 86_400_000.0).toInt()
    Card(
        colors = CardDefaults.cardColors(containerColor = if (locked) cs.surfaceVariant else cs.surface),
        border = BorderStroke(1.dp, cs.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (locked) {
                Text("Sealed", fontWeight = FontWeight.Bold)
                Text(
                    "Opens ${fmtMs(c.opens)} (in $days ${if (days == 1) "day" else "days"}). Written ${fmtMs(c.written)}, locked for ${c.span}.",
                    color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text(if (c.opened) "A letter from you" else "Ready to open", fontWeight = FontWeight.Bold)
                Text(
                    "Written ${fmtMs(c.written)}, locked for ${c.span}.",
                    color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                )
                if (c.opened) {
                    Text(c.text, fontFamily = FontFamily.Cursive, fontSize = 22.sp, lineHeight = 26.sp)
                    TextButton(onClick = onDelete) { Text("Delete letter") }
                } else {
                    Button(onClick = onOpen) { Text("Open the letter") }
                }
            }
        }
    }
}
