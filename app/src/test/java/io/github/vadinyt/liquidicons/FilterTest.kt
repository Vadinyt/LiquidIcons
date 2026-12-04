package io.github.vadinyt.liquidicons

import org.junit.Assert.assertEquals
import org.junit.Test

class FilterTest {
    private val photos = Icon("li_google_photos", "Google Photos", "Google")
    private val gallery = Icon("li_generic_gallery", "Gallery", "System")
    private val items = listOf(photos, gallery)
    @Test fun caseInsensitiveSearch() = assertEquals(listOf(photos), filterIcons(items, " PHOt ", "All"))
    @Test fun categoryAndSearchIntersect() = assertEquals(emptyList<Icon>(), filterIcons(items, "photo", "System"))
    @Test fun blankReturnsWholeCategory() = assertEquals(listOf(gallery), filterIcons(items, "", "System"))
    @Test fun resourceNameSearch() = assertEquals(listOf(gallery), filterIcons(items, "generic_gallery", "All"))
}
