Partners: Sid Mathur (smathur24@wisc.edu), Artur Sobol (arsobol@wisc.edu)

# P5: MadLang Code Generation

## Overview

In this assignment, you will extend your earlier compiler pipeline so that a MadLang source program can be translated all the way to executable **MIPS assembly**.
This assignment is significantly more complex than the earlier ones, so start early.

## Requirements

You should bring forward or adapt the relevant pieces from your earlier assignments as needed, such as the AST files and the parser. Then, implement code generation so that, given a `.madl` source file, your compiler can generate a correct MIPS `.s` file.

Concretely, your code generator should read a valid MadLang source program and produce valid MIPS assembly that preserves the semantics of the source program.

We do **not** require a specific calling convention or a specific register-allocation strategy. Those design choices are up to you, as long as your generated code is self-consistent across callers and callees.

## Nested Function Note

Nested function definition was not covered in lecture. You are expected to self-study this topic using the spec and tutorial resources.

Handling nested functions (especially capturing variables from outer functions) is challenging. Tests for this part will account for **no more than 20%** of the P5 grade. If this part feels too hard to complete fully, do not panic: you can still earn most of the points by getting the rest of the compiler correct.

Among available approaches, one of the simplest is the static-link strategy (see [`static link.md`](<static link.md>)). You may also learn this technique online or with AI.

See [`static link.md`](<static link.md>) for a practical guide focused on nested-function capture.

## Required Makefile Commands

This starter repository includes a starter `Makefile`. You may modify it and add more targets if you want, but the following commands **must** work when TAs fresh-clone your submitted repository (or unzip your submitted archive). We will use these commands for grading.

```bash
make codegen FILE=path/to/program.madl   # compile a MadLang program into a MIPS .s file without running it
make spim ASM=path/to/program.s          # run the bundled SPIM simulator on an existing MIPS .s file without invoking your compiler
make run FILE=path/to/program.madl       # compile the MadLang program to MIPS, then run the generated assembly with SPIM
make stats FILE=path/to/program.madl     # same as make run, but also print dynamic mem_ops and instructions
```

The starter `Makefile` already includes these targets. In the released starter, `make build`, `make codegen`, and therefore `make run` / `make stats` intentionally fail with informative placeholder messages such as `[Your Code Generator is not implemented]`. This indicates missing student implementation, not a broken codebase. Replacing this placeholder behavior with your real build/code-generation pipeline is part of this assignment.

## The SPIM Simulator

This repository includes a bundled patched command-line SPIM in `spim-src/`. The root `Makefile` builds `./spim` when needed. To build it, you only need a C++ compiler (`g++`).

The bundled SPIM supports `-show_stats` and prints a summary line of the form:

```text
SPIM_STATS instructions=<N> mem_ops=<M>
```

Sanity-check example:

```bash
make spim ASM=examples/sum_to_ten.s
```

Expected output:

```text
Loaded: .../spim-src/CPU/exceptions.s
55
```

## Input / Output Reference Implementation

We provide a reference implementation of `input()` and `output()`. You do **not** need to invent the I/O behavior from scratch.

The intended source-language interface is:

- `input(): int`
- `output(x: int): int`
- `output` prints `x` followed by a newline
- the return value of `output` is unspecified and may be ignored

### Reference Runtime Definitions

#### `input`

```mips
input:
    subu $sp, $sp, 8
    sw   $fp, 0($sp)
    sw   $ra, 4($sp)
    move $fp, $sp

    li   $v0, 5
    syscall

    move $sp, $fp
    lw   $fp, 0($sp)
    lw   $ra, 4($sp)
    addu $sp, $sp, 8
    jr   $ra
```

The provided reference `input()` is intentionally simple. For the purposes of this assignment, treat it as reading **one integer per line**. For example, with input:

```text
12 34\n
```

this reference behavior should be understood as only reading the first integer `12`. Our grading tests will use newline-separated integer input correctly, so this limitation is acceptable for the assignment.

#### `output`

```mips
output:
    subu $sp, $sp, 12
    sw   $fp, 0($sp)
    sw   $ra, 4($sp)
    sw   $a0, 8($sp)
    move $fp, $sp

    lw   $a0, 12($fp)
    li   $v0, 1
    syscall

    li   $a0, 10
    li   $v0, 11
    syscall

    li   $v0, 0

    lw   $a0, 8($fp)
    move $sp, $fp
    lw   $fp, 0($sp)
    lw   $ra, 4($sp)
    addu $sp, $sp, 12
    jr   $ra
```

With the reference bodies above:

- `input` takes no stack arguments
- `output` reads its single argument from `12($fp)`

The reference I/O lowering above assumes one particular simple calling convention:

- arguments are passed on the stack
- the caller pops argument words after the call returns
- the callee returns results in `$v0`
- the callee saves and restores `$fp` and `$ra`
- `output` also saves and restores `$a0`

For a concrete call-site example, see `examples/add_two.s`.

If you use another calling convention, update the interface and implementation consistently.

## Bonus: Reducing `mem_ops` (+20%)

A very common first functional implementation spills almost every variable to the stack. That is a perfectly reasonable correctness-first starting point.

For bonus credit, we want you to improve on that baseline by reducing unnecessary memory traffic. The main optimization goal is **to reduce the number of memory-operation instructions executed**.

The bundled patched SPIM reports two dynamic counters when run with `-show_stats`:

- `mem_ops`: executed memory-operation instructions
- `instructions`: total executed instructions

For bonus-performance evaluation:

- the primary optimization target is `mem_ops`
- `instructions` may be used as a secondary supporting metric

Use the following command for self-testing:

```bash
make stats FILE=path/to/program.madl
```

Do **not** claim "clock cycles measured by SPIM". For this assignment, we do not use cycle-accurate measurement, because it is difficult to define cleanly and difficult to measure reliably. SPIM is not a cycle-accurate simulator.

Possible directions include:
1. A better calling convention that avoids unnecessary stack traffic for passing arguments, preserving values, or returning results when possible.
2. Better register allocation, so that you do not spill nearly everything to the stack and instead keep important values in registers more deliberately.
3. More advanced optimizations, such as constant propagation, inlining, dead code elimination, or other local or global optimizations.

If you claim bonus-performance work, include a short note in your README describing:

- your register-allocation strategy
- any calling-convention choices relevant to performance
- any additional optimizations you implemented, if any
- **a small `.madl` example** and the corresponding generated MIPS output that demonstrate the optimization

If you use more aggressive optimizations, be especially careful not to introduce semantic errors.
We will evaluate bonus credit based on both the performance improvement you achieve and the substance of the optimization work you implemented.

## Submissions

Submit a zip file of your entire `P5` folder.

If you worked with a partner, write both names in `README.md`, and both partners must submit on Canvas.

## Grading

We will grade your assignment using the required Makefile commands listed above.

| Component | Weight |
|-----------|--------|
| Correctness | 80% |
| Code quality | 20% |
| Bonus: performance optimization | +20% |
