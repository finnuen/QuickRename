package com.finnuen.quickrename

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finnuen.quickrename.ui.QuickRenameTheme
import com.finnuen.quickrename.ui.RenameScreen

/**
 * One entry point. The order is: theme state is read from the view model before anything is
 * drawn, the screen is composed, and the folder picker is a remembered launcher because a
 * configuration change must not lose the grant in flight.
 */
class MainActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val vm: RenameViewModel = viewModel()
      val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.chooseFolder(uri)
      }
      QuickRenameTheme(vm.themeMode) {
        RenameScreen(vm, onPickFolder = { picker.launch(null) })
      }
    }
  }
}
