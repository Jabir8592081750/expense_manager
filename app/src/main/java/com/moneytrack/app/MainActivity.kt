package com.moneytrack.app

import android.os.Bundle
import android.widget.Toast
import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.os.Build
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.fragment.app.FragmentActivity
import com.moneytrack.app.auth.AuthStore
import com.moneytrack.app.auth.Biometric
import com.moneytrack.app.auth.LockState
import com.moneytrack.app.sms.SmsTracker
import com.moneytrack.app.data.RecurringKind
import com.moneytrack.app.recurring.RecurringEngine
import com.moneytrack.app.recurring.RecurringWorker
import com.moneytrack.app.ui.screens.DueReminderDialog
import com.moneytrack.app.ui.screens.EditRecurringScreen
import com.moneytrack.app.ui.screens.RecurringScreen
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import com.moneytrack.app.family.AppForeground
import com.moneytrack.app.ui.screens.FamilyActions
import com.moneytrack.app.ui.screens.FamilyScreen
import com.moneytrack.app.ui.screens.LoginScreen
import com.moneytrack.app.ui.screens.SetupAccountScreen
import com.moneytrack.app.ui.screens.SmsReviewDialog
import com.moneytrack.app.ui.screens.TerminalScreen
import com.moneytrack.app.screen.ScreenShareService
import com.moneytrack.app.screen.ScreenViewerActivity
import com.moneytrack.app.screen.IndicatorOverlay
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.moneytrack.app.data.TxType
import com.moneytrack.app.ui.MainViewModel
import com.moneytrack.app.ui.screens.AuditScreen
import com.moneytrack.app.ui.screens.BudgetsScreen
import com.moneytrack.app.ui.screens.EditTransactionScreen
import com.moneytrack.app.ui.screens.HomeScreen
import com.moneytrack.app.ui.screens.SavingsScreen
import com.moneytrack.app.ui.screens.SettingsScreen
import com.moneytrack.app.ui.screens.TransactionsScreen
import com.moneytrack.app.ui.theme.MoneyTheme
import java.time.LocalDate

class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()
    private lateinit var auth: AuthStore
    private var unlocked by mutableStateOf(LockState.unlocked)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        auth = AuthStore(this)
        RecurringWorker.schedule(this)
        handleIntent(intent)
        setContent {
            val theme by vm.prefs.theme.collectAsStateWithLifecycle()
            MoneyTheme(theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val bioAvailable = remember { Biometric.available(this@MainActivity) }
                    when {
                        !unlocked -> LoginScreen(
                            savedEmail = if (auth.hasAccount) auth.email else "",
                            biometricEnabled = auth.hasAccount && auth.biometricEnabled && bioAvailable,
                            onLogin = { e, p, onResult ->
                                vm.accountLogin(e, p) { ok, err ->
                                    if (ok) {
                                        // Establish local lock credentials so the app can unlock offline next time.
                                        val name = if (auth.hasAccount) auth.name else e.substringBefore("@")
                                        auth.createAccount(name, e, p, auth.hasAccount && auth.biometricEnabled)
                                        unlock(); onResult(true, null)
                                    } else if (auth.hasAccount && auth.verify(e, p)) {
                                        // Offline fallback: server unreachable but these credentials worked before.
                                        unlock(); onResult(true, null)
                                    } else {
                                        onResult(false, err)
                                    }
                                }
                            },
                            onBiometric = { Biometric.prompt(this@MainActivity, onSuccess = { unlock() }) },
                        )
                        else -> App(vm, auth, bioAvailable, onLock = { lock() })
                    }
                }
            }
        }
    }

    private fun unlock() { LockState.unlocked = true; unlocked = true }
    private fun lock() { LockState.unlocked = false; unlocked = false }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val id = intent?.getLongExtra(SmsTracker.EXTRA_PENDING_ID, -1L) ?: -1L
        if (id > 0) {
            vm.openReview(id)
            intent?.removeExtra(SmsTracker.EXTRA_PENDING_ID)
        }
        val rid = intent?.getLongExtra(RecurringEngine.EXTRA_RECURRING_ID, -1L) ?: -1L
        if (rid > 0) {
            vm.openReminder(rid)
            intent?.removeExtra(RecurringEngine.EXTRA_RECURRING_ID)
        }
    }

    override fun onStop() {
        super.onStop()
        AppForeground.visible = false
        if (!isChangingConfigurations) {
            LockState.backgroundedAt = System.currentTimeMillis()
            vm.accountBackup()
        }
    }

    override fun onStart() {
        super.onStart()
        AppForeground.visible = true
        vm.requestSync()
        val bg = LockState.backgroundedAt
        if (bg > 0 && System.currentTimeMillis() - bg > LockState.RELOCK_AFTER_MS) lock()
        LockState.backgroundedAt = 0L
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val title: String)

