package org.bytefred.ktoy.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bytefred.ktoy.core.Machine
import org.bytefred.ktoy.core.OPCODES
import org.bytefred.ktoy.core.assemble
import org.bytefred.ktoy.core.detectCompilers
import org.bytefred.ktoy.core.parseVal
import org.bytefred.ktoy.core.referenceRows

/** What the Help pages say, checked against the CPU, the assembler and the compilers. */
class HelpClaimsTest {
    private fun accepted(body: String, before: String = "") = detectCompilers("$before\nint main(void) {\n$body\n}\n").toSet()

    private val both = setOf("minicc", "toycc")
    private val fullOnly = setOf("toycc")

    @Test
    fun miniCHasArraysIfWhileAndFunctions() {
        assertEquals(both, accepted("int a[3] = {1, 2, 3}; int i = 0; int s = 0; while (i < 3) { if (a[i] > 1) { s = s + a[i]; } else { s = s - 1; } i = i + 1; } return f(s) * 2;",
            "int f(int x) { return x + 1; }"))
    }

    @Test
    fun fullCAddsRecursion() =
        assertEquals(fullOnly, accepted("return f(3);", "int f(int n) { if (n == 0) { return 0; } return f(n - 1) + 1; }"))

    @Test
    fun fullCAddsPointers() = assertEquals(fullOnly, accepted("int x = 5; int *p = &x; return *p;"))

    @Test
    fun fullCAddsReadAndWrite() = assertEquals(fullOnly, accepted("int d[4]; int k = read(d); write(d, k); return k;"))

    @Test
    fun fullCAddsCompoundAssignment() = assertEquals(fullOnly, accepted("int x = 5; x += 2; return x;"))

    @Test
    fun fullCAddsShiftsByAVariable() = assertEquals(fullOnly, accepted("int x = 5; int n = 2; return x << n;"))

    @Test
    fun fullCAddsForAndLogicalOperators() {
        assertEquals(fullOnly, accepted("int s = 0; for (int i = 0; i < 3; i += 1) { s += i; } return s;"))
        assertEquals(fullOnly, accepted("int x = 1; int y = 0; return x && y;"))
        assertEquals(fullOnly, accepted("int x = 1; int y = 0; return x || y;"))
        assertEquals(fullOnly, accepted("int x = 1; return !x;"))
    }

    @Test
    fun bothHaveComments() = assertEquals(both, accepted("// line\n/* block */ int c = 7; return c;"))

    @Test
    fun fullCAddsCharLiterals() = assertEquals(fullOnly, accepted("int c = 'a'; return c;"))

    @Test
    fun bothRejectDivisionModuloAndGlobals() {
        assertEquals(emptySet(), accepted("int x = 6; return x / 2;"))
        assertEquals(emptySet(), accepted("int x = 6; return x % 2;"))
        assertEquals(emptySet(), accepted("return g;", "int g = 1;"))
    }

    @Test
    fun comparisonsBindWeakerThanBitOperatorsAndEqualityIsExactInBoth() {
        for (compiler in listOf("toycc", "minicc")) {
            assertEquals(1, run(compiler, "int x = 4;\n    return x & 1 == 0;"), compiler)
            assertEquals(0, run(compiler, "int x = 200;\n    int y = 10;\n    return x == y;"), compiler)
        }
    }

    @Test
    fun intsAreBytesThatWrapInBoth() {
        for (compiler in listOf("toycc", "minicc")) assertEquals(44, run(compiler, "int x = 200;\n    int y = 100;\n    return x + y;"), compiler)
    }

    @Test
    fun comparisonsUseTheTopBitOfTheDifferenceInBoth() {
        for (compiler in listOf("toycc", "minicc")) {
            assertEquals(1, run(compiler, "int x = 10;\n    int y = 100;\n    return x < y;"), compiler)
            // 200 - 10 = 190 has the top bit set, so 200 < 10 comes out true
            assertEquals(1, run(compiler, "int x = 200;\n    int y = 10;\n    return x < y;"), compiler)
        }
    }

    /** Compiles main's [body] with [compiler], runs it to stop and returns ACC. */
    private fun run(compiler: String, body: String): Int {
        val vm = SimViewModel().apply { loadFromFile("p.toyc", "int main(void) {\n    $body\n}\n") }
        if (vm.currentCompiler != compiler) vm.request(SimViewModel.BuildAction.Compile(compiler))
        assertEquals(compiler, vm.currentCompiler)
        val m = vm.machine!!
        while (!m.stopped) m.step()
        return m.acc
    }

    @Test
    fun aBlockNameStaysVisibleAfterTheBlockInBoth() {
        assertEquals(both, accepted("if (1) { int a = 1; } return a;"))
        assertEquals(emptySet(), accepted("if (1) { int a = 1; } int a = 2; return a;"))
    }

