"""minisim: a minimal Toy CPU simulator, the Python version of MiniSim.kt (same output).

Reads a bytecode file (one integer per line, the rest of memory is 0, # starts a comment),
runs it until STOP and prints every step. With -v also a memory dump.

Usage:   python3 minisim.py <program> [-v]
"""
import sys


def load(text):
    """Returns the 256 memory cells."""
    mem = []
    for line in text.splitlines():
        line = line.split("#")[0].strip()   # drop comments
        if line:
            mem.append(int(line))
    if not (len(mem) <= 256 and all(0 <= x <= 255 for x in mem)):
        sys.exit("expected at most 256 integers 0..255")
    return mem + [0] * (256 - len(mem))


def run(mem, verbose=False):
    """Runs until opcode 0 (STOP), returns (acc, steps)."""
    pc = acc = steps = 0
    while True:
        op, arg = mem[pc], mem[(pc + 1) % 256]
        steps += 1
        print(f"step={steps} acc={acc} pc={pc} op={op}")
        if verbose:
            for i in range(0, 256, 16):
                cells = "".join(f"{mem[j]:3d}{'*' if j == pc else ' '}" for j in range(i, i + 16))
                print(f"x_{i:03d}...x_{i + 15:03d}: {cells}")
        if op == 0:
            print(f"stopped after {steps} step{'' if steps == 1 else 's'}, acc={acc}")
            return acc, steps
        pc = (pc + 1 + ((op >> 4) & 1)) % 256     # bit 4: two-byte instruction
        if op == 1: acc >>= 1                   # right
        elif op == 2: acc <<= 1                 # left
        elif op == 15: acc = ~acc               # not
        elif op == 17: acc &= mem[arg]          # and
        elif op == 18: acc |= mem[arg]          # or
        elif op == 19: acc ^= mem[arg]          # xor
        elif op == 20: acc = mem[arg]           # load
        elif op == 21: mem[arg] = acc           # store
        elif op == 22: acc += mem[arg]          # add
        elif op == 23: acc -= mem[arg]          # sub
        elif op == 24: pc = arg                 # goto
        elif op == 25 and acc == 0: pc = arg    # ifzero
        # any other opcode: nop
        acc &= 0xFF                             # keep acc in 0..255


if __name__ == "__main__":
    files = [a for a in sys.argv[1:] if a != "-v"]
    if len(files) != 1:
        sys.exit("usage: python3 minisim.py <program> [-v]")
    run(load(open(files[0]).read()), "-v" in sys.argv)
