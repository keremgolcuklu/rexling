package dev.shulhi.rex

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class TabOverviewTest {
    @Test fun picksResponsiveGridColumnCount() {
        assertEquals(2, TabOverviewLayout.columnsForWidth(360.dp))
        assertEquals(2, TabOverviewLayout.columnsForWidth(519.dp))
        assertEquals(2, TabOverviewLayout.columnsForWidth(520.dp))
        assertEquals(2, TabOverviewLayout.columnsForWidth(720.dp))
        assertEquals(2, TabOverviewLayout.columnsForWidth(959.dp))
        assertEquals(3, TabOverviewLayout.columnsForWidth(960.dp))
        assertEquals(3, TabOverviewLayout.columnsForWidth(1080.dp))
    }
}