    @Test
    fun accHoldsWhatMainReturnsWithBothCompilers() {
        for (compiler in listOf("toycc", "minicc")) {
            val vm = SimViewModel().apply { loadFromFile("p.toyc", "int main(void) {\n    int x = 100;\n    return x + 23;\n}\n") }
            if (vm.currentCompiler != compiler) vm.request(SimViewModel.BuildAction.Compile(compiler))
            assertEquals(compiler, vm.currentCompiler)
            val m = vm.machine!!
            while (!m.stopped) m.step()
            assertEquals(123, m.acc, compiler)
        }
    }

    // ── How the CPU works, Assembly, Instruction set ─────────────────────────

    private fun text(page: HelpPage) = helpBlocks(page).joinToString("\n") {
        when (it) {
            is HelpBlock.Para -> (it.bold ?: "") + it.text
            is HelpBlock.Code -> it.text
        }
    }

    private fun runAsm(src: String): Machine {
        val res = assemble(src)
        assertTrue(res.errors.isEmpty(), res.errors.toString())
        return Machine(res.mem, res.dataAddrs).apply { while (!stopped) step() }
    }

    @Test
    fun fourteenInstructionsInFourGroups() {
        assertEquals(14, OPCODES.size)
        assertEquals(14, referenceRows().size)
        val groups = Regex("""(Basics|Logic|Arithmetic|Jumps): ([a-z, ]+)\.""").findAll(text(HelpPage.INSTRUCTIONS))
            .associate { it.groupValues[1] to it.groupValues[2].split(", ") }
        assertEquals(listOf("Basics", "Logic", "Arithmetic", "Jumps"), groups.keys.toList())
        assertEquals(OPCODES.keys, groups.values.flatten().toSet())
        assertEquals(14, groups.values.sumOf { it.size })
    }

    @Test
    fun ioCellsAreIo0ToIo14AndReady() {
        assertTrue("Cells 240 to 254 are the I/O cells io0 to io14, cell 255 is ready" in text(HelpPage.CPU))
        val m = assemble("load ready\nstore io0\nstore io14\nstop\n").mem
        assertEquals(listOf(20, 255, 21, 240, 21, 254), m.take(6))
    }

    @Test
    fun codeAndDataMustFitInto240Bytes() {
        assertTrue(assemble("0\n".repeat(240)).errors.isEmpty())
        assertTrue(assemble("0\n".repeat(241)).errors.isNotEmpty())
    }

    @Test
    fun resultsWrapModulo256() =
        assertEquals(44, runAsm("load x\nadd y\nstop\nx: 200\ny: 100\n").acc)

    @Test
    fun theAssemblyExampleRunsAndAddsTwoAndThree() {
        val src = helpBlocks(HelpPage.ASSEMBLY).filterIsInstance<HelpBlock.Code>().single().text
        val res = assemble(src)
        assertEquals(5, runAsm(src).mem[res.syms.getValue("z")])
    }

    @Test
    fun theCompareSnippetsJumpExactlyWhenEqual() {
        for (op in listOf("sub", "xor")) for ((x, y) in listOf(7 to 7, 7 to 8)) {
            val m = runAsm("load x\n$op y\nifzero equal\nload no\nstop\nequal: load yes\nstop\nx: $x\ny: $y\nno: 0\nyes: 1\n")
            assertEquals(if (x == y) 1 else 0, m.acc, "$op $x $y")
        }
    }

    @Test
    fun valuesAreDecimalHexOrBinary() {
        for (v in listOf("42", "0x2a", "0b101010", "00101010")) assertEquals(42, parseVal(v), v)
        assertTrue("decimal like 42, hex like 0x2a or binary like 0b101010 or 00101010" in text(HelpPage.ASSEMBLY))
    }

    @Test
    fun labelsAsDataAndLabelPlusOffsetAndCase() {
        val res = assemble("LOAD a+1\nstop\na: 5\nb: 6\nptr: a\n")
        assertTrue(res.errors.isEmpty(), res.errors.toString())
        assertEquals(listOf(20, 4), res.mem.take(2))
        assertEquals(3, res.mem[res.syms.getValue("ptr")])
    }

    @Test
    fun resetSetsPcAndAccToZero() {
        val res = assemble("load x\nstop\nx: 9\n")
        val m = Machine(res.mem, res.dataAddrs)
        m.step()
        m.reset()
        assertEquals(0 to 0, m.pc to m.acc)
    }

    @Test
    fun unknownOpcodesDoNothingAndTakeTwoBytesWithBit16() {
        // 16 has bit 16 set: it skips the next byte, so ACC stays 0; 3 does not
        assertEquals(0, Machine(intArrayOf(16, 20, 0) + IntArray(253), emptySet()).apply { step(); step() }.acc)
        val m = Machine(intArrayOf(3, 20, 4, 0, 9) + IntArray(251), emptySet()).apply { step(); step() }
        assertEquals(9, m.acc)
    }
}
