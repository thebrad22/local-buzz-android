package com.localbuzz.app

import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint

/**
 * Bare host activity for Compose UI tests that need Hilt (`hiltViewModel()`)
 * without launching the full app (Splash/app-start resolution). Tests that
 * exercise Auth/Onboarding graphs in isolation mount them here instead of
 * racing [MainActivity]'s real app-start flow.
 */
@AndroidEntryPoint
class HiltTestActivity : ComponentActivity()
