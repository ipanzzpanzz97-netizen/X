package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.AppContainer
import com.example.data.local.UserSettings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.auth.authStateFlow
import com.example.ui.screens.chat.ChatScreen
import com.example.ui.screens.chat.ChatViewModel
import com.example.ui.screens.explore.ExploreScreen
import com.example.ui.screens.gallery.GalleryScreen
import com.example.ui.screens.gallery.GalleryViewModel
import com.example.ui.screens.history.HistoryScreen
import com.example.ui.screens.history.HistoryViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.studio.ImageStudioScreen
import com.example.ui.screens.studio.ImageStudioViewModel
import com.example.ui.theme.LocalNovaColors
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf

object NavRoutes {
  const val ROUTE_CHAT = "chat"
  const val ROUTE_EXPLORE = "explore"
  const val ROUTE_STUDIO = "studio"
  const val ROUTE_GALLERY = "gallery"
  const val ROUTE_HISTORY = "history"
  const val ROUTE_SETTINGS = "settings"
}

private data class NavDestination(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

@Composable
fun NovaApp(container: AppContainer) {
  val context = LocalContext.current
  val preAuthSettings by container.settingsStore.settingsFlow
    .collectAsStateWithLifecycle(initialValue = UserSettings())
  val firebaseInitialized = remember(context) {
    try {
      if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
      }
      FirebaseApp.getApps(context).isNotEmpty()
    } catch (_: Exception) {
      false
    }
  }
  val authState = remember(firebaseInitialized) {
    if (firebaseInitialized) Firebase.auth.authStateFlow() else flowOf(null)
  }
  val initialUser = remember(firebaseInitialized) {
    if (firebaseInitialized) Firebase.auth.currentUser else null
  }
  val currentUser by authState.collectAsStateWithLifecycle(initialValue = initialUser)

  val user = currentUser
  if (user == null) {
    AuthScreen(
      language = preAuthSettings.language,
      onAuthSuccess = {},
    )
    return
  }

  key(user.uid) {
    LaunchedEffect(user.uid) {
      container.firestoreSyncRepository.ensureUserProfile(
        displayName = user.displayName ?: "NOVA User",
        preferredLanguage = preAuthSettings.language.name,
      )
      container.firestoreSyncRepository.observeUserConversations(user.uid)
        .catch { /* Keep local Room state available when offline */ }
        .collect { remoteConversations ->
          remoteConversations.forEach { remote ->
            container.chatRepository.upsertConversationFromRemote(remote)
          }
        }
    }

    val navController = rememberNavController()
    val chatViewModel: ChatViewModel = viewModel(
      key = "chat_${user.uid}",
      factory = ChatViewModel.factory(container),
    )
    val studioViewModel: ImageStudioViewModel = viewModel(
      key = "studio_${user.uid}",
      factory = ImageStudioViewModel.factory(container),
    )
    val galleryViewModel: GalleryViewModel = viewModel(
      key = "gallery_${user.uid}",
      factory = GalleryViewModel.factory(container),
    )
    val historyViewModel: HistoryViewModel = viewModel(
      key = "history_${user.uid}",
      factory = HistoryViewModel.factory(container),
    )
    val settingsViewModel: SettingsViewModel = viewModel(
      key = "settings_${user.uid}",
      factory = SettingsViewModel.factory(container),
    )

    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val providers by settingsViewModel.providers.collectAsStateWithLifecycle()
    val models by settingsViewModel.models.collectAsStateWithLifecycle()
    val strings = stringsFor(settings.language)
    val novaColors = LocalNovaColors.current

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: NavRoutes.ROUTE_CHAT

    val destinations = listOf(
      NavDestination(NavRoutes.ROUTE_CHAT, strings.navChat, Icons.Filled.Forum, Icons.Outlined.Forum),
      NavDestination(NavRoutes.ROUTE_EXPLORE, strings.navExplore, Icons.Filled.Explore, Icons.Outlined.Explore),
      NavDestination(NavRoutes.ROUTE_STUDIO, strings.navImageStudio, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
      NavDestination(NavRoutes.ROUTE_GALLERY, strings.navGallery, Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
      NavDestination(NavRoutes.ROUTE_HISTORY, strings.navHistory, Icons.Filled.History, Icons.Outlined.History),
      NavDestination(NavRoutes.ROUTE_SETTINGS, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings),
    )

    fun navigateTab(route: String) {
      navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
          saveState = true
        }
        launchSingleTop = true
        restoreState = true
      }
    }

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background),
    ) {
      val useRail = maxWidth >= 680.dp

      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          if (!useRail) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 0.dp,
            ) {
              destinations.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateTab(dest.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = dest.label,
                    )
                  },
                  label = {
                    Text(
                      text = dest.label,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = novaColors.accentMuted,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                  modifier = Modifier.testTag("nav_${dest.route}"),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        ) {
          if (useRail) {
            NavigationRail(
              containerColor = MaterialTheme.colorScheme.surface,
              modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding(),
            ) {
              destinations.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateTab(dest.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = dest.label,
                    )
                  },
                  label = {
                    Text(
                      text = dest.label,
                      maxLines = 1,
                      style = MaterialTheme.typography.labelSmall,
                    )
                  },
                  colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = novaColors.accentMuted,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                  modifier = Modifier.testTag("rail_${dest.route}"),
                )
              }
            }
            VerticalDivider(color = novaColors.border)
          }

          NavHost(
            navController = navController,
            startDestination = NavRoutes.ROUTE_CHAT,
            modifier = Modifier.weight(1f),
          ) {
            composable(NavRoutes.ROUTE_CHAT) {
              ChatScreen(
                viewModel = chatViewModel,
                strings = strings,
                onOpenSettings = { navigateTab(NavRoutes.ROUTE_SETTINGS) },
                onOpenImageStudio = { prefillPrompt ->
                  studioViewModel.prefillFromNavigation(prefillPrompt.ifBlank { null })
                  navigateTab(NavRoutes.ROUTE_STUDIO)
                },
              )
            }

            composable(NavRoutes.ROUTE_EXPLORE) {
              ExploreScreen(
                strings = strings,
                language = settings.language,
                providers = providers,
                models = models,
                onLaunchChatPrompt = { starter ->
                  chatViewModel.startNewChat(prefillPrompt = starter)
                  navigateTab(NavRoutes.ROUTE_CHAT)
                },
                onOpenImageStudio = { starter ->
                  studioViewModel.prefillFromNavigation(prompt = starter)
                  navigateTab(NavRoutes.ROUTE_STUDIO)
                },
              )
            }

            composable(NavRoutes.ROUTE_STUDIO) {
              ImageStudioScreen(
                viewModel = studioViewModel,
                strings = strings,
                onOpenSettings = { navigateTab(NavRoutes.ROUTE_SETTINGS) },
                onAnalyzeInChat = { imagePath ->
                  chatViewModel.startNewChat(prefillPrompt = "Analyze this image.")
                  chatViewModel.stageLocalImageAttachment(imagePath, "studio_image.png")
                  navigateTab(NavRoutes.ROUTE_CHAT)
                },
              )
            }

            composable(NavRoutes.ROUTE_GALLERY) {
              GalleryScreen(
                viewModel = galleryViewModel,
                strings = strings,
                onOpenStudio = { navigateTab(NavRoutes.ROUTE_STUDIO) },
                onEditInStudio = { item ->
                  studioViewModel.prefillFromNavigation(
                    prompt = item.prompt,
                    referencePath = item.outputImagePath,
                  )
                  navigateTab(NavRoutes.ROUTE_STUDIO)
                },
              )
            }

            composable(NavRoutes.ROUTE_HISTORY) {
              HistoryScreen(
                viewModel = historyViewModel,
                strings = strings,
                onOpenConversation = { convId ->
                  chatViewModel.openConversation(convId)
                  navigateTab(NavRoutes.ROUTE_CHAT)
                },
              )
            }

            composable(NavRoutes.ROUTE_SETTINGS) {
              SettingsScreen(
                viewModel = settingsViewModel,
                strings = strings,
              )
            }
          }
        }
      }
    }
  }
}
