package com.mediavault.app.status

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StatusResponsiveLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun shortViewportCanScrollPastTallHelpToGalleryAndActions() {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.size(280.dp, 160.dp)) {
                        StatusGalleryGrid(Modifier.testTag("gallery")) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Column {
                                    repeat(10) { Text("Folder connection help ${it + 1}") }
                                }
                            }
                            item { Text("Generated photo") }
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                StatusActionRow {
                                    Button(onClick = {}) { Text("Save") }
                                    Button(onClick = {}) { Text("Share") }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("gallery").performScrollToIndex(1)
        compose.onNodeWithText("Generated photo").assertIsDisplayed()
        compose.onNodeWithTag("gallery").performScrollToIndex(2)
        compose.onNodeWithText("Share").assertIsDisplayed().assertHasClickAction()
    }

    @Test fun actionRowWrapsAtNarrowWidthAndStaysInsideFakeSystemInsets() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(180.dp, 250.dp).testTag("window")) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets(12.dp, 24.dp, 12.dp, 32.dp))) {
                        StatusActionRow {
                            Button(onClick = {}, modifier = Modifier.width(100.dp).testTag("save")) { Text("Save") }
                            Button(onClick = {}, modifier = Modifier.width(100.dp).testTag("share")) { Text("Share") }
                        }
                    }
                }
            }
        }
        val window = compose.onNodeWithTag("window").getUnclippedBoundsInRoot()
        val save = compose.onNodeWithTag("save").getUnclippedBoundsInRoot()
        val share = compose.onNodeWithTag("share").getUnclippedBoundsInRoot()
        assertTrue(save.top >= window.top + 23.dp)
        assertTrue(save.left >= window.left + 11.dp)
        assertTrue(share.top >= save.bottom)
        assertTrue(share.right <= window.right - 11.dp)
        assertTrue(share.bottom <= window.bottom - 31.dp)
    }
}
