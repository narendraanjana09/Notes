package com.nsa.notes.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.nsa.notes.data.FolderStyle

/** A folder's icon as it looks everywhere: two-tone, in the folder's own colour unless [tint] says otherwise. [style] is the folder's style string. */
@Composable
fun FolderIcon(style: String, size: Dp, modifier: Modifier = Modifier, tint: Color = N.c.toneAccent(FolderStyle.of(style).solid)) =
    SvgIcon(DuoIcons.id(FolderStyle.iconOf(style)), modifier, size, tint)

/**
 * Two-tone versions of the icons a folder can have: a soft shape under a solid one, both in the same tint.
 * The renderer swaps #2B1A10 for the tint, so one drawing works in every folder colour.
 */
internal object DuoIcons {
    fun id(icon: String): String = if ("duo:$icon" in all) "duo:$icon" else icon

    val all: Map<String, IconSvg> = mapOf(
        "duo:${Ico.Folder}" to IconSvg(24f, """<path d="M3 7.5A3.5 3.5 0 0 1 6.5 4H9.1C10 4 10.8 4.4 11.4 5.1L12.3 6.2C12.7 6.7 13.3 7 13.9 7H17.5A3.5 3.5 0 0 1 21 10.5V13H3z" fill="#2B1A10" opacity=".36"/><path d="M6.5 10.2H17.5A3.5 3.5 0 0 1 21 13.7V16.5A3.5 3.5 0 0 1 17.5 20H6.5A3.5 3.5 0 0 1 3 16.5V13.7A3.5 3.5 0 0 1 6.5 10.2z" fill="#2B1A10"/>"""),
        "duo:${Ico.User}" to IconSvg(24f, """<path d="M4.5 18.2C4.5 15.3 7.9 13.5 12 13.5S19.5 15.3 19.5 18.2C19.5 19.9 18.3 21 16.5 21H7.5C5.7 21 4.5 19.9 4.5 18.2z" fill="#2B1A10" opacity=".36"/><circle cx="12" cy="7.6" r="4.4" fill="#2B1A10"/>"""),
        "duo:${Ico.Briefcase}" to IconSvg(24f, """<path d="M3 10.5V16.5A3.5 3.5 0 0 0 6.5 20H17.5A3.5 3.5 0 0 0 21 16.5V10.5z" fill="#2B1A10" opacity=".36"/><path d="M8.7 7V6A2.3 2.3 0 0 1 11 3.7H13A2.3 2.3 0 0 1 15.3 6V7" fill="none" stroke="#2B1A10" stroke-width="1.9"/><path d="M3 10.3A3.5 3.5 0 0 1 6.5 6.8H17.5A3.5 3.5 0 0 1 21 10.3V11.2C21 11.7 20.7 12.2 20.2 12.4A20 20 0 0 1 3.8 12.4C3.3 12.2 3 11.7 3 11.2z" fill="#2B1A10"/><rect x="10.8" y="12.6" width="2.4" height="3.6" rx="1.2" fill="#2B1A10"/>"""),
        "duo:${Ico.GradCap}" to IconSvg(24f, """<path d="M6 11.6V15.7C6 16.6 6.5 17.4 7.3 17.8C10.3 19.4 13.7 19.4 16.7 17.8C17.5 17.4 18 16.6 18 15.7V11.6L13.1 13.9A2.6 2.6 0 0 1 10.9 13.9z" fill="#2B1A10" opacity=".36"/><path d="M10.9 4.3A2.6 2.6 0 0 1 13.1 4.3L20.9 7.9C21.9 8.4 21.9 9.8 20.9 10.3L13.1 13.9A2.6 2.6 0 0 1 10.9 13.9L3.1 10.3C2.1 9.8 2.1 8.4 3.1 7.9z" fill="#2B1A10"/><path d="M20.9 9.6V15.3" fill="none" stroke="#2B1A10" stroke-width="1.7"/>"""),
        "duo:${Ico.Plane}" to IconSvg(24f, """<g transform="rotate(45 12 12)"><path d="M13.9 8.8L21 13.5C21.5 13.8 21.7 14.3 21.7 14.8V15.7C21.7 16.2 21.2 16.5 20.8 16.4L13.9 14.5zM10.1 8.8L3 13.5C2.5 13.8 2.3 14.3 2.3 14.8V15.7C2.3 16.2 2.8 16.5 3.2 16.4L10.1 14.5zM10.6 17.9L8.1 19.7C7.8 19.9 7.7 20.2 7.7 20.5V21C7.7 21.4 8 21.6 8.4 21.5L12 20.5L15.6 21.5C16 21.6 16.3 21.4 16.3 21V20.5C16.3 20.2 16.2 19.9 15.9 19.7L13.4 17.9L12 20z" fill="#2B1A10" opacity=".36"/><path d="M12 1.6C13.3 1.6 13.9 3.2 13.9 5V14.8C13.9 16.8 13.3 19.6 12 20C10.7 19.6 10.1 16.8 10.1 14.8V5C10.1 3.2 10.7 1.6 12 1.6z" fill="#2B1A10"/></g>"""),
        "duo:${Ico.Heart}" to IconSvg(24f, """<path d="M12 20.3C11.5 20.3 11 20.1 10.6 19.8C6.2 16.7 2.6 13.4 2.6 9.2C2.6 6.2 4.9 4 7.6 4C9.4 4 11 4.9 12 6.3C13 4.9 14.6 4 16.4 4C19.1 4 21.4 6.2 21.4 9.2C21.4 13.4 17.8 16.7 13.4 19.8C13 20.1 12.5 20.3 12 20.3z" fill="#2B1A10" opacity=".36"/><path d="M12 16.12C11.74 16.12 11.48 16.02 11.27 15.86C8.98 14.25 7.11 12.54 7.11 10.35C7.11 8.79 8.31 7.65 9.71 7.65C10.65 7.65 11.48 8.12 12 8.84C12.52 8.12 13.35 7.65 14.29 7.65C15.69 7.65 16.89 8.79 16.89 10.35C16.89 12.54 15.02 14.25 12.73 15.86C12.52 16.02 12.26 16.12 12 16.12z" fill="#2B1A10"/>"""),
        "duo:${Ico.Home}" to IconSvg(24f, """<path d="M5 10V17.5A3 3 0 0 0 8 20.5H16A3 3 0 0 0 19 17.5V10L12 4.2z" fill="#2B1A10" opacity=".36"/><path d="M3 11.2L10.4 4.7A2.4 2.4 0 0 1 13.6 4.7L21 11.2" fill="none" stroke="#2B1A10" stroke-width="2.1"/><path d="M9.7 20.5V16.6A2.3 2.3 0 0 1 14.3 16.6V20.5z" fill="#2B1A10"/>"""),
        "duo:${Ico.Star}" to IconSvg(24f, """<path d="M10.88 4.22Q12 2.1 13.12 4.22L14.84 7.51Q15.23 8.25 16.06 8.39L19.72 9.02Q22.08 9.42 20.41 11.14L17.82 13.8Q17.23 14.4 17.35 15.23L17.89 18.9Q18.23 21.28 16.08 20.21L12.75 18.57Q12 18.2 11.25 18.57L7.92 20.21Q5.77 21.28 6.11 18.9L6.65 15.23Q6.77 14.4 6.18 13.8L3.59 11.14Q1.92 9.42 4.28 9.02L7.94 8.39Q8.77 8.25 9.16 7.51z" fill="#2B1A10" opacity=".36"/><path d="M11.44 8.26Q12 7.2 12.56 8.26L13.48 10.02Q13.68 10.39 14.09 10.46L16.05 10.8Q17.23 11 16.39 11.86L15 13.28Q14.71 13.58 14.77 14L15.06 15.96Q15.23 17.15 14.16 16.62L12.38 15.74Q12 15.55 11.62 15.74L9.84 16.62Q8.77 17.15 8.94 15.96L9.23 14Q9.29 13.58 9 13.28L7.61 11.86Q6.77 11 7.95 10.8L9.91 10.46Q10.32 10.39 10.52 10.02z" fill="#2B1A10"/>"""),
        "duo:${Ico.Bell}" to IconSvg(24f, """<path d="M12 3A6.3 6.3 0 0 0 5.7 9.3V12.4C5.7 13 5.5 13.6 5.2 14.1L4.2 15.7C3.5 16.8 4.3 18.2 5.6 18.2H18.4C19.7 18.2 20.5 16.8 19.8 15.7L18.8 14.1C18.5 13.6 18.3 13 18.3 12.4V9.3A6.3 6.3 0 0 0 12 3z" fill="#2B1A10" opacity=".36"/><path d="M9 19.5H15A3.05 2.5 0 0 1 9 19.5z" fill="#2B1A10"/><circle cx="17" cy="6" r="3" fill="#2B1A10"/>"""),
        "duo:${Ico.Camera}" to IconSvg(24f, """<path d="M3 10A3 3 0 0 1 6 7H7.2C7.8 7 8.3 6.7 8.6 6.2L9.2 5.2A2.4 2.4 0 0 1 11.3 4H12.7A2.4 2.4 0 0 1 14.8 5.2L15.4 6.2C15.7 6.7 16.2 7 16.8 7H18A3 3 0 0 1 21 10V17A3 3 0 0 1 18 20H6A3 3 0 0 1 3 17z" fill="#2B1A10" opacity=".36"/><circle cx="12" cy="13.2" r="3.8" fill="#2B1A10"/><circle cx="17.7" cy="10.1" r="1.05" fill="#2B1A10"/>"""),
        "duo:${Ico.Database}" to IconSvg(24f, """<path d="M4 8.3V17.8C4 19.6 7.6 21 12 21S20 19.6 20 17.8V8.3C18.5 9.8 15.5 10.7 12 10.7S5.5 9.8 4 8.3z" fill="#2B1A10" opacity=".36"/><ellipse cx="12" cy="6" rx="8" ry="3.2" fill="#2B1A10"/><path d="M4.9 13.7C6.3 14.9 8.9 15.6 12 15.6S17.7 14.9 19.1 13.7" fill="none" stroke="#2B1A10" stroke-width="1.8"/>"""),
        "duo:${Ico.Sparkle}" to IconSvg(24f, """<path d="M10 4.5Q11.6 10.9 18 12.5Q11.6 14.1 10 20.5Q8.4 14.1 2 12.5Q8.4 10.9 10 4.5z" fill="#2B1A10"/><path d="M18.6 2Q19.32 4.88 22.2 5.6Q19.32 6.32 18.6 9.2Q17.88 6.32 15 5.6Q17.88 4.88 18.6 2z" fill="#2B1A10" opacity=".36"/><path d="M18.8 16Q19.36 18.24 21.6 18.8Q19.36 19.36 18.8 21.6Q18.24 19.36 16 18.8Q18.24 18.24 18.8 16z" fill="#2B1A10" opacity=".36"/>"""),
    )
}
