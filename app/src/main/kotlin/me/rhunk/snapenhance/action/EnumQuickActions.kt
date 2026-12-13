package me.rhunk.snapenhance.action

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.graphics.vector.ImageVector
import me.rhunk.snapenhance.ui.manager.Routes

enum class EnumQuickActions(
    val key: String,
    val icon: ImageVector,
    val action: Routes.() -> Unit
) {
    FILE_IMPORTS("file_imports", Icons.Rounded.FolderOpen, {
        fileImports.navigateReset()
    }),
    THEMING("theming", Icons.Rounded.Palette, {
        theming.navigateReset()
    })
}