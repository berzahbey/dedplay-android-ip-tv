package com.iptv.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iptv.tv.AppViewModel
import com.iptv.tv.Screen

/** Filmler (kind = "movie") ve Diziler (kind = "series") ekrani. */
@Composable
fun BrowseScreen(vm: AppViewModel, kind: String) {
    val isSeries = kind == "series"
    val title = if (isSeries) "DİZİLER" else "FİLMLER"
    val backScreen = if (isSeries) Screen.SERIES else Screen.MOVIES

    // Oynaticidan donunce ayni grup / ayni film secili gelsin
    var col by remember { mutableIntStateOf(if (isSeries && vm.episodes != null) 1 else (vm.browseCol[kind] ?: 0)) }
    var gIdx by remember { mutableIntStateOf(vm.browseGroup[kind] ?: 0) }
    var iIdx by remember { mutableIntStateOf(vm.browseItem[kind] ?: 0) }
    LaunchedEffect(col, gIdx, iIdx) {
        vm.browseCol[kind] = col; vm.browseGroup[kind] = gIdx; vm.browseItem[kind] = iIdx
    }
    val fr = remember { FocusRequester() }
    RegisterKeyFocus(fr)
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }

    val groups = vm.groups(kind)
    val gSel = gIdx.coerceIn(0, (groups.size - 1).coerceAtLeast(0))
    val group = groups.getOrNull(gSel)
    val items = if (group != null) vm.itemsIn(kind, group) else emptyList()
    val eps = vm.episodes
    val listSize = if (isSeries && eps != null) eps.size else items.size
    val iSel = iIdx.coerceIn(0, (listSize - 1).coerceAtLeast(0))
    // Afisli izgara: Ayarlar > Film / dizi gorunumu. Dizi bolumleri her zaman liste.
    val grid = vm.isGrid(kind) && !(isSeries && eps != null)
    var gridCols by remember { mutableIntStateOf(5) }

    BackHandler {
        if (isSeries && vm.episodes != null) { vm.closeEpisodes(); iIdx = 0 }
        else vm.openScreen(Screen.LIVE)
    }

    /** Sagdaki listede i. ogeyi ac (film oynat / dizi bolumlerini getir / bolumu oynat). */
    fun openAt(i: Int) {
        if (isSeries && eps != null) {
            if (eps.getOrNull(i) != null) {
                vm.playVodQueue(eps.map { "${vm.episodesTitle} · ${it.title}" to it.url }, i, backScreen, kind)
            }
        } else {
            items.getOrNull(i)?.let {
                if (isSeries) vm.openSeries(it)
                else vm.playVodQueue(items.map { m -> m.name to m.url }, i, backScreen, kind)
                if (isSeries) iIdx = 0
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(ScreenBg)
            .tvKeys(
                onUp = {
                    if (col == 0) gIdx = (gSel - 1).coerceAtLeast(0)
                    else if (grid) { if (iSel - gridCols >= 0) iIdx = iSel - gridCols }
                    else iIdx = (iSel - 1).coerceAtLeast(0)
                    true
                },
                onDown = {
                    val last = (listSize - 1).coerceAtLeast(0)
                    if (col == 0) gIdx = (gSel + 1).coerceAtMost((groups.size - 1).coerceAtLeast(0))
                    else if (grid) {
                        // Alt satir varsa ona in; son satir eksikse son afise gec
                        if (iSel / gridCols < last / gridCols) iIdx = (iSel + gridCols).coerceAtMost(last)
                    }
                    else iIdx = (iSel + 1).coerceAtMost(last)
                    true
                },
                onLeft = {
                    if (col == 0) {
                        // Kategorilerdeyken sol: ana menu (Filmler / Diziler satiri secili)
                        vm.pendingMenu = if (isSeries) 2 else 1
                        vm.openScreen(Screen.LIVE)
                    } else if (col == 1) {
                        if (grid && iSel % gridCols != 0) iIdx = iSel - 1
                        else {
                            if (isSeries && vm.episodes != null) vm.closeEpisodes()
                            col = 0
                        }
                    }
                    true
                },
                onRight = {
                    if (col == 0) { col = 1; iIdx = 0 }
                    else if (grid && (iSel + 1) % gridCols != 0 && iSel + 1 < listSize) iIdx = iSel + 1
                    true
                },
                onOk = {
                    if (col == 0) {
                        col = 1; iIdx = 0
                    } else {
                        openAt(iSel)
                    }
                },
                onLongOk = {
                    if (col == 0 && group != null) {
                        vm.toggleHidden(kind, group)
                        vm.toast("Gizlendi: $group  (geri açmak: Ayarlar > Grupları yönet)")
                    }
                }
            )
            .focusRequester(fr)
            .focusable()
    ) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            val compact = compactLists()
            Text(title, color = Accent, fontSize = (if (compact) 20 else 24).sp, modifier = Modifier.padding(bottom = if (compact) 8.dp else 12.dp))
            Row(Modifier.weight(1f)) {
                Column(Modifier.width(if (compact) 280.dp else 380.dp).fillMaxHeight()) {
                    PanelHeader("KATEGORİLER")
                    TvList(
                        rows = groups.map { ListRow(it) },
                        selected = if (col == 0) gSel else -1,
                        modifier = Modifier.weight(1f),
                        emptyText = if (vm.library == null) "Liste yükleniyor…" else "Bu bölümde içerik yok.",
                        onClick = { i ->
                            if (isSeries && vm.episodes != null) vm.closeEpisodes()
                            gIdx = i; col = 1; iIdx = 0
                        },
                        onLongClick = { i ->
                            groups.getOrNull(i)?.let {
                                vm.toggleHidden(kind, it)
                                vm.toast("Gizlendi: $it  (geri açmak: Ayarlar > Grupları yönet)")
                            }
                        }
                    )
                }
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (isSeries && eps != null) {
                        PanelHeader(vm.episodesTitle.uppercase())
                        val rows = remember(eps) { eps.map { ListRow("S${it.season} · ${it.title}") } }
                        TvList(
                            rows, if (col == 1) iSel else -1, Modifier.weight(1f),
                            onClick = { i -> col = 1; iIdx = i; openAt(i) }
                        )
                    } else {
                        PanelHeader(group?.uppercase() ?: "")
                        if (grid) {
                            val tiles = remember(items) { items.map { GridTile(it.name, it.logo) } }
                            TileGrid(
                                tiles, if (col == 1) iSel else -1, Modifier.weight(1f),
                                fixedCols = vm.posterCols,
                                emptyText = if (vm.episodesLoading) "Bölümler yükleniyor…" else "",
                                onCols = { gridCols = it },
                                onClick = { i -> col = 1; iIdx = i; openAt(i) }
                            )
                        } else {
                        val rows = remember(items) { items.map { ListRow(it.name, logo = it.logo) } }
                        TvList(
                            rows, if (col == 1) iSel else -1, Modifier.weight(1f), rowHeight = listRowH(64.dp),
                            emptyText = if (vm.episodesLoading) "Bölümler yükleniyor…" else "",
                            onClick = { i -> col = 1; iIdx = i; openAt(i) }
                        )
                        }
                    }
                }
            }
            Text(
                "▶/OK: Listeye geç · ◀: Gruplara dön / ana menü · Uzun OK (grup üstünde): gizle · Geri: Canlı TV",
                color = Color(0xFF94A3B8), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (vm.episodesLoading) {
            Text("Yükleniyor…", color = Color.White, fontSize = 20.sp, modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** Izgaradaki tek kutu: afis / logo, ad, alt yazi (orn. kanal no) ve rozet (★ ▶). */
data class GridTile(val title: String, val image: String, val sub: String = "", val badge: String = "")

/**
 * Afis (film / dizi) veya logo (canli TV) izgarasi. Secili kutuyu kendimiz yonetiriz (sanal odak),
 * TvList gibi. poster = true: 2:3 afis, kirpilir; false: genis kutu, logo sigdirilir.
 * onCols: ekrana sigan sutun sayisi (kumanda yon tuslari icin).
 */
@Composable
fun TileGrid(
    tiles: List<GridTile>,
    selected: Int,
    modifier: Modifier = Modifier,
    poster: Boolean = true,
    /** Satir basina kutu; 0 = otomatik (TV'de afis 4, diger cihazlarda genislige gore) */
    fixedCols: Int = 0,
    emptyText: String = "",
    onCols: (Int) -> Unit,
    onClick: (Int) -> Unit,
    onLongClick: ((Int) -> Unit)? = null
) {
    if (tiles.isEmpty()) {
        Box(modifier.padding(16.dp)) { Text(emptyText, color = Color.White, fontSize = 18.sp) }
        return
    }
    BoxWithConstraints(modifier) {
        val tv = rememberIsTv()
        val hGap = 10.dp
        val vGap = 12.dp
        val titleH = 38.dp // 2 satir ad: sabit yukseklik, satirlar hep ayni boyda olsun
        // Sutun: ayar > TV'de afis 4 > genislige gore (afis ~150dp, logo ~130dp)
        val cols = when {
            fixedCols > 0 -> fixedCols
            poster && tv -> 4
            else -> (maxWidth.value / (if (poster) 150f else 130f)).toInt()
        }.coerceIn(2, 8)
        SideEffect { onCols(cols) }
        // Ekrana tam sigan satir sayisi: yarim (kesik) satir kalmasin diye kutu boyu yukseklige gore ayarlanir
        val cellW = (maxWidth - hGap * (cols - 1)) / cols
        val naturalImgH = cellW * (if (poster) 1.5f else 0.625f)
        val naturalRowH = naturalImgH + titleH + vGap
        val rowsFit = Math.round((maxHeight + vGap) / naturalRowH).coerceAtLeast(1)
        val imgH = ((maxHeight - vGap * (rowsFit - 1)) / rowsFit - titleH).coerceAtLeast(48.dp)
        // Kaydirma satir satir: secili satir hep tam gorunur, ust satir sabit kalir
        val state = rememberLazyGridState()
        var topRow by remember { mutableIntStateOf(0) }
        LaunchedEffect(selected, cols, rowsFit, tiles.size) {
            if (selected < 0) return@LaunchedEffect
            val r = selected / cols
            if (r < topRow) topRow = r
            else if (r >= topRow + rowsFit) topRow = r - rowsFit + 1
            state.scrollToItem(topRow * cols)
        }
        val click by rememberUpdatedState(onClick)
        val longClick by rememberUpdatedState(onLongClick)
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            state = state,
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(hGap),
            verticalArrangement = Arrangement.spacedBy(vGap)
        ) {
            itemsIndexed(tiles) { i, t ->
                val sel = i == selected
                Column(
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(i) {
                            detectTapGestures(onTap = { click(i) }, onLongPress = { longClick?.invoke(i) })
                        }
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(imgH)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) RowSelected else RowBg),
                        contentAlignment = Alignment.Center
                    ) {
                        // Resim yoksa / yuklenemezse arkada ad gorunur
                        Text(
                            t.title, color = Color(0xFF94A3B8), fontSize = 13.sp, textAlign = TextAlign.Center,
                            maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp)
                        )
                        if (t.image.isNotEmpty()) {
                            AsyncImage(
                                model = t.image,
                                contentDescription = t.title,
                                contentScale = if (poster) ContentScale.Crop else ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().then(if (poster) Modifier else Modifier.padding(10.dp))
                            )
                        }
                        if (t.badge.isNotEmpty()) {
                            Text(
                                t.badge, color = Color(0xFFFFD54F), fontSize = 14.sp,
                                modifier = Modifier.align(Alignment.TopEnd)
                                    .background(Color(0xAA000000), RoundedCornerShape(bottomStart = 6.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (sel) Box(Modifier.fillMaxSize().border(3.dp, Accent, RoundedCornerShape(8.dp)))
                    }
                    Text(
                        if (t.sub.isNotEmpty()) "${t.sub}. ${t.title}" else t.title,
                        color = if (sel) Color.White else Accent,
                        fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 2,
                        lineHeight = 15.sp,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.height(titleH).padding(top = 4.dp, start = 2.dp, end = 2.dp)
                    )
                }
            }
        }
    }
}
