package com.simplify.app.ui.screens.autolog

import androidx.compose.runtime.Composable

/** Demo and signed-in accounts share real device settings and the real widget picker. */
@Composable
fun AutoLogSetupRoute(onBack: () -> Unit, onDone: () -> Unit) = RealAutoLogSetupRoute(onBack, onDone)
