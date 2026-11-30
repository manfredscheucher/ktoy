package org.bytefred.ktoy.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.runComposeUiTest
import org.bytefred.ktoy.core.EXAMPLES
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** View -> Memory: the 16 / 8 column grids, and the status block's OP= / ARG= lines. */
@OptIn(ExperimentalTestApi::class)
class MemoryGridTest {
    private val asmSrc = "        load  x\n        stop\nx:      42\n"

    @BeforeTest
    @AfterTest
    fun emptyStore() = clearInMemoryPrefs()

    private fun ComposeUiTest.show(vm: SimViewModel) {
        setContent { KtoyTheme { ProvideMonoStyle { Surface { SimulatorScreen(vm, onLoad = {}) } } } }
        if (onAllNodes(hasText("Welcome to ktoy")).fetchSemanticsNodes().isNotEmpty()) onNodeWithText("Start").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.pick(menu: String, item: String) {
        if (onAllNodes(hasText(item, substring = true)).fetchSemanticsNodes().isEmpty()) {
            Thread.sleep(600)
            onNodeWithTag("menu-$menu").performClick()
            waitForIdle()
        }
        onNodeWithText(item, substring = true).performClick()
        waitForIdle()
    }

    @Test
    fun gridRowsAreDecimalValuesWithAStarAtThePc() {
        val mem = IntArray(256).also { it[0] = 20; it[1] = 3; it[3] = 42 }
        val rows = memoryGridRows(mem, pc = 0, columns = 16)
        assertEquals(16, rows.size)
        // no addresses: the row is only 16 cells of 3 digits plus the marker
        assertEquals(16 * 4, rows[0].length)
        assertEquals(" 20*  3   0  42 ", rows[0].substring(0, 16))
        assertEquals(32, memoryGridRows(mem, pc = 0, columns = 8).size)
        assertEquals("  0*", memoryGridCell(0, isPc = true))
        assertEquals("255 ", memoryGridCell(255, isPc = false))
    }

    @Test
    fun singleColumnStaysTheDefault() {
        assertEquals(MemoryView.SINGLE_COLUMN, SimViewModel().memoryView)
    }

    @Test
    fun theGridShowsValuesAndThePcStarAndIsRemembered() = runComposeUiTest {
        show(SimViewModel().apply { loadFromFile("p.toys", asmSrc) })
        onNodeWithText("addr (binary)", substring = true).assertExists()
        pick("View", "16 columns")
        onNodeWithText("addr (binary)", substring = true).assertDoesNotExist()
        assertEquals(16, onAllNodes(hasTestTag("mem-grid-row")).fetchSemanticsNodes().size)
        // the PC (address 0) holds the load opcode 20, marked with *
        onNodeWithText(" 20*").assertExists()
        assertEquals(MemoryView.COLUMNS_16, SimViewModel().memoryView)
        pick("View", "8 columns")
        assertEquals(32, onAllNodes(hasTestTag("mem-grid-row")).fetchSemanticsNodes().size)
        assertEquals(MemoryView.COLUMNS_8, SimViewModel().memoryView)
    }

    @Test
    fun tappingAGridCellSelectsThatAddress() = runComposeUiTest {
        val vm = SimViewModel().apply { loadFromFile("p.toys", asmSrc); memoryView = MemoryView.COLUMNS_16 }
        show(vm)
        onNodeWithText(" 42 ").performClick()
        waitForIdle()
        assertEquals(3, vm.selectedAddr)
    }

    @Test
    fun rightClickOnAGridCellOffersTheSameEditMenu() {
        for (view in listOf(MemoryView.COLUMNS_16, MemoryView.COLUMNS_8)) runComposeUiTest {
            val vm = SimViewModel().apply { loadFromFile("p.toys", asmSrc); memoryView = view }
            show(vm)
            onNodeWithText(" 42 ").performMouseInput { rightClick() }
            waitForIdle()
            onNodeWithText("Edit…").assertExists()
            onNodeWithText("Edit address 3…").assertExists()
            onNodeWithTag("context-edit-line").performClick()
            waitForIdle()
            assertEquals(3, vm.memSelectedAddr, "$view")
            onNodeWithText("address 3", substring = true).assertExists()
        }
    }

    @Test
    fun theStatusBlockShowsOpAndArgInDecimalAndBinary() = runComposeUiTest {
        show(SimViewModel().apply { loadFromFile("p.toys", asmSrc) })
        onNodeWithText("  OP=20=b00010100").assertExists()
        onNodeWithText("  ARG=3=b00000011").assertExists()
        assertTrue(onAllNodes(hasText("OP2=", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theScrollLineOfAnAddressMatchesTheView() {
        assertEquals(41, memoryLineIndex(40, 1))   // list: header row first
        assertEquals(2, memoryLineIndex(40, 16))   // grid: 16 per row, no header
        assertEquals(5, memoryLineIndex(40, 8))
        assertEquals(31, memoryLineIndex(255, 8))
    }

    @Test
    fun aSelectedCellScrollsItsGridRowIntoView() = runComposeUiTest {
        // a short window so the 32 rows of the 8-column grid need scrolling;
        // address 64 is row 8 (the old list line 65 scrolled to the bottom)
        val vm = SimViewModel().apply { loadFromFile("p.toys", asmSrc); memoryView = MemoryView.COLUMNS_8 }
        setContent { KtoyTheme { ProvideMonoStyle { Surface(Modifier.height(400.dp)) { SimulatorScreen(vm, onLoad = {}) } } } }
        if (onAllNodes(hasText("Welcome to ktoy")).fetchSemanticsNodes().isNotEmpty()) onNodeWithText("Start").performClick()
        waitForIdle()
        vm.select(64, fromMemory = false)
        mainClock.advanceTimeBy(2000)
        waitForIdle()
        onAllNodes(hasTestTag("mem-grid-row"))[8].assertIsDisplayed()
        onAllNodes(hasTestTag("mem-grid-row"))[31].assertIsNotDisplayed()
    }

    @Test
    fun aBytecodeLoadGraysOutTheSameCellsAsItsAssembly() {
        val byName = EXAMPLES.associateBy { it.name }
        val asm = SimViewModel().apply { load(byName.getValue("multiply_repeated")) }
        val bytecode = SimViewModel().apply { load(byName.getValue("multiply_repeated (bytecode)")) }
        assertEquals((0..24).toSet(), asm.usedAddrs())
        assertEquals(asm.usedAddrs(), bytecode.usedAddrs())
        // a plain bytecode file: its lines, zeros included; the rest is gray
        val plain = SimViewModel().apply { loadFromFile("p.toyo", "20\n3\n0\n42\n") }
        assertEquals((0..3).toSet(), plain.usedAddrs())
    }
}
