# Static Link for Nested Functions

This note explains a practical way to handle nested functions and captured outer variables.

Assume the following lexical nesting:

```text
fn f1(...): int {
    fn f2(...): int {
        fn f3(...): int {
            ...
        }
        ...
    }
    ...
}
```

Here, `f1` directly contains `f2`, and `f2` directly contains `f3`.

On the runtime call stack:

- `f1 -> f2 -> f3` can appear.
- `f1 -> f2 -> f2 -> f2 -> f3` can appear (for example, recursion in `f2` before calling `f3`).
- `f1 -> f2 -> f3 -> f2` can appear (for example, `f3` calls `f2`).
- `f1 -> f3` cannot appear, because `f3` is not directly visible from `f1`.

Key observation: when a function `f` is active (its activation record is on stack), the activation record of its direct lexical outer function is also on stack.

A simple implementation strategy is to pass one hidden static-link pointer parameter to each nested function.

For explanation, we use an extra pseudo-type:

- `frameptr<T>`: pointer to activation record (stack frame) of function `T`

Original MadLang-style source:

```text
fn f1(a: int): int {
    x: int = a + 1;

    fn f2(b: int): int {
        y: int = b + 2;

        fn f3(c: int): int {
            return x + y + c;
        }

        return f3(7);
    }

    return f2(5);
}
```

Compiler-lowered pseudocode with hidden static-link parameters:

```text
fn f1(a: int): int {
    x: int = a + 1;

    fn f2(__sl_f1: frameptr<f1>, b: int): int {
        y: int = b + 2;

        fn f3(__sl_f2: frameptr<f2>, c: int): int {
            p2: frameptr<f2> = __sl_f2;
            p1: frameptr<f1> = p2.__sl_f1;
            return p1.x + p2.y + c;
        }

        return f3(self_frameptr_of_f2, 7);
    }

    return f2(self_frameptr_of_f1, 5);
}
```

How to read this:

- `f2` receives `__sl_f1`, a pointer to `f1`'s frame.
- `f3` receives `__sl_f2`, a pointer to `f2`'s frame.
- To access captured variables from older lexical scopes, follow static links through frame pointers.

Stack snapshot for a `f1 -> f2 -> f3` moment:

```text
Higher addresses (older frames)
+-------------------------------+
| frame f1                      |
| local x                       |
+-------------------------------+
| frame f2                      |
| local y                       |
| __sl_f1 --> frame f1          |
+-------------------------------+
| frame f3                      |
| local c                       |
| __sl_f2 --> frame f2          |
+-------------------------------+
Lower addresses (newer frames)
```

Even with recursion, this model still works: each recursive call gets its own frame and static-link value. The call-site-only snippets below show how hidden frame pointers are threaded through recursive paths.

Call-site-only example for stack shape `f1 -> f2 -> f2`:

```text
fn f1(a: int): int {
    fn f2(__sl_f1: frameptr<f1>, n: int): int {
        ...
        // recursive call to f2
        return f2(__sl_f1, n - 1);
    }

    return f2(self_frameptr_of_f1, a);
}
```

Call-site-only example for stack shape `f1 -> f2 -> f3 -> f2`:

```text
fn f1(a: int): int {
    fn f2(__sl_f1: frameptr<f1>, n: int): int {
        fn f3(__sl_f2: frameptr<f2>, k: int): int {
            ...
            p2: frameptr<f2> = __sl_f2;
            p1: frameptr<f1> = p2.__sl_f1;
            // call f2 from inside f3
            return f2(p1, k - 1);
        }

        ...
        return f3(self_frameptr_of_f2, n);
    }

    return f2(self_frameptr_of_f1, a);
}
```

For a concrete MIPS version of the same idea, see `examples/nested_capture_recursive.s`.
