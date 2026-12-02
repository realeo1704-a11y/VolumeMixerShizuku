package io.github.realeo1704.volumemixershizuku

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.realeo1704.volumemixershizuku.ui.MainViewModel
import io.github.realeo1704.volumemixershizuku.ui.VolumeMixerApp
import io.github.realeo1704.volumemixershizuku.ui.theme.VolumeMixerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as VolumeMixerApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VolumeMixerTheme {
                VolumeMixerApp(viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setScreenActive(true)
    }

    override fun onStop() {
        viewModel.setScreenActive(false)
        super.onStop()
    }
}
