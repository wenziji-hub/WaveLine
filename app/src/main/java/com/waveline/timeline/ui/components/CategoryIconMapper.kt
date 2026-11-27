package com.waveline.timeline.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object CategoryIconMapper {
    val options: List<CategoryIconOption> = listOf(
        CategoryIconOption("work", "工作", Icons.Rounded.Work),
        CategoryIconOption("school", "学习", Icons.Rounded.School),
        CategoryIconOption("home", "生活", Icons.Rounded.Home),
        CategoryIconOption("fitness", "健康", Icons.Rounded.FitnessCenter),
        CategoryIconOption("palette", "创作", Icons.Rounded.Palette),
        CategoryIconOption("code", "开发", Icons.Rounded.Code),
        CategoryIconOption("flight", "出行", Icons.Rounded.Flight),
        CategoryIconOption("event", "日程", Icons.Rounded.Event),
        CategoryIconOption("star", "目标", Icons.Rounded.Star),
        CategoryIconOption("favorite", "热爱", Icons.Rounded.Favorite),
        CategoryIconOption("shopping", "清单", Icons.Rounded.ShoppingBag),
        CategoryIconOption("bolt", "冲刺", Icons.Rounded.Bolt)
    )

    val curatedColors: List<Long> = listOf(
        0xFF38BDF8L, // Sky Blue
        0xFF34D399L, // Emerald
        0xFFA78BFAL, // Violet
        0xFFFB923CL, // Amber Orange
        0xFFF472B6L, // Rose Pink
        0xFF2DD4BFL, // Teal
        0xFF60A5FAL, // Indigo Blue
        0xFFFACC15L, // Gold Yellow
        0xFFFB7185L, // Coral Red
        0xFF818CF8L, // Periwinkle
        0xFF4ADE80L, // Leaf Green
        0xFFE879F9L  // Orchid
    )

    fun iconForKey(key: String?): ImageVector {
        return options.firstOrNull { it.key == key }?.icon ?: Icons.AutoMirrored.Rounded.Label
    }
}
