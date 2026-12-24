package com.example.scamcallmonitor.ui

import androidx.compose.runtime.Composable

/** The simulator is supplied by the Lab source set. No call or storage adapters cross this boundary. */
internal interface CallPreview {
    val showOnHome: Boolean
    fun stop()
    @Composable fun Setup(open: () -> Unit)
    @Composable fun Home(onHelp: () -> Unit)
    @Composable fun History()
}
