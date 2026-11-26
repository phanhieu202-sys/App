package com.example.ui

import android.net.Uri
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.AppDatabase
import com.example.data.DocumentRepository
import com.example.data.ThemePreferences
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.reader.ReaderScreen
import com.example.ui.reader.ReaderViewModel
import com.example.ui.theme.MathDocxTheme
import kotlinx.coroutines.launch

const val ROUTE_LIBRARY = "library"
const val ROUTE_READER = "reader/{documentId}"

@Composable
fun MathDocxApp(
    incomingDocxUri: Uri? = null,
    onIncomingUriConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember(context) {
        val db = AppDatabase.getInstance(context)
        DocumentRepository(context.applicationContext, db.documentDao())
    }
    val themePrefs = remember(context) { ThemePreferences(context.applicationContext) }
    val savedDarkMode by themePrefs.isDarkMode.collectAsStateWithLifecycle(initialValue = null)
    val systemDark = isSystemInDarkTheme()
    val isDarkMode = savedDarkMode ?: systemDark
    val scope = rememberCoroutineScope()

    val navController = rememberNavController()
    val libraryViewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(repository)
    )

    // Handle external "Open with MathDocx" .docx intents (from Zalo, Telegram, Drive, File Manager)
    LaunchedEffect(incomingDocxUri) {
        if (incomingDocxUri != null) {
            libraryViewModel.importDocx(incomingDocxUri) { docId ->
                navController.navigate("reader/$docId") {
                    launchSingleTop = true
                }
            }
            onIncomingUriConsumed()
        }
    }

    MathDocxTheme(darkTheme = isDarkMode) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_LIBRARY,
        ) {
            composable(ROUTE_LIBRARY) {
                LibraryScreen(
                    viewModel = libraryViewModel,
                    isDarkMode = isDarkMode,
                    onToggleDarkMode = {
                        scope.launch { themePrefs.setDarkMode(!isDarkMode) }
                    },
                    onOpenDocument = { docId ->
                        navController.navigate("reader/$docId") {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = ROUTE_READER,
                arguments = listOf(navArgument("documentId") { type = NavType.LongType }),
            ) { backStackEntry ->
                val docId = backStackEntry.arguments?.getLong("documentId") ?: return@composable
                val readerViewModel: ReaderViewModel = viewModel(
                    key = "reader_$docId",
                    factory = ReaderViewModel.Factory(docId, repository),
                )
                ReaderScreen(
                    viewModel = readerViewModel,
                    isDarkMode = isDarkMode,
                    onToggleDarkMode = {
                        scope.launch { themePrefs.setDarkMode(!isDarkMode) }
                    },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
