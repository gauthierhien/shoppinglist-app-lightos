package com.gauthierhien.shoppinglist

import kotlin.test.Test
import kotlin.test.assertEquals

class SmokeTest {
    @Test
    fun dataDirIsOneSegment() {
        assertEquals(false, ShoppingListEntryPoint.DATA_DIR.contains('/'))
    }
}