private val Tabs = listOf(
    Tab("home", "Home", Icons.Default.Home, "Money Tracker"),
    Tab("history", "History", Icons.Default.History, "Transactions"),
    Tab("budgets", "Budgets", Icons.Default.PieChart, "Budgets"),
    Tab("audit", "Audit", Icons.Default.CreditCard, "Card audit"),
    Tab("savings", "Savings", Icons.Default.Savings, "Savings"),
    Tab("settings", "Settings", Icons.Default.Settings, "Settings"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: MainViewModel, auth: AuthStore, bioAvailable: Boolean, onLock: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val reviewOpen by vm.reviewOpen.collectAsStateWithLifecycle()
    val preferredId by vm.reviewPreferredId.collectAsStateWithLifecycle()
    var bioEnabled by remember { mutableStateOf(auth.biometricEnabled) }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tabs.firstOrNull { it.route == route }
    val ctx = LocalContext.current
    var addGoalRequest by remember { mutableStateOf(false) }

    // Multi-SIM: which SIMs to monitor for bank SMS.
    var sims by remember { mutableStateOf(com.moneytrack.app.sms.Sims.active(ctx)) }
    var hasPhonePerm by remember { mutableStateOf(com.moneytrack.app.sms.Sims.hasPhoneStatePermission(ctx)) }
    val monitoredSims by vm.prefs.monitoredSims.collectAsStateWithLifecycle()
    val phonePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPhonePerm = granted
        if (granted) sims = com.moneytrack.app.sms.Sims.active(ctx)
        else Toast.makeText(ctx, "SIM access denied. Can't list SIMs to monitor.", Toast.LENGTH_LONG).show()
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri) { ok ->
            Toast.makeText(ctx, if (ok) "Exported" else "Export failed", Toast.LENGTH_SHORT).show()
        }
    }

    val smsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val ok = res[Manifest.permission.RECEIVE_SMS] == true
        vm.prefs.setSmsEnabled(ok)
        if (ok) {
            vm.scanInbox(30) { n ->
                Toast.makeText(ctx, if (n > 0) "Found $n bank SMS to review" else "SMS tracking is on", Toast.LENGTH_SHORT).show()
                if (n > 0) vm.openReview()
            }
        } else {
            Toast.makeText(
                ctx,
                "SMS permission blocked. Open App info > ⋮ > Allow restricted settings, then try again.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    val onSmsToggle: (Boolean) -> Unit = { on ->
        if (!on) vm.prefs.setSmsEnabled(false)
        else {
            val perms = mutableListOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
            if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
            smsPermLauncher.launch(perms.toTypedArray())
        }
    }

    // Screen viewing driven from the Terminal ("screen ..." commands)
    val cmdScope = rememberCoroutineScope()
    var pendingShareRoom by remember { mutableStateOf<String?>(null) }
    val projectionManager = remember { ctx.getSystemService(android.media.projection.MediaProjectionManager::class.java) }
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val room = pendingShareRoom; pendingShareRoom = null
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null && room != null) {
            ScreenShareService.start(ctx, result.resultCode, result.data!!, vm.accountToken, room)
            Toast.makeText(ctx, "Sharing is on. The badge shows whenever it's being viewed.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(ctx, "Screen sharing was not enabled", Toast.LENGTH_SHORT).show()
        }
    }

    // Handles "screen ..." commands typed in the Terminal. Returns false for a normal shell command.
    val onScreenCommand: (List<String>, (String) -> Unit) -> Boolean = handler@{ args, print ->
        if (args.firstOrNull() != "screen") return@handler false
        when (args.getOrNull(1)) {
            null, "help" -> print(
                "screen commands (this device is signed in as ${vm.accountStore.email.ifBlank { "?" }}):\n" +
                    "  screen pair          — show a code so the OTHER phone can pair with this one\n" +
                    "  screen link <code>   — pair THIS phone to the one that showed the code\n" +
                    "  screen list          — show paired phones and this device's role\n" +
                    "  screen share         — start sharing THIS screen (approve the one-time prompt)\n" +
                    "  screen view          — watch the paired phone's screen\n" +
                    "  screen stop          — stop sharing this screen\n"
            )
            "pair" -> vm.pairStart("This phone") { code, err ->
                print(if (code != null) "Pairing code: $code\nEnter it on the other phone within 10 minutes with:  screen link $code" else "Error: ${err ?: "could not get a code"}")
            }
            "link" -> {
                val code = args.getOrNull(2)?.filter(Char::isDigit) ?: ""
                if (code.length != 6) print("Usage: screen link <6-digit code>")
                else vm.pairClaim(code, "My phone") { ok, err ->
                    print(if (ok) "Paired. Now run:  screen view" else "Error: ${err ?: "pairing failed"}")
                }
            }
            "list" -> cmdScope.launch {
                vm.refreshPairs().join()
                val p = vm.pairs.value
                print(if (p.isEmpty()) "No paired phones yet. Run 'screen pair' on one and 'screen link <code>' on the other."
                    else p.joinToString("\n") { "- ${it.peerLabel.ifBlank { "phone" }} : you are the ${if (it.isHost) "VIEWED phone (can share)" else "VIEWER (can watch)"}" })
            }
            "share" -> cmdScope.launch {
                vm.refreshPairs().join()
                val room = vm.pairs.value.firstOrNull { it.isHost }?.roomId
                if (room == null) { print("No one is paired to view this phone yet. Run 'screen pair' here and 'screen link <code>' on the other phone first."); return@launch }
                if (!IndicatorOverlay.canShow(ctx)) {
                    print("First allow 'Display over other apps' so the viewing badge can show — opening that setting now; then run 'screen share' again.")
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + ctx.packageName)))
                    return@launch
                }
                pendingShareRoom = room
                print("Approve the 'Start recording' prompt once. After that, the other phone can watch any time without asking again.")
                projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
            }
            "view" -> cmdScope.launch {
                vm.refreshPairs().join()
                val room = vm.pairs.value.firstOrNull { it.isViewer }?.roomId
                if (room == null) { print("This phone isn't set up to view another yet. Run 'screen link <code>' here using the code from the other phone."); return@launch }
                print("Opening the other phone's screen…")
                ctx.startActivity(
                    Intent(ctx, ScreenViewerActivity::class.java)
                        .putExtra(ScreenViewerActivity.EXTRA_TOKEN, vm.accountToken)
                        .putExtra(ScreenViewerActivity.EXTRA_ROOM, room)
                )
            }
            "stop" -> { ScreenShareService.stop(ctx); print("Stopped sharing this screen.") }
            else -> print("Unknown: screen ${args.getOrNull(1)}. Try 'screen help'.")
        }
        true
    }

    // In-app update check (once per app open) + prompt
    val updateRel by vm.updateAvailable.collectAsStateWithLifecycle()
    val updateInstalling by vm.updateInstalling.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.checkForUpdate() }
    updateRel?.let { rel ->
        AlertDialog(
            onDismissRequest = { if (!updateInstalling) vm.dismissUpdate() },
            title = { Text("Update available") },
            text = {
                Text(
                    "Version ${rel.versionName} is ready to install." +
                        if (rel.notes.isNotBlank()) "\n\n${rel.notes.take(300)}" else "",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !updateInstalling,
                    onClick = { vm.installUpdate { m -> Toast.makeText(ctx, m, Toast.LENGTH_LONG).show() } },
                ) { Text(if (updateInstalling) "Downloading…" else "Update") }
            },
            dismissButton = { TextButton(enabled = !updateInstalling, onClick = { vm.dismissUpdate() }) { Text("Later") } },
        )
    }

    // SMS review popup
    if (reviewOpen) {
        val list = s.pendingSms
        if (list.isEmpty()) {
            if (s.loaded) androidx.compose.runtime.LaunchedEffect(Unit) { vm.closeReview() }
        } else {
            val current = list.firstOrNull { it.id == preferredId } ?: list.first()
            SmsReviewDialog(
                sms = current,
                position = 1,
                total = list.size,
                s = s,
                onSave = { t -> vm.saveFromSms(current, t) },
                onIgnore = { vm.ignoreSms(current) },
                onDismiss = { vm.closeReview() },
            )
        }
    }

    fun go(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val editTx: (Long) -> Unit = { id -> nav.navigate("tx?id=$id") }

    // Undo for any payment: a snackbar with an Undo button after each change.
    val snackbar = remember { SnackbarHostState() }
    val undo by vm.undo.collectAsStateWithLifecycle()
    LaunchedEffect(undo?.id) {
        val a = undo ?: return@LaunchedEffect
        val res = snackbar.showSnackbar(a.label, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long)
        if (res == SnackbarResult.ActionPerformed) vm.performUndo(a) else vm.dismissUndo(a)
    }

    // "Due tomorrow" reminder popup (opened from the notification).
    val reminderId by vm.reminderFor.collectAsStateWithLifecycle()
    reminderId?.let { rid ->
        val r = s.recurring.firstOrNull { it.id == rid }
        if (r != null) {
            DueReminderDialog(
                s, r,
                onActive = { m, a -> vm.setRecurringActive(r, true, m, a); vm.closeReminder() },
                onDeactivate = { vm.setRecurringActive(r, false); vm.closeReminder() },
                onDismiss = { vm.closeReminder() },
            )
        } else if (s.loaded && s.recurring.isNotEmpty()) {
            LaunchedEffect(rid) { vm.closeReminder() }
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(ctx, "Notifications are off, so you won't get the reminder the day before.", Toast.LENGTH_LONG).show()
    }
    val saveRecurring: (com.moneytrack.app.data.RecurringPayment) -> Unit = { r ->
        vm.saveRecurring(r)
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { if (tab != null) TopAppBar(title = { Text(tab.title) }) },
        bottomBar = {
            if (tab != null) NavigationBar {
                Tabs.forEach { t ->
                    NavigationBarItem(
                        selected = t.route == route,
                        onClick = { go(t.route) },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            when (route) {
                "history" -> ExtendedFloatingActionButton(
                    onClick = { nav.navigate("tx?type=EXPENSE") },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("Add") },
                )
                "savings" -> ExtendedFloatingActionButton(
                    onClick = { addGoalRequest = true },
                    icon = { Icon(Icons.Default.Add, null) },
                    text = { Text("New savings") },
                )
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    s, pad, { vm.shiftPeriod(-1) }, { vm.shiftPeriod(1) }, vm::resetPeriod, editTx, { go("history") }, { go("budgets") },
                    userName = auth.name,
                    pendingSmsCount = s.pendingSms.size,
                    onReviewSms = { vm.openReview() },
                    onAddExpense = { nav.navigate("tx?type=EXPENSE") },
                    onAddIncome = { nav.navigate("tx?type=INCOME") },
                    onOpenFamily = { nav.navigate("family") },
                    onOpenRecurring = { nav.navigate("recurring") },
                )
            }
            composable(
                "recurring?tab={tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 }),
            ) { e ->
                RecurringScreen(
                    s,
                    initialTab = e.arguments?.getInt("tab") ?: 0,
                    onBack = { nav.popBackStack() },
                    onAdd = { k -> nav.navigate("recurring/edit?kind=${k.name}") },
                    onEdit = { id -> nav.navigate("recurring/edit?id=$id") },
                    onToggle = { r, on -> vm.setRecurringActive(r, on) },
                    onUndoRun = vm::undoRun,
                )
            }
            composable(
                "recurring/edit?id={id}&kind={kind}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("kind") { type = NavType.StringType; defaultValue = "SUBSCRIPTION" },
                ),
            ) { e ->
                val id = e.arguments?.getLong("id")?.takeIf { it > 0 }
                val kind = runCatching { RecurringKind.valueOf(e.arguments?.getString("kind") ?: "SUBSCRIPTION") }.getOrDefault(RecurringKind.SUBSCRIPTION)
                EditRecurringScreen(s, id, kind, saveRecurring, vm::deleteRecurring, onBack = { nav.popBackStack() })
            }
            composable("history") {
                TransactionsScreen(s, pad, { vm.shiftPeriod(-1) }, { vm.shiftPeriod(1) }, vm::resetPeriod, editTx)
            }
            composable("budgets") {
                BudgetsScreen(s, pad, { vm.shiftPeriod(-1) }, { vm.shiftPeriod(1) }, vm::resetPeriod, vm::setBudget, vm::removeBudget)
            }
            composable("audit") {
                AuditScreen(s, pad, { vm.shiftPeriod(-1) }, { vm.shiftPeriod(1) }, vm::resetPeriod, vm::setCardBudget, vm::removeCardBudget)
            }
            composable("savings") {
                SavingsScreen(
                    s, pad, addGoalRequest, { addGoalRequest = false },
                    vm::saveGoal, vm::deleteGoal, vm::addDeposit, vm::deleteDeposit,
                    onAddToFamilyPot = { p, a, n -> vm.addToFamilyPot(p, a, n) },
                )
            }
            composable("settings") {
                SettingsScreen(
                    s, pad,
                    onCurrency = vm.prefs::setCurrency,
                    onStartDay = vm.prefs::setMonthStartDay,
                    onSaveCategory = vm::saveCategory,
                    onDeleteCategory = { c ->
                        vm.deleteCategory(c) { ok ->
                            if (!ok) Toast.makeText(ctx, "Can't delete: some transactions use this category", Toast.LENGTH_LONG).show()
                        }
                    },
                    onSavePaymentMethod = vm::savePaymentMethod,
                    onDeletePaymentMethod = vm::deletePaymentMethod,
                    onExport = { exportLauncher.launch("money-tracker-${LocalDate.now()}.csv") },
                    onTheme = vm.prefs::setTheme,
                    onSmsToggle = onSmsToggle,
                    onScanInbox = {
                        vm.scanInbox(30) { n ->
                            Toast.makeText(ctx, if (n > 0) "Found $n new bank SMS" else "No new bank SMS found", Toast.LENGTH_SHORT).show()
                            if (n > 0) vm.openReview()
                        }
                    },
                    sims = sims,
                    monitoredSims = monitoredSims,
                    hasPhonePermission = hasPhonePerm,
                    onRequestSimAccess = { phonePermLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                    onToggleSim = { subId, on -> vm.setSimMonitored(subId, on, sims.map { it.subId }) },
                    userEmail = auth.email,
                    biometricAvailable = bioAvailable,
                    biometricEnabled = bioEnabled,
                    onBiometricToggle = { auth.biometricEnabled = it; bioEnabled = it },
                    onChangePassword = { old, new -> if (auth.checkPassword(old)) { auth.changePassword(new); true } else false },
                    onLock = onLock,
                    onOpenFamily = { nav.navigate("family") },
                    onOpenTerminal = { nav.navigate("terminal") },
                    onLogout = { vm.accountLogout(); onLock() },
                    versionName = vm.currentVersionName(),
                    onCheckUpdate = {
                        Toast.makeText(ctx, "Checking for updates…", Toast.LENGTH_SHORT).show()
                        vm.checkForUpdate { msg -> if (msg != null) Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show() }
                    },
                )
            }
            composable("terminal") {
                TerminalScreen(pad, onScreenCommand = onScreenCommand)
            }
            composable("family") {
                FamilyScreen(
                    s, auth.name,
                    FamilyActions(
                        test = vm::familyTest,
                        create = vm::familyCreate,
                        join = vm::familyJoin,
                        setSharing = { vm.familySetSharing(it) },
                        newCode = vm::familyNewCode,
                        leave = vm::familyLeave,
                        syncNow = vm::familySyncNow,
                    ),
                    onBack = { nav.popBackStack() },
                )
            }
            composable(
                "tx?id={id}&type={type}",
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                    navArgument("type") { type = NavType.StringType; defaultValue = "EXPENSE" },
                ),
            ) { e ->
                val id = e.arguments?.getLong("id")?.takeIf { it > 0 }
                val type = runCatching { TxType.valueOf(e.arguments?.getString("type") ?: "EXPENSE") }.getOrDefault(TxType.EXPENSE)
                EditTransactionScreen(s, id, type, { t, g -> vm.saveTransaction(t, g) }, vm::deleteTransaction, onBack = { nav.popBackStack() })
            }
        }
    }
}
