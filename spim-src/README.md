# Patched SPIM

This directory contains a small, student-friendly copy of the command-line SPIM source code.
For P5, the main student-facing entry points are documented in the project-root `README.md`.

Base source:
- Official SPIM source tree
- Revision 764
- Exported from `https://svn.code.sf.net/p/spimsimulator/code`

Local changes:
- Added `-show_stats` / `-stats`
- Counts dynamic user-text instructions
- Counts dynamic user-text load/store instructions as `mem_ops`
- Prints one summary line to `stderr` after execution:

```text
SPIM_STATS instructions=<N> mem_ops=<M>
```

## Build

From this directory:

```sh
make
```

This creates `spim-src/spim`.

From the project root, the grading-facing SPIM sanity check command is:

```sh
make spim ASM=examples/sum_to_ten.s
```

This command builds a root-level `./spim` binary when needed, then runs the provided `.s` file.

## Run

```sh
./spim -file ../examples/sum_to_ten.s
```

To also print dynamic `instructions` and `mem_ops` counts:

```sh
./spim -show_stats -file ../examples/sum_to_ten.s
```

The `-show_stats` option is intended for command-line runs that use `-file`.

## Notes

- `parser_yacc.cpp`, `parser_yacc.h`, and `lex.yy.cpp` are checked into `spim-src/src/`.
- Students do not need `flex` or `bison` for a normal build.
- If staff want to regenerate those generated files, run `make regen-generated` in `spim-src/src/`.
- The upstream `spim-src/src/Makefile` includes `test` and `test_bare` targets that expect an upstream `../Tests` directory. That directory is not bundled in this course starter.

## Counting Rules

- `instructions` counts dynamically executed instructions in the user text segment.
- `mem_ops` counts dynamically executed user-text load/store instructions.
- Instructions executed in kernel text, such as the exception handler that services `syscall`, are not counted.
- The standard startup code in `exceptions.s` is in user text, so its instructions are counted when you run a normal program through `main`.
