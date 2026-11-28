package id.oscarmandala.otacix.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.oscarmandala.otacix.OtacixApp
import id.oscarmandala.otacix.data.LyricLine
import id.oscarmandala.otacix.data.Lyrics
import id.oscarmandala.otacix.util.LyricVideo
import id.oscarmandala.otacix.util.Mp4Encoder
import id.oscarmandala.otacix.util.PosterRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Video Lirik + Auto Edit: pilih bagian lirik, gaya, rasio, latar, huruf -> video MP4 untuk Status/Reels. */
@Composable
fun LyricVideoScreen(ui: UiState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p by OtacixApp.player.ui.collectAsStateWithLifecycle()
    val t = p.track

    // lirik
    var loading by remember(t?.id) { mutableStateOf(true) }
    var failed by remember(t?.id) { mutableStateOf(false) }
    var lines by remember(t?.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(t?.id, retry) {
        val tr = t ?: return@LaunchedEffect
        loading = true; failed = false
        try {
            val d = Lyrics.load(tr, force = retry > 0)
            lines = d?.lines?.filter { it.timeMs >= 0 && it.text.isNotBlank() }.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true; lines = emptyList()
        }
        loading = false
    }

    // pengaturan
    var style by remember { mutableIntStateOf(2) }
    var ratio by remember { mutableIntStateOf(2) }
    var bgMode by remember { mutableIntStateOf(0) }
    var font by remember { mutableIntStateOf(0) }
    var weight by remember { mutableIntStateOf(2) }
    var startMs by remember(t?.id) { mutableLongStateOf(0L) }
    var durMs by remember(t?.id) { mutableLongStateOf(15_000L) }
    var anchor by remember(t?.id) { mutableIntStateOf(-1) }

    fun autoEdit() {
        if (lines.isEmpty()) return
        val (s, d) = LyricVideo.autoSegment(lines)
        startMs = s; durMs = d; anchor = -1
        style = 2; ratio = 2; bgMode = 0
        toast(ctx, "Auto edit: bagian reff dipilih, gaya Kartu pemutar, 9:16")
    }
    // pertama kali lirik ada -> langsung pilih bagian terbaik
    LaunchedEffect(lines) { if (lines.isNotEmpty()) { val (s, d) = LyricVideo.autoSegment(lines); startMs = s; durMs = d } }

    fun tapLine(i: Int) {
        fun endOf(k: Int) = if (k + 1 < lines.size) lines[k + 1].timeMs else lines[k].timeMs + 4_000L
        if (anchor < 0) {
            anchor = i
            startMs = lines[i].timeMs
            durMs = (endOf(i) - startMs).coerceIn(3_000L, LyricVideo.MAX_SEC * 1000L)
        } else {
            val a = minOf(anchor, i); val b = maxOf(anchor, i)
            startMs = lines[a].timeMs
            durMs = (endOf(b) - startMs).coerceIn(3_000L, LyricVideo.MAX_SEC * 1000L)
            anchor = -1
        }
    }

    // sampul + warna
    var cover by remember(t?.cover) { mutableStateOf<Bitmap?>(null) }
    var accent by remember(t?.cover) { mutableIntStateOf(0xFF2B7BFF.toInt()) }
    LaunchedEffect(t?.cover) {
        val u = t?.cover ?: return@LaunchedEffect
        val b = try { PosterRenderer.loadCover(ctx, u) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        cover = b
        accent = withContext(Dispatchers.Default) { PosterRenderer.accentOf(b) }
    }

    // pratinjau bergerak (diputar berulang)
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(t?.id, lines, style, ratio, bgMode, font, weight, startMs, durMs, cover, accent) {
        val tr = t
        if (tr == null || lines.isEmpty()) { preview = null; return@LaunchedEffect }
        val (pw, ph) = LyricVideo.dims(ratio, 0.4f)
        val r = withContext(Dispatchers.Default) {
            LyricVideo.Renderer(LyricVideo.Params(style, ratio, bgMode, font, weight), LyricVideo.Assets(tr, cover, accent), pw, ph, startMs, durMs, lines)
        }
        val bufs = arrayOf(Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888))
        var k = 0
        val t0 = System.nanoTime()
        while (isActive) {
            val ms = ((System.nanoTime() - t0) / 1_000_000L) % durMs.coerceAtLeast(1000L)
            withContext(Dispatchers.Default) { r.draw(bufs[k], ms) }
            preview = bufs[k]
            k = k xor 1
            delay(50)
        }
    }

    // pembuatan video
    var progress by remember { mutableStateOf<Float?>(null) }
    var stage by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<LyricVideo.Result?>(null) }
    LaunchedEffect(t?.id, style, ratio, bgMode, font, weight, startMs, durMs) { result = null }

    fun make() {
        val tr = t ?: return
        if (progress != null || lines.isEmpty()) return
        scope.launch {
            progress = 0f; result = null
            try {
                stage = "Menyiapkan audio…"
                val audio = LyricVideo.fetchAudio(ctx, tr)
                stage = "Membuat video…"
                val res = LyricVideo.export(
                    ctx, LyricVideo.Params(style, ratio, bgMode, font, weight), LyricVideo.Assets(tr, cover, accent),
                    lines, startMs, durMs, audio,
                ) { progress = it }
                result = res
                when {
                    audio == null -> toast(ctx, "Audio tidak bisa diunduh, video dibuat tanpa suara")
                    !res.withAudio -> toast(ctx, "Format audio tidak cocok, video dibuat tanpa suara")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(ctx, "Gagal membuat video: " + (e.message ?: e.javaClass.simpleName).take(80))
            } finally {
                progress = null
            }
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBtn(Ic.Close, 44.dp, 22.dp, glass = true) { ui.lyricVideo = false }
            Txt("Video Lirik", 22.sp, FontWeight.ExtraBold)
        }

        when {
            t == null -> Msg("Putar lagu dulu, lalu buka Video Lirik dari pemutar.")
            loading -> Msg("Memuat lirik…")
            failed -> Msg("Gagal memuat lirik. Periksa koneksi internetmu.\nKetuk untuk coba lagi.", Modifier.tap { retry++ })
            lines.isEmpty() -> Msg("Lagu ini belum punya lirik bertanda waktu, jadi belum bisa dibuat video.\nKetuk untuk coba lagi.", Modifier.tap { retry++ })
            else -> {
                Txt("${t.title} · ${t.artist}", 14.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.7f), maxLines = 1, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))

                // pratinjau
                val (dw, dh) = LyricVideo.dims(ratio)
                Box(
                    Modifier.padding(top = 14.dp).widthIn(max = if (ratio == 3) 360.dp else 260.dp).fillMaxWidth(if (ratio == 3) 0.9f else 0.62f)
                        .aspectRatio(dw.toFloat() / dh).glass(RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val b = preview
                    if (b != null) Image(b.asImageBitmap(), "Pratinjau", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else Txt("Menyiapkan pratinjau…", 13.sp, color = Color.White.copy(alpha = 0.7f))
                }

                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Auto edit", Ic.Bolt, primary = true) { autoEdit() }
                }
                Txt("Auto edit memilih bagian reff otomatis. Atur sendiri di bawah bila mau.", 12.sp, color = Color.White.copy(alpha = 0.55f), align = TextAlign.Center, modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp))

                // pilih bagian lirik
                Label("Bagian lirik (ketuk baris awal, lalu baris akhir)")
                Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(210.dp).glass(RoundedCornerShape(22.dp))) {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(lines) { i, l ->
                            val inRange = l.timeMs >= startMs - 1 && l.timeMs < startMs + durMs
                            Txt(
                                l.text, 16.sp, FontWeight.Bold,
                                if (inRange) Yellow else Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth().tap { tapLine(i) },
                            )
                        }
                    }
                }
                if (anchor >= 0) Txt("Sekarang ketuk baris terakhir bagian yang kamu mau.", 12.sp, color = YellowSoft, modifier = Modifier.padding(top = 6.dp))

                // waktu
                Label("Waktu")
                TimeRow("Mulai", fmtTime(startMs), { startMs = (startMs - 500L).coerceAtLeast(0L) }, { startMs = (startMs + 500L).coerceAtMost(maxOf(0L, (t.dur * 1000L) - 3_000L)) })
                TimeRow("Durasi", fmt1(durMs) + " dtk", { durMs = (durMs - 500L).coerceAtLeast(3_000L) }, { durMs = (durMs + 500L).coerceAtMost(LyricVideo.MAX_SEC * 1000L) })

                Label("Gaya")
                Options(LyricVideo.styleNames, style) { style = it }
                Label("Rasio")
                Options(LyricVideo.ratioNames, ratio) { ratio = it }
                Label("Latar")
                Options(LyricVideo.bgNames, bgMode) { bgMode = it }
                Label("Huruf")
                Options(LyricVideo.fontNames, font) { font = it }
                Label("Ketebalan")
                Options(LyricVideo.weightNames, weight) { weight = it }

                val pr = progress
                if (pr != null) {
                    Txt("$stage ${(pr * 100).toInt()}%", 14.sp, FontWeight.SemiBold, YellowSoft, modifier = Modifier.padding(top = 22.dp))
                    Txt("Jangan tutup layar ini dulu. Video dibuat sepanjang durasinya.", 12.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(top = 4.dp))
                } else {
                    PillButton("Buat video", Ic.Play, primary = true, modifier = Modifier.padding(top = 22.dp)) { make() }
                }

                val res = result
                if (res != null && pr == null) {
                    Txt(if (res.withAudio) "Video siap (dengan suara)." else "Video siap (tanpa suara).", 14.sp, FontWeight.Bold, Color.White, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            PillButton("Simpan", Ic.Download) {
                                toast(ctx, if (Mp4Encoder.saveVideoToGallery(ctx, res.file, "otacix-lirik-${System.currentTimeMillis()}.mp4")) "Tersimpan di Galeri › Movies/Otacix" else "Simpan langsung butuh Android 10+. Gunakan Bagikan.")
                            }
                        }
                        item { PillButton("Status WA", Ic.Share) { if (!LyricVideo.share(ctx, res.file, "com.whatsapp")) toast(ctx, "WhatsApp tidak terpasang") } }
                        item { PillButton("WA Bisnis", Ic.Share) { if (!LyricVideo.share(ctx, res.file, "com.whatsapp.w4b")) toast(ctx, "WhatsApp Bisnis tidak terpasang") } }
                        item { PillButton("Instagram", Ic.Share) { if (!LyricVideo.share(ctx, res.file, "com.instagram.android")) toast(ctx, "Instagram tidak terpasang") } }
                        item { PillButton("Lainnya", Ic.Share) { LyricVideo.share(ctx, res.file) } }
                    }
                }
                Box(Modifier.height(36.dp))
            }
        }
    }
}

private fun fmt1(ms: Long): String = String.format("%.1f", ms / 1000f).replace('.', ',')

@Composable
private fun Msg(text: String, modifier: Modifier = Modifier) {
    Txt(text, 14.sp, color = Color.White.copy(alpha = 0.7f), align = TextAlign.Center, modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 60.dp))
}

@Composable
private fun Label(text: String) {
    Txt(text, 13.sp, FontWeight.SemiBold, Color.White.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
private fun Options(names: List<String>, sel: Int, onSel: (Int) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(names) { i, n -> Chip(n, sel == i) { onSel(i) } }
    }
}

@Composable
private fun TimeRow(label: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt("$label  $value", 15.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
        PillButton("−0,5 dtk", modifier = Modifier) { minus() }
        PillButton("+0,5 dtk", modifier = Modifier) { plus() }
    }
}
