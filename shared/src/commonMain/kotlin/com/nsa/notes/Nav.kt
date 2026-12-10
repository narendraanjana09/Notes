package com.nsa.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList

/**
 * A tiny string-route back stack. Routes are strings so the stack survives process death through
 * `rememberSaveable`:  "home", "editor/new", "editor/42", "list/pinned", ...
 */
@Stable
class Nav(val stack: SnapshotStateList<String>) {
    val top: String get() = stack.last()
    fun push(route: String) { if (top != route) stack.add(route) }
    fun pop(): Boolean { if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }; return false }
    /** Switches between the three main tabs without growing the stack. */
    fun switchTab(route: String) { if (top != route) { if (top in Tabs) stack[stack.lastIndex] = route else stack.add(route) } }
    fun reset(route: String) { stack.clear(); stack.add(route) }

    companion object {
        val Tabs = setOf("home", "folders", "profile")
    }
}

@Composable
fun rememberNav(start: String): Nav {
    val stack = rememberSaveable(saver = listSaver<SnapshotStateList<String>, String>(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf(start)
    }
    return androidx.compose.runtime.remember(stack) { Nav(stack) }
}

private fun <T> List<T>.toMutableStateList(): SnapshotStateList<T> = mutableStateListOf<T>().also { it.addAll(this) }
