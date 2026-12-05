@file:OptIn(ExperimentalMaterial3Api::class)

package com.dianet.vouchers.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dianet.vouchers.R
import com.dianet.vouchers.system.MonitorService
import java.io.OutputStream

enum class Route(val label: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Rounded.Home),
    ARCHIVE("الأرشيف", Icons.Rounded.Archive),
    FEED("التغذية", Icons.Rounded.Inventory2),
    SALES("المبيعات", Icons.Rounded.BarChart),
    MORE("المزيد", Icons.Rounded.GridView),
    STOCK("إدارة المخزون", Icons.Rounded.Inventory2),
    PACKAGES("باقات الكروت", Icons.Rounded.Sell),
    OFFERS("عروض الباقات", Icons.Rounded.LocalOffer),
    WALLETS("المحافظ", Icons.Rounded.AccountBalanceWallet),
    MANUAL("الإرسال اليدوي", Icons.Rounded.Send),
    BACKUP("النسخ الاحتياطي", Icons.Rounded.Backup),
    SETTINGS("الإعدادات", Icons.Rounded.Settings)
}

private val bottom = listOf(Route.HOME, Route.ARCHIVE, Route.FEED, Route.SALES, Route.MORE)
private val moreChildren = listOf(Route.PACKAGES, Route.OFFERS, Route.WALLETS, Route.MANUAL, Route.BACKUP, Route.SETTINGS)

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var pendingExport: ((OutputStream) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MonitorService.startIfEnabled(this)

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val dark = resolveDark(settings.themeMode)
            val ctx = LocalContext.current

            val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
                val block = pendingExport
                if (uri != null && block != null) vm.runExport(uri, block)
                pendingExport = null
            }
            val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
            LaunchedEffect(Unit) { permLauncher.launch(Health.runtimePermissions()) }

            val exporter: (String, (OutputStream) -> Unit) -> Unit = { name, block ->
                pendingExport = block
                exportLauncher.launch(name)
            }

            DiaNetTheme(dark) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalExporter provides exporter
                ) {
                    AppRoot(vm, dark)
                }
            }
        }
    }
}

@Composable
private fun AppRoot(vm: AppViewModel, dark: Boolean) {
    var routeName by rememberSaveable { mutableStateOf(Route.HOME.name) }
    val route = Route.valueOf(routeName)
    val snack = remember { SnackbarHostState() }
    val reservedCount by vm.reservedCount.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }

    fun go(r: Route) { routeName = r.name }
    BackHandler(enabled = route != Route.HOME) {
        go(
            when (route) {
                in moreChildren -> Route.MORE
                Route.STOCK -> Route.FEED
                else -> Route.HOME
            }
        )
    }

    val settings by vm.settings.collectAsStateWithLifecycle()

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (route == Route.HOME) {
                            Image(
                                painterResource(R.drawable.logo_dianet), null,
                                Modifier.size(34.dp).clip(CircleShape)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("ضياء نت", fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                        } else Text(route.label, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    if (route !in bottom) IconButton(onClick = {
                        go(if (route == Route.STOCK) Route.FEED else Route.MORE)
                    }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "رجوع") }
                },
                actions = {
                    IconButton(onClick = {
                        vm.updateSettings { it.copy(themeMode = if (dark) 1 else 2) }
                    }) { Icon(if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, "الوضع") }
                    if (settings.themeMode != 0) {
                        TextButton(onClick = { vm.updateSettings { it.copy(themeMode = 0) } }) { Text("تلقائي") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            NavigationBar {
                bottom.forEach { r ->
                    val selected = route == r || (r == Route.MORE && route in moreChildren) || (r == Route.FEED && route == Route.STOCK)
                    NavigationBarItem(
                        selected = selected, onClick = { go(r) },
                        icon = {
                            if (r == Route.MORE && reservedCount > 0) BadgedBox(badge = { Badge { Text("$reservedCount") } }) { Icon(r.icon, r.label) }
                            else Icon(r.icon, r.label)
                        },
                        label = { Text(r.label) }
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            AnimatedContent(
                targetState = route, label = "nav",
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (fadeIn() + slideInHorizontally { if (forward) -it / 8 else it / 8 }) togetherWith
                        (fadeOut() + slideOutHorizontally { if (forward) it / 8 else -it / 8 })
                }
            ) { r ->
                when (r) {
                    Route.HOME -> HomeScreen(vm, ::go)
                    Route.ARCHIVE -> ArchiveScreen(vm)
                    Route.FEED -> FeedScreen(vm) { go(Route.STOCK) }
                    Route.SALES -> SalesScreen(vm)
                    Route.MORE -> MoreScreen(::go)
                    Route.STOCK -> StockScreen(vm)
                    Route.PACKAGES -> PackagesScreen(vm)
                    Route.OFFERS -> OffersScreen(vm) { id -> vm.feedSelect(id); go(Route.FEED) }
                    Route.WALLETS -> WalletsScreen(vm)
                    Route.MANUAL -> ManualScreen(vm)
                    Route.BACKUP -> BackupScreen(vm)
                    Route.SETTINGS -> SettingsScreen(vm)
                }
            }
        }
    }
}

@Composable
private fun MoreScreen(go: (Route) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        moreChildren.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { r ->
                    Card(
                        onClick = { go(r) }, modifier = Modifier.weight(1f).height(110.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
                            Icon(r.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(r.label, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
