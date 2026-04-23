        .text
        .globl outer
outer:
        subu $sp, $sp, 12
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        # bonus: int = seed;
        lw   $t0, 12($fp)
        sw   $t0, 8($fp)

        # return accum(4);
        # Push visible argument n = 4, then push hidden static link __sl_outer.
        # __sl_outer points to the current outer frame (this function's $fp).
        li   $t0, 4
        subu $sp, $sp, 4
        sw   $t0, 0($sp)
        subu $sp, $sp, 4
        sw   $fp, 0($sp)
        jal  outer__accum
        addu $sp, $sp, 8

        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 12
        jr   $ra

        .globl outer__accum
outer__accum:
        subu $sp, $sp, 16
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        # Hidden parameter layout:
        #   16($fp) = __sl_outer (hidden static link to outer's frame)
        #   20($fp) = n
        lw   $t0, 20($fp)
        bne  $t0, $zero, outer_accum_recursive_case

        # Base case: read captured variable bonus from outer frame via __sl_outer.
        lw   $t1, 16($fp)
        lw   $v0, 8($t1)
        j    outer_accum_exit

outer_accum_recursive_case:
        sw   $t0, 8($fp)
        addiu $t1, $t0, -1
        # Recursive call accum(n - 1):
        # push visible argument (n - 1), then forward the same __sl_outer.
        subu $sp, $sp, 4
        sw   $t1, 0($sp)
        subu $sp, $sp, 4
        lw   $t2, 16($fp)
        # $t2 is __sl_outer (hidden static link), forwarded unchanged.
        sw   $t2, 0($sp)
        jal  outer__accum
        addu $sp, $sp, 8

        lw   $t0, 8($fp)
        addu $v0, $t0, $v0

outer_accum_exit:
        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 16
        jr   $ra

        .globl main
main:
        subu $sp, $sp, 12
        sw   $fp, 0($sp)
        sw   $ra, 4($sp)
        move $fp, $sp

        li   $t0, 10
        subu $sp, $sp, 4
        sw   $t0, 0($sp)
        jal  outer
        addu $sp, $sp, 4

        subu $sp, $sp, 4
        sw   $v0, 0($sp)
        jal  output
        addu $sp, $sp, 4

        li   $v0, 0

        move $sp, $fp
        lw   $fp, 0($sp)
        lw   $ra, 4($sp)
        addu $sp, $sp, 12
        jr   $ra

        .globl output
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
