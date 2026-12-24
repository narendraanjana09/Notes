package com.nsa.notes.data

import androidx.compose.ui.graphics.Color

/** Colours and icon for a folder, taken straight from the design. */
data class FolderStyle(
    val key: String,
    /** Card / tile background. */
    val bg: Color,
    /** Accent for the icon and tag text. */
    val accent: Color,
    /** Tint of the soft circle in the folder tile corner. */
    val blob: Color,
    /** Id of the icon in [com.nsa.notes.ui.Icons]. */
    val icon: String,
) {
    /** The folder icon's colour: the orange text accent is too brown for an icon, so those use the brand orange. */
    val solid: Color get() = if (key == "personal" || key == "travel") Color(0xFFED6A23) else accent

    companion object {
        val Personal = FolderStyle("personal", Color(0xFFFFE3CB), Color(0xFFB9560F), Color(0x24ED6A23), com.nsa.notes.ui.Ico.User)
        val Work = FolderStyle("work", Color(0xFFEDE3F5), Color(0xFF6B3FA0), Color(0x1F6B3FA0), com.nsa.notes.ui.Ico.Briefcase)
        val Study = FolderStyle("study", Color(0xFFE1EDE5), Color(0xFF1F6B45), Color(0x1F1F6B45), com.nsa.notes.ui.Ico.GradCap)
        val Travel = FolderStyle("travel", Color(0xFFFFE0C2), Color(0xFFB9560F), Color(0x24ED6A23), com.nsa.notes.ui.Ico.Plane)
        val Health = FolderStyle("health", Color(0xFFFBDFDF), Color(0xFFB3363C), Color(0x1AB3363C), com.nsa.notes.ui.Ico.Heart)
        val Blue = FolderStyle("blue", Color(0xFFE3E9F4), Color(0xFF345696), Color(0x1F345696), com.nsa.notes.ui.Ico.Folder)
        val Butter = FolderStyle("butter", Color(0xFFFFF0C2), Color(0xFF8A6A00), Color(0x1F8A6A00), com.nsa.notes.ui.Ico.Folder)
        val Mint = FolderStyle("mint", Color(0xFFD9F0EA), Color(0xFF17695C), Color(0x1F17695C), com.nsa.notes.ui.Ico.Folder)
        val Rose = FolderStyle("rose", Color(0xFFF8DCE8), Color(0xFF9E2F66), Color(0x1F9E2F66), com.nsa.notes.ui.Ico.Folder)
        val Stone = FolderStyle("stone", Color(0xFFEBE5DF), Color(0xFF5E4B3E), Color(0x1F5E4B3E), com.nsa.notes.ui.Ico.Folder)
        val all = listOf(Personal, Work, Study, Travel, Health, Blue)
        /** Colours a note can be given: the folder palette plus four siblings from the same warm family. */
        val noteColors = all + listOf(Butter, Mint, Rose, Stone)
        val names = mapOf("personal" to "Peach", "work" to "Lavender", "study" to "Sage", "travel" to "Apricot", "health" to "Blush", "blue" to "Sky",
            "butter" to "Butter", "mint" to "Mint", "rose" to "Rose", "stone" to "Stone")
        /** A folder's style string is `colourKey` or `colourKey:iconId` once the user picked an icon. */
        fun of(key: String): FolderStyle { val k = key.substringBefore(':'); return noteColors.firstOrNull { it.key == k } ?: Personal }
        fun iconOf(style: String): String = style.substringAfter(':', "").ifEmpty { of(style).icon }
        fun withIcon(colour: String, icon: String) = "$colour:$icon"
        /** Icons the user can give a new folder. */
        val iconChoices = listOf(
            com.nsa.notes.ui.Ico.Folder, com.nsa.notes.ui.Ico.User, com.nsa.notes.ui.Ico.Briefcase, com.nsa.notes.ui.Ico.GradCap,
            com.nsa.notes.ui.Ico.Plane, com.nsa.notes.ui.Ico.Heart, com.nsa.notes.ui.Ico.Home, com.nsa.notes.ui.Ico.Star,
            com.nsa.notes.ui.Ico.Bell, com.nsa.notes.ui.Ico.Camera, com.nsa.notes.ui.Ico.Database, com.nsa.notes.ui.Ico.Sparkle,
        )
    }
}

/** What each of [FolderStyle.iconChoices] is called by screen readers. */
val FolderIconNames = listOf("Folder", "Person", "Briefcase", "Graduation cap", "Plane", "Heart", "Home", "Star", "Bell", "Camera", "Storage", "Sparkles")

/** Folders created on first launch; they match the design's folder list. */
val DefaultFolders = listOf("Personal" to "personal", "Work" to "work", "Study" to "study", "Travel" to "travel", "Health" to "health")
