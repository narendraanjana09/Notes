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
        val Indigo = FolderStyle("indigo", Color(0xFFDFDFF8), Color(0xFF4543A6), Color(0x1F4543A6), com.nsa.notes.ui.Ico.Folder)
        val Aqua = FolderStyle("aqua", Color(0xFFD3EDF5), Color(0xFF1B6A85), Color(0x1F1B6A85), com.nsa.notes.ui.Ico.Folder)
        val Coral = FolderStyle("coral", Color(0xFFFFD5CA), Color(0xFFB5432A), Color(0x1FB5432A), com.nsa.notes.ui.Ico.Folder)
        val Lime = FolderStyle("lime", Color(0xFFE8F2C8), Color(0xFF5B7012), Color(0x1F5B7012), com.nsa.notes.ui.Ico.Folder)
        val Plum = FolderStyle("plum", Color(0xFFF1DAF3), Color(0xFF8A2F93), Color(0x1F8A2F93), com.nsa.notes.ui.Ico.Folder)
        val Slate = FolderStyle("slate", Color(0xFFDFE5EA), Color(0xFF43525F), Color(0x1F43525F), com.nsa.notes.ui.Ico.Folder)
        val Honey = FolderStyle("honey", Color(0xFFFFE29A), Color(0xFF805300), Color(0x1F805300), com.nsa.notes.ui.Ico.Folder)
        val Fern = FolderStyle("fern", Color(0xFFCDE8CC), Color(0xFF2C6E2F), Color(0x1F2C6E2F), com.nsa.notes.ui.Ico.Folder)
        val Periwinkle = FolderStyle("periwinkle", Color(0xFFD2DEFC), Color(0xFF2F54A8), Color(0x1F2F54A8), com.nsa.notes.ui.Ico.Folder)
        val Cocoa = FolderStyle("cocoa", Color(0xFFE9D3C5), Color(0xFF7A4527), Color(0x1F7A4527), com.nsa.notes.ui.Ico.Folder)
        /** The Personal folder as it is made on first launch: sky blue, since the peach of [Personal] belongs to "All". Saved styles from the picker say "blue:…". */
        val Own = Blue.copy(key = "me", icon = com.nsa.notes.ui.Ico.User)
        val all = listOf(Personal, Work, Study, Travel, Health, Blue)
        /** Colours a folder can be given. */
        val folderColors = all + listOf(Butter, Mint, Rose, Indigo, Aqua, Coral, Lime, Plum, Stone, Slate)
        /** Colours a note can be given: those of the folders and four more, in four rows of five. */
        val noteColors = all + listOf(Butter, Mint, Rose, Stone, Indigo, Aqua, Coral, Lime, Plum, Slate, Honey, Fern, Periwinkle, Cocoa)
        val names = mapOf("personal" to "Peach", "work" to "Lavender", "study" to "Sage", "travel" to "Apricot", "health" to "Blush", "blue" to "Sky",
            "butter" to "Butter", "mint" to "Mint", "rose" to "Rose", "stone" to "Stone",
            "indigo" to "Indigo", "aqua" to "Aqua", "coral" to "Coral", "lime" to "Lime", "plum" to "Plum", "slate" to "Slate",
            "honey" to "Honey", "fern" to "Fern", "periwinkle" to "Periwinkle", "cocoa" to "Cocoa")
        /** A folder's style string is `colourKey` or `colourKey:iconId` once the user picked an icon. */
        fun of(key: String): FolderStyle { val k = key.substringBefore(':'); return if (k == Own.key) Own else noteColors.firstOrNull { it.key == k } ?: Personal }
        /** The colour to show as chosen when a folder is edited. */
        fun colourOf(style: String): String = of(style).key.let { if (it == Own.key) Blue.key else it }
        /** Older versions and backups have the default Personal folder in peach; it is sky blue now. */
        fun current(name: String, style: String) = if (style == Personal.key && name.equals("Personal", ignoreCase = true)) Own.key else style
        /** Emojis can no longer be chosen, but a folder that has one keeps it; icon ids are plain ASCII, emojis never are. */
        fun isEmoji(icon: String) = icon.any { it.code > 0x7F }
        fun iconOf(style: String): String = style.substringAfter(':', "").ifEmpty { of(style).icon }
        fun withIcon(colour: String, icon: String) = "$colour:$icon"
        /** Icons the user can give a folder and what screen readers call them, the ones people are most likely to want first. */
        val iconNames = linkedMapOf(
            com.nsa.notes.ui.Ico.Folder to "Folder", com.nsa.notes.ui.Ico.User to "Person", com.nsa.notes.ui.Ico.Briefcase to "Briefcase", "idea" to "Light bulb",
            "food" to "Spoon and spatula", com.nsa.notes.ui.Ico.Plane to "Plane", "cart" to "Shopping cart", "book" to "Open book",
            com.nsa.notes.ui.Ico.GradCap to "Graduation cap", "gym" to "Dumbbell", "wallet" to "Wallet", com.nsa.notes.ui.Ico.Home to "Home",
            com.nsa.notes.ui.Ico.Heart to "Heart", "calendar" to "Calendar", "movie" to "Movie", com.nsa.notes.ui.Ico.Star to "Star",
            "family" to "People", "gift" to "Gift", "music" to "Music note", "key" to "Key",
            "paw" to "Paw", "car" to "Car", "leaf" to "Leaf", com.nsa.notes.ui.Ico.Camera to "Camera",
            "game" to "Game controller", com.nsa.notes.ui.Ico.Bell to "Bell", com.nsa.notes.ui.Ico.Sparkle to "Sparkles", com.nsa.notes.ui.Ico.Database to "Storage",
        )
        val iconChoices = iconNames.keys.toList()
    }
}

/** Folders created on first launch; they match the design's folder list. */
val DefaultFolders = listOf("Personal" to "me", "Work" to "work", "Study" to "study", "Travel" to "travel", "Health" to "health")

/** The page with every note. It is not a folder: nothing is stored for it, so it can't be edited or deleted. */
const val ALL_NOTES = "All"
