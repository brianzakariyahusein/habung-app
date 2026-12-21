package id.habung.app.ui.shell

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.habung.app.ui.aktivitas.AktivitasScreen
import id.habung.app.ui.beranda.BerandaScreen
import id.habung.app.ui.chat.ChatScreen
import id.habung.app.ui.kelola.KelolaScreen
import id.habung.app.ui.navigation.HabungDestination
import id.habung.app.ui.navigation.HabungRoutes
import id.habung.app.ui.profile.ProfileScreen
import id.habung.app.ui.transaction.TransactionFormScreen

/**
 * Main app shell — placeholder.
 *
 * TODO(M10/M15): implement bottom navigation (Beranda, Aktivitas, Kelola, Profile) with the
 * central expandable (+) action button (Pemasukan, Transfer Uang ke Akun Lain, Pengeluaran)
 * that then turns into an AI Chat button (TDD §8.6, PRD §5.1 K).
 */
@Composable
fun HabungApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                HabungDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Text(destination.label.take(1)) },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HabungDestination.BERANDA.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(HabungDestination.BERANDA.route) { BerandaScreen() }
            composable(HabungDestination.AKTIVITAS.route) { AktivitasScreen() }
            composable(HabungDestination.KELOLA.route) { KelolaScreen() }
            composable(HabungDestination.PROFILE.route) { ProfileScreen() }
            composable(HabungRoutes.CHAT) { ChatScreen() }
            composable(
                route = HabungRoutes.TRANSACTION_FORM,
                arguments = listOf(navArgument("type") { type = NavType.StringType }),
            ) { entry ->
                TransactionFormScreen(type = entry.arguments?.getString("type") ?: "expense")
            }
        }
    }
}
