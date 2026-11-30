package org.bytefred.ktoy.ui

import org.bytefred.ktoy.core.EXAMPLES
import org.bytefred.ktoy.core.assemble
import org.bytefred.ktoy.core.decode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * ACC and PC set by hand (status block), and the pin_check demo the Help page
 * "How the CPU works" describes: the step count leaks the PIN, ACC = 0 at an
 * ifzero bypasses the check.
 */
class RegisterEditTest {
    private val asm = "load x\nadd y\nstore z\nstop\nx: 2\ny: 3\nz: 0\n"

    private fun vm(src: String = asm) = SimViewModel().apply { loadFromFile("p.toys", src) }

    @Test
    fun editingAccSetsItAndUndoRestoresIt() {
        val vm = vm()
        val m = vm.machine!!
        m.step()
        assertEquals(2, m.acc)
        vm.editAcc(0)
        assertEquals(0, m.acc)
        assertTrue(m.accWritten, "ACC shows as written")
        vm.stepBack()
        assertEquals(2, m.acc)
        assertEquals(1, m.stepCount)
    }

    @Test
    fun editingPcMovesTheNextInstructionAndUndoRestoresIt() {
        val vm = vm()
        val m = vm.machine!!
        vm.editPc(2)   // add y
        assertEquals(2, m.pc)
        assertEquals(22, decode(m.mem, m.pc).instr)
        m.step()
        assertEquals(3, m.acc, "ran add y with ACC 0")
        vm.stepBack()
        vm.stepBack()
        assertEquals(0, m.pc)
        assertFalse(m.canUndo)
    }

    @Test
    fun registerValuesWrapToAByte() {
        val vm = vm()
        vm.editAcc(300)
        vm.editPc(257)
        assertEquals(44, vm.machine!!.acc)
        assertEquals(1, vm.machine!!.pc)
    }

    @Test
    fun registerEditsAreNotMemoryEdits() {
        val vm = vm()
        vm.editAcc(5)
        vm.editPc(2)
        assertFalse(vm.machine!!.hasLiveEdits)
    }

    // ── pin_check ──────────────────────────────────────────────────────────

    private fun pinVm(name: String, pin: String): SimViewModel {
        val vm = SimViewModel()
        vm.load(EXAMPLES.first { it.name == name })
        pin.forEachIndexed { i, c -> vm.editCell(240 + i, c.code) }
        vm.editCell(255, 4)
        return vm
    }

    /**
     * Runs to stop; with [fault], sets ACC to 0 before every compare's ifzero that
     * would not jump (not the polling loop's ifzero wait, which jumps to 0).
     */
    private fun runToStop(vm: SimViewModel, fault: Boolean = false): Int {
        val m = vm.machine!!
        var faults = 0
        while (!m.stopped) {
            val d = decode(m.mem, m.pc)
            if (fault && d.instr == 25 && d.argAddr != 0 && m.acc != 0) {
                vm.editAcc(0)
                faults++
            }
            m.step()
        }
        return faults
    }

    @Test
    fun pinCheckReturns42ForTheRightPinOnly() {
        for ((pin, acc) in listOf("1337" to 42, "1338" to 0)) {
            val vm = pinVm("pin_check", pin)
            runToStop(vm)
            assertEquals(acc, vm.machine!!.acc, pin)
        }
    }

    @Test
    fun pinCheckStepCountShowsHowManyDigitsWereRight() {
        val steps = listOf("0000", "1000", "1300", "1330").map { pin ->
            pinVm("pin_check", pin).also { runToStop(it) }.machine!!.stepCount
        }
        assertEquals(steps.sorted(), steps)
        assertEquals(steps.size, steps.toSet().size, "each right digit adds steps: $steps")
    }

    @Test
    fun accZeroAtEachIfzeroBypassesPinCheck() {
        val vm = pinVm("pin_check", "0000")
        assertEquals(4, runToStop(vm, fault = true), "one edit per wrong digit")
        assertEquals(42, vm.machine!!.acc)
    }

    @Test
    fun settingPcToOk3BypassesPinCheck() {
        val vm = pinVm("pin_check", "0000")
        val ok3 = assembleLabel("pin_check", "ok3")
        vm.machine!!.step()   // load ready
        vm.editPc(ok3)
        runToStop(vm)
        assertEquals(42, vm.machine!!.acc)
    }

    @Test
    fun pinIsInMemoryAsAscii() {
        val m = pinVm("pin_check", "0000").machine!!
        val pin0 = assembleLabel("pin_check", "pin0")
        assertEquals(listOf(49, 51, 51, 55), (pin0 until pin0 + 4).map { m.mem[it] })
    }

    @Test
    fun editingPcOfAStoppedProgramLeavesItStopped() {
        val vm = vm()
        runToStop(vm)
        vm.editPc(0)
        assertTrue(vm.machine!!.stopped)
        assertFalse(vm.machine!!.step())
    }

    private fun assembleLabel(example: String, label: String) =
        assemble(EXAMPLES.first { it.name == example }.source).syms.getValue(label)

    @Test
    fun pinCheckHardenedTakesTheSameStepsForEveryWrongPinAndOneEditBypassesIt() {
        val steps = listOf("0000", "1000", "1330", "1336").map { pin ->
            pinVm("pin_check_hardened", pin).also { runToStop(it) }.machine!!.stepCount
        }
        assertEquals(1, steps.toSet().size, "constant time: $steps")
        val vm = pinVm("pin_check_hardened", "0000")
        assertEquals(1, runToStop(vm, fault = true))
        assertEquals(42, vm.machine!!.acc)
    }
}
