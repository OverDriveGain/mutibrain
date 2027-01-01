package com.manarz.myagent.assist

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.manarz.myagent.MainActivity
import com.manarz.myagent.core.Beacon
import com.manarz.myagent.core.Target
import com.manarz.myagent.home.CritterController
import com.manarz.myagent.home.makeCritterWebView
import com.manarz.myagent.voice.GadkVoice
import kotlinx.coroutines.delay

private val Panel = Color(0xFF050608)       // the swarm's stage colour: the bees sit seamlessly in the card
private val Accent = Color(0xFF8059FF)

/**
 * The compact assistant (Digital assistant app → side-key hold): a small card
 * over whatever is on screen — the bees on top, the conversation as a few chat
 * lines, a type-or-talk row. It starts talking at once; ⤢ opens the full app
 * with the conversation still running; tapping outside / back ends it.
 */
class AssistActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) summon()
        onBackPressedDispatcher.addCallback(this) { dismiss() }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Panel, surface = Panel)) {
                AssistPanel(signedIn = Target.current().hasToken, onExpand = ::expand, onDismiss = ::dismiss,
                    onIdle = { finish() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        summon()
    }

    /** Every side-key hold: talk (a hold while already talking leaves it running). */
    private fun summon() {
        Beacon.send("assist-launch")
        if (Target.current().hasToken) GadkVoice.start()
    }

    private fun expand() {
        Beacon.send("assist-expand")
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun dismiss() {
        Beacon.send("assist-dismiss")
        GadkVoice.stop()
        finish()
    }
}

@Composable
private fun AssistPanel(signedIn: Boolean, onExpand: () -> Unit, onDismiss: () -> Unit, onIdle: () -> Unit) {
    val active by GadkVoice.active.collectAsState()
    val answering by GadkVoice.answering.collectAsState()
    val lines by GadkVoice.lines.collectAsState()
    val stage by GadkVoice.stageText.collectAsState()
    val connectStage by GadkVoice.connectStage.collectAsState()
    val mic by GadkVoice.micLevel.collectAsState()
    val out by GadkVoice.outLevel.collectAsState()
    var typed by remember { mutableStateOf("") }
    var everActive by remember { mutableStateOf(false) }
    val ctl = remember { CritterController() }
    val noRipple = remember { MutableInteractionSource() }

    val critterState = when {
        !active -> "idle"
        answering -> "talking"
        connectStage.isEmpty() -> "listening"
        else -> connectStage
    }
    LaunchedEffect(critterState) { ctl.setState(critterState); if (!active) ctl.setLevel(0f) }
    LaunchedEffect(mic, active, answering) { if (active && !answering) ctl.setLevel(mic) }
    LaunchedEffect(out, answering) { if (answering) ctl.setLevel(out) }
    LaunchedEffect(Unit) { GadkVoice.moves.collect { ctl.perform(it.name, it.duration) } }

    // the conversation ended by itself ("bye", music hand-off): fold the panel away,
    // unless it ended on an error the user should read, or they are typing
    LaunchedEffect(active) {
        if (active) { everActive = true; return@LaunchedEffect }
        if (!everActive) return@LaunchedEffect
        delay(2500)
        if (!GadkVoice.active.value && !GadkVoice.stageText.value.startsWith("✗") && typed.isEmpty()) onIdle()
    }

    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(active) { view.keepScreenOn = active; onDispose { view.keepScreenOn = false } }

    Box(Modifier.fillMaxSize().clickable(noRipple, null) { onDismiss() }) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .navigationBarsPadding().imePadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Panel)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(30.dp))
                .clickable(noRipple, null) {}          // taps inside the card don't dismiss
        ) {
            // ---- the bees
            Box(Modifier.fillMaxWidth().height(220.dp)) {
                AndroidView(
                    factory = { c -> makeCritterWebView(c, ctl, "critter=swarm&nochat=1&pts=0.3&pad=0.7") },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.destroy() },
                )
                Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoundIcon(Icons.Filled.OpenInFull, "Open MyAgent", onExpand)
                    RoundIcon(Icons.Filled.Close, "Close", onDismiss)
                }
            }

            // ---- the small chat
            val listState = rememberLazyListState()
            LaunchedEffect(lines.size, lines.lastOrNull()?.text?.length) {
                if (lines.isNotEmpty()) listState.scrollToItem(lines.size - 1)
            }
            val hint = when {
                !signedIn -> "Open MyAgent to sign in first"
                stage.isNotEmpty() -> stage
                active && lines.isEmpty() -> "Listening…"
                !active && lines.isEmpty() -> "Tap the mic or type"
                else -> ""
            }
            AnimatedVisibility(hint.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                Text(hint, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp))
            }
            if (lines.isNotEmpty()) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 190.dp).padding(horizontal = 12.dp),
                    state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(lines) { _, l -> Bubble(l) }
                }
            }

            // ---- type or talk
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (typed.isEmpty()) Text("Ask MyAgent…", color = Color.White.copy(alpha = 0.4f), fontSize = 15.sp)
                    BasicTextField(
                        typed, { typed = it },
                        enabled = signedIn,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { GadkVoice.sendText(typed); typed = "" }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Message" },
                    )
                }
                Spacer(Modifier.size(10.dp))
                val sending = typed.isNotBlank()
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(if (active && !sending) Color(0xFFFF4D66).copy(alpha = 0.22f) else Accent.copy(alpha = 0.9f))
                        .clickable(enabled = signedIn) {
                            if (sending) { GadkVoice.sendText(typed); typed = "" } else GadkVoice.toggle()
                        }
                        .semantics { contentDescription = if (sending) "Send" else if (active) "Stop talking" else "Talk" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        when { sending -> Icons.AutoMirrored.Filled.Send; active -> Icons.Filled.Stop; else -> Icons.Filled.Mic },
                        null, tint = if (active && !sending) Color(0xFFFF7373) else Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun Bubble(l: GadkVoice.Line) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (l.user) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            l.text,
            color = Color.White.copy(alpha = if (l.user) 0.95f else 0.9f),
            fontSize = 15.sp,
            modifier = Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (l.user) Accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp)) }
}
