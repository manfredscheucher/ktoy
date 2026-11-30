package org.bytefred.ktoy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.bytefred.ktoy.core.REFERENCE_NOTES
import org.bytefred.ktoy.core.referenceRows

/** The Help menu's pages, in menu order (About has its own dialog). */
enum class HelpPage(val title: String) {
    GENERAL("General"),
    CPU("How the CPU works"),
    ASSEMBLY("Assembly"),
    INSTRUCTIONS("Instruction set"),
    C_COMPILERS("C compilers"),
}

/** A piece of a Help page: a paragraph, its first words [bold] if given, or a code block. */
internal sealed interface HelpBlock {
    data class Para(val text: String, val bold: String? = null) : HelpBlock
    data class Code(val text: String) : HelpBlock
}

private fun p(text: String, bold: String? = null) = HelpBlock.Para(text, bold)
private fun code(vararg lines: String) = HelpBlock.Code(lines.joinToString("\n"))

/** One Help page in a [BigDialog]: paragraphs and code, the instruction set as a table. */
@Composable
fun HelpDialog(page: HelpPage, onDismiss: () -> Unit) {
    BigDialog(page.title, onDismiss, buttons = { TextButton(onClick = onDismiss) { Text("OK") } }) {
        val vScroll = rememberScrollState()
        ScrollbarBox(vScroll, Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.verticalScroll(vScroll).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (page == HelpPage.INSTRUCTIONS) {
                    HELP_INSTRUCTION_GROUPS.forEach { Block(it) }
                    ReferenceTable()
                    Paragraph(REFERENCE_NOTES)
                } else {
                    helpBlocks(page).forEach { Block(it) }
                }
            }
        }
    }
}

/** The text of a page other than the instruction set, which is mostly its table. */
internal fun helpBlocks(page: HelpPage): List<HelpBlock> = when (page) {
    HelpPage.GENERAL -> HELP_GENERAL
    HelpPage.CPU -> HELP_CPU
    HelpPage.ASSEMBLY -> HELP_ASSEMBLY
    HelpPage.INSTRUCTIONS -> HELP_INSTRUCTION_GROUPS + p(REFERENCE_NOTES)
    HelpPage.C_COMPILERS -> HELP_C
}

@Composable
private fun Block(block: HelpBlock) = when (block) {
    is HelpBlock.Para -> Paragraph(block.text, block.bold)
    is HelpBlock.Code -> Text(
        block.text,
        style = MonoStyle,
        modifier = Modifier.fillMaxWidth().background(Color(0xFFF2F2F2)).padding(8.dp),
    )
}

/** The instruction set: one row per instruction, the mnemonic (code) in monospace. */
@Composable
private fun ReferenceTable() {
    Column(Modifier.testTag("instruction-table")) {
        TableRow("mnemonic", "opcode", "bytes", "effect", header = true)
        HorizontalDivider()
        for (r in referenceRows()) TableRow(r.mnemonic, r.opcode.toString(), r.bytes.toString(), r.effect)
    }
}

@Composable
private fun TableRow(mnemonic: String, opcode: String, bytes: String, effect: String, header: Boolean = false) {
    val style = MaterialTheme.typography.bodyMedium.let { if (header) it.copy(fontWeight = FontWeight.SemiBold) else it }
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(mnemonic, style = if (header) style else MonoStyle, modifier = Modifier.width(84.dp))
        Text(opcode, style = style, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
        Text(bytes, style = style, textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
        Text(effect, style = style, modifier = Modifier.padding(start = 16.dp).weight(1f))
    }
}

/** A paragraph; [bold] is its first words, set in bold. */
@Composable
private fun Paragraph(text: String, bold: String? = null) {
    Text(
        buildAnnotatedString {
            if (bold != null) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(bold) }
            append(text)
        },
        style = MaterialTheme.typography.bodyLarge,
    )
}

internal val HELP_GENERAL = listOf(
    p("ktoy simulates the Toy CPU, a tiny 8-bit computer for learning how computers work. " +
        "A program starts at address 0 and runs until stop. Then ACC holds its result."),
    p("The columns show the program in C, in assembly and as bytecode in memory. A click on a line marks " +
        "the same place in the other columns. Step runs one instruction, Run runs until stop at the chosen " +
        "steps per second, Stop pauses, Undo takes back one step or one edit of memory, ACC or PC, and Reset " +
        "starts over."),
    p("Yellow marks the current instruction, green its address, orange what you clicked and blue what " +
        "the last step or edit wrote. When the program stops, ACC turns green. In the assembly, red marks bytes that now differ from what was " +
        "assembled."),
    p("Right-click a line, or long-press on touch, to edit it or the whole column, or use Edit… in the C, " +
        "Assembly and Bytecode menus. Compile turns C into assembly and bytecode, Assemble turns assembly " +
        "into bytecode, and Disassemble turns the memory back into assembly. If a build would throw " +
        "something away, ktoy asks first. C > Auto compile on edit, Assembly > Auto assemble on edit and " +
        "Bytecode > Auto disassemble on edit build after every edit and do not ask."),
    p("Program > Examples… has programs to start from, Program > Empty starts from scratch, and Program > " +
        "Load… and Save… read and write C, assembly or bytecode. On the desktop, Reload reads the file again."),
    p("View > I/O panel shows the input and output cells. View also sets line numbers, auto-scroll to the " +
        "PC, the layout and how many memory columns there are."),
)

