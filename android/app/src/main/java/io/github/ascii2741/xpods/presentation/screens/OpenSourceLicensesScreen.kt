/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2025 notice.

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.ascii2741.xpods.presentation.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.ui.compose.LibraryDefaults
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.m3.chipColors
import com.mikepenz.aboutlibraries.ui.compose.m3.libraryColors
import com.mikepenz.aboutlibraries.ui.compose.produceLibraries
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.theme.Xpods

@Composable
fun OpenSourceLicensesScreen() {
    val context = LocalContext.current
    val libraries by produceLibraries {
        context.resources.openRawResource(R.raw.aboutlibraries)
            .bufferedReader()
            .use { it.readText() }
    }
    val colors = Xpods.colors
    // Version and license chips are plain labels, so they use the chip token, not the accent.
    val chips = LibraryDefaults.chipColors(containerColor = colors.surfaceHigh, contentColor = colors.textSecondary)
    LibrariesContainer(
        libraries = libraries,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        colors = LibraryDefaults.libraryColors(
            libraryBackgroundColor = colors.background,
            libraryContentColor = colors.text,
            versionChipColors = chips,
            licenseChipColors = chips,
            fundingChipColors = chips,
            dialogBackgroundColor = colors.surface,
            dialogContentColor = colors.text,
            dialogConfirmButtonColor = colors.accentText,
        )
    )
}
