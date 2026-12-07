package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.firestore.FamilyRepository
import com.example.data.local.DevicePreferencesStore
import com.example.data.model.DeviceRole
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChildCompanionScreen
import com.example.ui.screens.ParentShellScreen
import com.example.ui.screens.RoleSelectionScreen
import com.example.ui.theme.KindredGuardTheme
import com.example.viewmodel.FamilyViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KindredGuardTheme {
                KindredGuardApp()
            }
        }
    }
}

@Composable
private fun KindredGuardApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Parent"
        key(uid) {
            AuthenticatedFamilyHost(
                currentUserId = uid,
                userDisplayName = displayName,
            )
        }
    }
}

@Composable
private fun AuthenticatedFamilyHost(
    currentUserId: String,
    userDisplayName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FamilyViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FamilyViewModel(
                    repository = FamilyRepository(db),
                    prefsStore = DevicePreferencesStore(app),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                )
            }
        }
    )

    val localPrefs by viewModel.localPrefs.collectAsStateWithLifecycle()
    val childrenState by viewModel.childrenState.collectAsStateWithLifecycle()
    val children = (childrenState as? UiState.Success)?.data.orEmpty()

    val onSignOut: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    when (localPrefs.role) {
        DeviceRole.UNSET -> RoleSelectionScreen(
            children = children,
            onSelectParent = { viewModel.selectDeviceRole(DeviceRole.PARENT) },
            onSelectChild = { viewModel.selectDeviceRole(DeviceRole.CHILD) },
            onPairByCode = { code -> viewModel.pairChildByCode(code) },
            onSignOut = onSignOut
        )
        DeviceRole.PARENT -> ParentShellScreen(
            viewModel = viewModel,
            onSignOut = onSignOut
        )
        DeviceRole.CHILD -> ChildCompanionScreen(
            viewModel = viewModel
        )
    }
}