internal val HELP_CPU = listOf(
    p("The Toy CPU has 256 bytes of memory, with addresses 0 to 255, and two registers of one byte: the " +
        "program counter PC and the accumulator ACC. Every byte holds a value from 0 to 255."),
    p("It runs in a loop called fetch and execute: read the instruction at PC, execute it, move PC to the " +
        "next instruction unless the instruction jumped, and repeat until stop. Reset sets PC and ACC to 0 " +
        "and restores the memory."),
    p("An instruction is one byte, the opcode, or two when an address follows. Code and data share the " +
        "memory, so a program can even overwrite its own code."),
    p("All work happens in ACC. To compute z = x + y:"),
    code(
        "load  x     # ACC = mem[x]",
        "add   y     # ACC = ACC + mem[y]",
        "store z     # mem[z] = ACC",
    ),
    p("Results wrap modulo 256, so 200 + 100 gives 44."),
    p("There is no compare instruction. To test x == y, subtract and test for zero:"),
    code(
        "load   x",
        "sub    y      # ACC = x - y",
        "ifzero equal  # jumps if ACC is 0",
    ),
    p("xor y instead of sub y works too: x ^ y is 0 exactly when x equals y."),
    p("Above the memory ktoy shows the CPU state. The first line counts the steps. ACC is shown in decimal " +
        "and binary, then PC, OP the opcode at PC, ARG the address byte if the instruction has one, and " +
        "EXPLAIN the instruction with its address and, for an instruction that reads memory, the value there."),
    p("Right-click ACC or PC, or long-press on touch, to set it by hand. Set ACC to 0 just before an " +
        "ifzero and it jumps. Set PC while the program has not stopped, and the next step runs there. " +
        "Undo takes the edit back."),
    p("Cells 240 to 254 are the I/O cells io0 to io14, cell 255 is ready. A program reads its input there " +
        "and writes its output there. Code and data must fit into the 240 bytes below. A program waiting " +
        "for input loops on load ready and ifzero until ready is not 0."),
    p("View > I/O panel shows these cells as ascii, decimal, hex or binary. Click a cell to enter a value, " +
        "for a character its code, 49 for the digit 1, then set ready. A C program's read takes as many " +
        "characters as ready says. While the program polls ready, the ready cell is red."),
    p("Program > Examples… > Assembly > 04-io > pin_check compares a PIN in io0 to io3 with 1337 and " +
        "returns the secret 42. The PIN is right there in memory as the bytes 49 51 51 55. The check stops " +
        "at the first wrong digit, so the step count tells how many digits were right: about 40 tries find " +
        "the PIN digit by digit instead of 10000."),
    p("To fake a hit, set ACC to 0 at the ifzero of each wrong digit, or set PC to the success code at ok3. " +
        "pin_check_hardened folds all digits together with xor and or, so every wrong PIN takes the same " +
        "steps. Its one compare ifzero at the end means a single ACC edit is enough, where pin_check " +
        "needs one per wrong digit."),
)

internal val HELP_ASSEMBLY = listOf(
    p("One instruction per line: the mnemonic, and for a two-byte instruction its address, as a number or " +
        "a label. Upper and lower case are the same."),
    p("A label is a name and a colon at the start of a line. It stands for the address of the next byte. " +
        "io0 to io14 and ready are labels already. # starts a comment up to the end of the line."),
    p("A line with only a value is a data byte. Put the data after stop, so it never runs as code."),
    code(
        "        load  x",
        "        add   y",
        "        store z",
        "        stop",
        "",
        "# data",
        "x:      2",
        "y:      3",
        "z:      0",
    ),
    p("Values are decimal like 42, hex like 0x2a or binary like 0b101010 or 00101010. A label as a data " +
        "byte stores its address. As an operand, x+1 is the address after x, handy for arrays."),
    p("Mistakes are reported with their line, a mistyped instruction with a suggestion."),
)

internal val HELP_C = listOf(
    p("Two compilers turn a small subset of C into Toy CPU assembly. Switch between them with the button " +
        "above the C column or in the C menu. When the program stops, ACC holds the value main returns."),
    p("In both, an int is a byte from 0 to 255 and wraps modulo 256. == and != are exact, but < > <= >= " +
        "use the top bit of the difference, so they are correct when the operands differ by less than 128. " +
        "Comparisons bind weaker than & ^ |, so x & 1 == 0 means (x & 1) == 0. There is no / or %, and no " +
        "global variables. Code and data must fit into 240 bytes. A name declared in a { } block stays " +
        "visible after it."),
    p(" is small and readable, made to see how a compiler works. It has int variables, one-dimensional " +
        "arrays, if/else, while, the operators + - * & | ^ ~ << >> and comparisons, and functions without " +
        "recursion.", bold = "Mini C (minicc)"),
    p(" adds for, &&, || and !, character constants like 'a', compound assignments such as +=, shifts " +
        "by a variable amount, recursion with a stack in memory, pointers, and read() and write() for the " +
        "I/O cells.", bold = "Full C (toycc)"),
)

/** Above the table: the 14 instructions in the four groups of the slides. */
internal val HELP_INSTRUCTION_GROUPS = listOf(
    p("The 14 instructions come in four groups. Basics: stop, nop, load, store. Logic: not, and, or, xor. " +
        "Arithmetic: add, sub, left, right. Jumps: goto, ifzero."),
)
