package com.praveenpayasi.receiptvault.ui.theme

import androidx.compose.ui.graphics.Color
import com.praveenpayasi.receiptvault.domain.model.Category

/** Visual identity of a category: a glyph and an accent color, consistent across all screens. */
data class CategoryStyle(
    val emoji: String,
    val color: Color,
)

val Category.style: CategoryStyle
    get() =
        when (this) {
            Category.FOOD -> CategoryStyle("🍔", Color(0xFFFF7043))
            Category.GROCERIES -> CategoryStyle("🛒", Color(0xFF43A047))
            Category.TRANSPORT -> CategoryStyle("🚕", Color(0xFF1E88E5))
            Category.SHOPPING -> CategoryStyle("🛍️", Color(0xFF8E24AA))
            Category.BILLS -> CategoryStyle("🧾", Color(0xFFFB8C00))
            Category.TRAVEL -> CategoryStyle("✈️", Color(0xFF00ACC1))
            Category.HEALTH -> CategoryStyle("💊", Color(0xFFE53935))
            Category.ENTERTAINMENT -> CategoryStyle("🎬", Color(0xFFD81B60))
            Category.OTHER -> CategoryStyle("📦", Color(0xFF6D4C41))
        }
